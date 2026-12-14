package com.rasio.exchange.matching.durability;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;

import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

/**
 * Append-only, segmented, CRC-protected write-ahead log of one symbol.
 *
 * Line format: {@code <8 hex crc32 of payload> TAB <json payload> LF}. Every payload is a JSON object with at
 * least {@code s} (command sequence) and {@code t} (record type). Segments are named
 * {@code wal-<20 digit first seq>.log}; a new segment starts at every snapshot so old ones can be deleted.
 *
 * A record is only trusted when its line is complete and its CRC matches. A bad or half-written FINAL record of
 * the LAST segment is a torn tail (kill -9 / power loss mid-write) and is cut off; any other bad record is
 * corruption. On top of that every command ends with a commit record ({@code K}); records after the last commit
 * belong to a command that never finished and are cut off as well ({@link ReadResult#trimToLastCommit()}).
 * Not thread-safe: the owning {@link DurableJournal} serialises access.
 */
public final class Wal implements Closeable {

    private static final Pattern SEGMENT = Pattern.compile("wal-(\\d{20})\\.log");
    private static final int AUTO_WRITE_BYTES = 1 << 20;

    public static final class Rec {
        public final long seq;
        public final String type;
        public final JSONObject json;
        final File file;
        final long end;

        Rec(long seq, String type, JSONObject json, File file, long end) {
            this.seq = seq;
            this.type = type;
            this.json = json;
            this.file = file;
            this.end = end;
        }
    }

    public static final class ReadResult {
        public final List<Rec> records = new ArrayList<Rec>();
        public boolean corrupt;
        public String corruptReason;
        /** a damaged final record was found and ignored */
        public boolean tornTail;
        /** records dropped because their command has no commit record */
        public int uncommitted;
        /** last segment (may be null) and the byte length of its trusted prefix. */
        public File lastFile;
        public long lastFileValidLength;

        /** Drops the unfinished command at the end (everything after the last {@code K} commit record). */
        public void trimToLastCommit() {
            int keep = records.size();
            while (keep > 0) {
                String t = records.get(keep - 1).type;
                if ("K".equals(t)) {
                    break;
                }
                keep--;
            }
            uncommitted = records.size() - keep;
            if (uncommitted == 0) {
                return;
            }
            records.subList(keep, records.size()).clear();
            if (keep > 0 && records.get(keep - 1).file.equals(lastFile)) {
                lastFileValidLength = records.get(keep - 1).end;
            } else {
                lastFileValidLength = 0;
            }
        }
    }

    private final File dir;
    private final boolean fsync;
    private FileChannel channel;
    private File current;
    private long currentFirstSeq = -1;
    private static final byte[] HEX = "0123456789abcdef".getBytes(StandardCharsets.US_ASCII);
    private final CRC32 crc = new CRC32();
    private byte[] buf = new byte[1 << 16];
    private int len;
    private boolean dirty;
    // E5e: passive counters, written only under the owning journal's lock (one += per write(), never per record)
    private long bytesWritten;
    private long activeSize;
    /** null = no observer (default); set by the journal only when a {@link JournalObserver} is attached. */
    private java.util.function.LongConsumer fsyncHook;

    public Wal(File dir, boolean fsync) {
        this.dir = dir;
        this.fsync = fsync;
    }

    // ------------------------------------------------------------------ read

    public ReadResult readAll() throws IOException {
        ReadResult rr = new ReadResult();
        List<File> segments = segments();
        for (int i = 0; i < segments.size(); i++) {
            File f = segments.get(i);
            boolean last = i == segments.size() - 1;
            byte[] data = Files.readAllBytes(f.toPath());
            int pos = 0;
            while (pos < data.length) {
                int nl = indexOf(data, (byte) '\n', pos);
                Rec rec = nl > pos ? decode(data, pos, nl, f) : null;
                if (rec == null) {
                    boolean tail = last && (nl < 0 || nl + 1 >= data.length);
                    if (tail) {
                        rr.tornTail = true;
                        break;
                    }
                    rr.corrupt = true;
                    rr.corruptReason = f.getName() + " @byte " + pos;
                    return rr;
                }
                rr.records.add(rec);
                pos = nl + 1;
            }
            if (last) {
                rr.lastFile = f;
                rr.lastFileValidLength = pos;
            }
        }
        return rr;
    }

    private static Rec decode(byte[] data, int start, int nl, File file) {
        if (nl - start < 11 || data[start + 8] != '\t') {
            return null;
        }
        long expected;
        try {
            expected = Long.parseLong(new String(data, start, 8, StandardCharsets.US_ASCII), 16);
        } catch (NumberFormatException e) {
            return null;
        }
        int off = start + 9;
        CRC32 crc = new CRC32();
        crc.update(data, off, nl - off);
        if (crc.getValue() != expected) {
            return null;
        }
        try {
            JSONObject json = JSON.parseObject(new String(data, off, nl - off, StandardCharsets.UTF_8));
            if (json == null || !json.containsKey("s") || !json.containsKey("t")) {
                return null;
            }
            return new Rec(json.getLongValue("s"), json.getString("t"), json, file, nl + 1);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static int indexOf(byte[] data, byte b, int from) {
        for (int i = from; i < data.length; i++) {
            if (data[i] == b) {
                return i;
            }
        }
        return -1;
    }

    // ----------------------------------------------------------------- write

    /** Positions the writer after recovery: cuts the untrusted tail and appends to the last segment (or starts one). */
    public void openForAppend(ReadResult rr, long nextSeq) throws IOException {
        Files.createDirectories(dir.toPath());
        if (rr != null && rr.lastFile != null) {
            try (RandomAccessFile raf = new RandomAccessFile(rr.lastFile, "rw")) {
                if (raf.length() != rr.lastFileValidLength) {
                    raf.setLength(rr.lastFileValidLength);
                }
            }
            current = rr.lastFile;
            currentFirstSeq = firstSeqOf(current);
        } else {
            current = new File(dir, segmentName(nextSeq));
            currentFirstSeq = nextSeq;
        }
        channel = new FileOutputStream(current, true).getChannel();
        activeSize = current.length();
    }

    public void append(CharSequence json) throws IOException {
        int n = json.length();
        ensure(n + 10);
        int start = len + 9;
        int p = start;
        // E1.5: encode in place (no String/byte[] per record). Pure-ASCII is the normal case (the codec writes
        // plain JSON); anything else takes the generic UTF-8 path below, so the bytes are identical either way.
        int i = 0;
        for (; i < n; i++) {
            char c = json.charAt(i);
            if (c >= 0x80) {
                break;
            }
            buf[p++] = (byte) c;
        }
        if (i < n) {
            byte[] payload = json.toString().getBytes(StandardCharsets.UTF_8);
            ensure(payload.length + 10);
            start = len + 9;
            System.arraycopy(payload, 0, buf, start, payload.length);
            p = start + payload.length;
        }
        crc.reset();
        crc.update(buf, start, p - start);
        long v = crc.getValue();
        for (int k = 0; k < 8; k++) {
            buf[len + k] = HEX[(int) (v >>> (28 - 4 * k)) & 0xF];
        }
        buf[len + 8] = '\t';
        buf[p] = '\n';
        len = p + 1;
        if (len >= AUTO_WRITE_BYTES) {
            writePending();
        }
    }

    /** Group commit: hands the buffered records to the OS (and to disk when fsync is on). */
    public void flush() throws IOException {
        writePending();
        if (fsync && dirty && channel != null) {
            java.util.function.LongConsumer hook = fsyncHook;
            if (hook == null) {
                channel.force(false);
            } else {
                long t0 = System.nanoTime();
                channel.force(false);
                hook.accept(System.nanoTime() - t0);
            }
            dirty = false;
        }
    }

    /** Starts a fresh segment whose first command is {@code firstSeq} (no-op if it already is the current one). */
    public void rotate(long firstSeq) throws IOException {
        if (currentFirstSeq == firstSeq) {
            return;
        }
        flush();
        channel.close();
        current = new File(dir, segmentName(firstSeq));
        currentFirstSeq = firstSeq;
        channel = new FileOutputStream(current, true).getChannel();
        activeSize = current.length();
    }

    /**
     * Deletes every closed segment whose records are ALL at or below {@code cutoff} (a segment ends where the next
     * one begins) and that was last modified before {@code modifiedBeforeMs}: young segments are kept so that
     * boot reconciliation can still look at recent fills.
     */
    public void deleteUpTo(long cutoff, long modifiedBeforeMs) throws IOException {
        List<File> segs = segments();
        for (int i = 0; i + 1 < segs.size(); i++) {
            File f = segs.get(i);
            if (f.equals(current)) {
                continue;
            }
            if (firstSeqOf(segs.get(i + 1)) - 1 <= cutoff && f.lastModified() < modifiedBeforeMs) {
                Files.deleteIfExists(f.toPath());
            }
        }
    }

    /** Test helper (simulated kill -9): forgets the unflushed buffer and closes the file without writing it. */
    void abandon() throws IOException {
        len = 0;
        if (channel != null) {
            channel.close();
            channel = null;
        }
    }

    @Override
    public void close() throws IOException {
        if (channel != null) {
            try {
                flush();
            } finally {
                channel.close();
                channel = null;
            }
        }
    }

    public List<File> segments() {
        File[] files = dir.listFiles();
        List<File> out = new ArrayList<File>();
        if (files != null) {
            for (File f : files) {
                if (SEGMENT.matcher(f.getName()).matches()) {
                    out.add(f);
                }
            }
        }
        File[] sorted = out.toArray(new File[0]);
        Arrays.sort(sorted);
        return new ArrayList<File>(Arrays.asList(sorted));
    }

    private void ensure(int extra) {
        if (len + extra > buf.length) {
            buf = Arrays.copyOf(buf, Math.max(buf.length * 2, len + extra));
        }
    }

    private void writePending() throws IOException {
        if (len == 0) {
            return;
        }
        ByteBuffer bb = ByteBuffer.wrap(buf, 0, len);
        while (bb.hasRemaining()) {
            channel.write(bb);
        }
        bytesWritten += len;
        activeSize += len;
        len = 0;
        dirty = true;
    }

    // ----------------------------------------------------------------- E5e passive accessors (journal lock)

    /** total bytes handed to the OS by this instance (per write(), not per record). */
    long bytesWritten() {
        return bytesWritten;
    }

    /** size of the active segment file (initial length + bytes written since open/rotate). */
    long activeSize() {
        return activeSize;
    }

    void setFsyncHook(java.util.function.LongConsumer hook) {
        this.fsyncHook = hook;
    }

    private static String segmentName(long firstSeq) {
        return String.format("wal-%020d.log", firstSeq);
    }

    private static long firstSeqOf(File f) {
        Matcher m = SEGMENT.matcher(f.getName());
        if (!m.matches()) {
            throw new IllegalArgumentException("not a wal segment: " + f);
        }
        return Long.parseLong(m.group(1));
    }
}
