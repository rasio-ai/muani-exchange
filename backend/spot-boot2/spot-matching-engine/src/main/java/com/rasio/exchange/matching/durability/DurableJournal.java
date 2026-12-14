package com.rasio.exchange.matching.durability;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.rasio.exchange.matching.Trader.CancelOutcome;
import com.rasio.exchange.matching.Trader.CoinTrader;
import com.rasio.exchange.matching.Trader.TradeJournal;
import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeOrderStatus;
import com.rasio.exchange.core.entity.ExchangeTrade;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * E1 durability for ONE symbol: write-ahead log of the matcher's input commands and output fills, periodic
 * snapshot of the order book, deterministic replay at boot and reconciliation with the settlement state.
 *
 * <pre>
 * WAL records (one JSON line each, see {@link Wal}):
 *   O  order command    {s,t:O,ts,o:order}          before the order touches the book
 *   C  cancel command   {s,t:C,ts,o:cancelRequest}
 *   F  fills            {s,t:F,ts,f:[trade+tradeId]}  produced by the command, BEFORE they are published
 *   E  command failed   {s,t:E}                      matching threw; replay expects the same
 *   K  commit           {s,t:K,out:[[type,body],...]}  complete command and its ordered settlement output
 * </pre>
 *
 * Everything the matcher emits to Kafka is parked in a {@link GatedKafkaTemplate} and released by
 * {@link #flush()} only after the WAL holds the records that produced it. The consumer calls
 * {@code flush()} at the end of each Kafka batch, i.e. strictly before the batch offset is committed, so:
 * <ul>
 *   <li>offset committed =&gt; command is in the WAL; offset not committed =&gt; Kafka redelivers it and the
 *       fate registry drops the duplicate</li>
 *   <li>a fill is never visible to settlement unless the WAL has it; a WAL fill settlement has not seen is
 *       re-published at boot (settlement dedupes by tradeId)</li>
 * </ul>
 *
 * "Fate registry" = {@code active} (accepted, not finished) + {@code terminal} (completed / cancelled / failed /
 * tombstoned, retained for replay). It makes redelivery idempotent, lets a cancel that finds no order be
 * answered (the E0 "frozen funds" hole F7) and survives restarts through the snapshot.
 *
 * Thread model: every state change happens under {@link #lock()} (shared with {@link CoinTrader#trade}).
 */
public final class DurableJournal implements TradeJournal {

    private static final Logger log = LoggerFactory.getLogger(DurableJournal.class);

    enum State { COMPLETED, CANCELED, FAILED, TOMBSTONE }

    static final class Fate {
        final State state;
        final ExchangeOrder order;
        final long at;

        Fate(State state, ExchangeOrder order, long at) {
            this.state = state;
            this.order = order;
            this.at = at;
        }
    }

    private final String symbol;
    private final DurableConfig cfg;
    private final File dir;
    private final GatedKafkaTemplate gate = new GatedKafkaTemplate();
    private final KafkaTemplate<String, String> delegate;
    private final Object lock = new Object();
    private final SnapshotStore snapshots;
    private Wal wal;
    private CoinTrader trader;

    private long epoch;
    private long seq;
    private long snapshotSeq;
    private long cmdsSinceSnapshot;
    private long lastSnapshotAt = System.currentTimeMillis();
    private final Set<String> active = new HashSet<String>();
    private final LinkedHashMap<String, Fate> terminal = new LinkedHashMap<String, Fate>();

    // per-command scratch
    private long cmdTs;
    private int fillIdx;
    private int firstOutput;
    private boolean replaying;
    private long replaySeq;
    private long replayTs;
    private List<ExchangeTrade> expectedFills = Collections.emptyList();
    private int expectedIdx;

    /** test hook: runs between "WAL flushed" and "Kafka released" (crash window). */
    Runnable afterWalFlushHook;

    // ---- E5e passive instrumentation. Plain longs are written ONLY under lock() (1 ns each); they reach other
    // threads through ONE immutable Published written to ONE volatile per flush. Nothing here calls Micrometer.
    private volatile JournalObserver observer = JournalObserver.NOOP;
    private volatile Published published = Published.EMPTY;
    private long fateDuplicate;
    private long fateCancelFinished;
    private long fateTombstone;
    private long evictByCount;
    private long evictByAge;
    private long snapshotFailures;
    private long walRotations;
    private long flushCount;
    private long lastFlushSeq;
    private long lastFlushNanos;
    private long snapshotNanos;
    private long snapshotBytes;
    private int walSegments;
    private long walBytesBase;
    /** Kafka producer callback thread (outside the lock, failure branch only). */
    private final java.util.concurrent.atomic.AtomicLong publishFailures = new java.util.concurrent.atomic.AtomicLong();
    private volatile long lastPublishFailureAt;

    private volatile RecoveryReport lastReport;

    public DurableJournal(String symbol, DurableConfig cfg, KafkaTemplate<String, String> delegate) {
        this.symbol = symbol;
        this.cfg = cfg;
        this.delegate = delegate;
        this.dir = new File(cfg.baseDir, symbol.replace('/', '_'));
        this.snapshots = new SnapshotStore(dir);
        this.wal = new Wal(dir, cfg.fsync);
    }

    /** Wires the gate and the journal into the trader (must happen before the first command). */
    public void attach(CoinTrader t) {
        this.trader = t;
        t.setKafkaTemplate(gate);
        t.setJournal(this);
    }

    @Override
    public Object lock() {
        return lock;
    }

    public RecoveryReport lastReport() {
        return lastReport;
    }

    // ===================================================================== E5e observation (no hot path work)

    /**
     * Immutable view of the passive counters, written once per {@link #flush()} (one volatile write) when an
     * observer is attached. All fields are consistent with each other (taken under the journal lock).
     */
    public static final class Published {
        static final Published EMPTY = new Published(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

        public final long seq;
        public final long cmdsSinceSnapshot;
        public final long snapshotSeq;
        public final int activeOrders;
        public final int terminalOrders;
        public final long lastSnapshotAtMs;
        public final long walActiveBytes;
        public final long walBytesWritten;
        public final long fateDuplicate;
        public final long fateCancelFinished;
        public final long fateTombstone;
        public final long evictByCount;
        public final long evictByAge;
        public final long snapshotFailures;
        public final long walRotations;
        public final long flushCount;
        public final long lastFlushNanos;
        public final long snapshotNanos;
        public final long snapshotBytes;
        public final int walSegments;

        Published(long seq, long cmdsSinceSnapshot, long snapshotSeq, int activeOrders, int terminalOrders,
                  long lastSnapshotAtMs, long walActiveBytes, long walBytesWritten, long fateDuplicate,
                  long fateCancelFinished, long fateTombstone, long evictByCount, long evictByAge,
                  long snapshotFailures, long walRotations, long flushCount, long lastFlushNanos,
                  long snapshotNanos, long snapshotBytes, int walSegments) {
            this.seq = seq;
            this.cmdsSinceSnapshot = cmdsSinceSnapshot;
            this.snapshotSeq = snapshotSeq;
            this.activeOrders = activeOrders;
            this.terminalOrders = terminalOrders;
            this.lastSnapshotAtMs = lastSnapshotAtMs;
            this.walActiveBytes = walActiveBytes;
            this.walBytesWritten = walBytesWritten;
            this.fateDuplicate = fateDuplicate;
            this.fateCancelFinished = fateCancelFinished;
            this.fateTombstone = fateTombstone;
            this.evictByCount = evictByCount;
            this.evictByAge = evictByAge;
            this.snapshotFailures = snapshotFailures;
            this.walRotations = walRotations;
            this.flushCount = flushCount;
            this.lastFlushNanos = lastFlushNanos;
            this.snapshotNanos = snapshotNanos;
            this.snapshotBytes = snapshotBytes;
            this.walSegments = walSegments;
        }
    }

    /** Last published counters (never null; all zero until the first flush with an observer attached). */
    public Published published() {
        return published;
    }

    public String symbol() {
        return symbol;
    }

    public int fateMaxEntries() {
        return cfg.fateMaxEntries;
    }

    public long publishFailures() {
        return publishFailures.get();
    }

    /** epoch ms of the last failed Kafka publish (0 = never). */
    public long lastPublishFailureAt() {
        return lastPublishFailureAt;
    }

    /** Attaches (or detaches with {@code null}/NOOP) the passive observer. Takes the journal lock once, cold. */
    public void setObserver(JournalObserver obs) {
        synchronized (lock) {
            this.observer = SafeJournalObserver.wrap(obs); // E5e-S4b/K2: a throwing observer never reaches the journal
            applyFsyncHook();
        }
    }

    private void applyFsyncHook() {
        final JournalObserver obs = observer;
        wal.setFsyncHook(obs == JournalObserver.NOOP ? null : new java.util.function.LongConsumer() {
            @Override
            public void accept(long nanos) {
                obs.onFsync(nanos);
            }
        });
    }

    /** Caller holds {@link #lock()}. One small allocation + one volatile write. */
    private void publishLocked() {
        published = new Published(seq, cmdsSinceSnapshot, snapshotSeq, active.size(), terminal.size(), lastSnapshotAt,
                wal.activeSize(), walBytesBase + wal.bytesWritten(), fateDuplicate, fateCancelFinished, fateTombstone,
                evictByCount, evictByAge, snapshotFailures, walRotations, flushCount, lastFlushNanos, snapshotNanos,
                snapshotBytes, walSegments);
    }

    // ===================================================================== TradeJournal

    @Override
    public boolean beforeOrder(ExchangeOrder o) {
        String id = o.getOrderId();
        if (id == null) {
            log.warn("[{}] order without orderId ignored", symbol);
            return false;
        }
        if (active.contains(id) || terminal.containsKey(id)) {
            if (replaying) {
                throw new RecoveryException("replay diverged: order " + id + " is already known");
            }
            fateDuplicate++;
            log.info("[{}] duplicate order command ignored: {}", symbol, id);
            return false;
        }
        long s = replaying ? replaySeq : seq + 1;
        long ts = replaying ? replayTs : System.currentTimeMillis();
        if (!replaying) {
            requireWalSpace();
            StringBuilder sb = new StringBuilder(320);
            sb.append("{\"s\":").append(s).append(",\"t\":\"O\",\"ts\":").append(ts).append(",\"o\":");
            Codec.order(sb, o);
            sb.append('}');
            append(sb);
        }
        startCommand(s, ts);
        active.add(id);
        return true;
    }

    @Override
    public void beforeCancel(ExchangeOrder req) {
        long s = replaying ? replaySeq : seq + 1;
        long ts = replaying ? replayTs : System.currentTimeMillis();
        if (!replaying) {
            requireWalSpace();
            StringBuilder sb = new StringBuilder(320);
            sb.append("{\"s\":").append(s).append(",\"t\":\"C\",\"ts\":").append(ts).append(",\"o\":");
            Codec.order(sb, req);
            sb.append('}');
            append(sb);
        }
        startCommand(s, ts);
    }

    private void startCommand(long s, long ts) {
        seq = s;
        cmdTs = ts;
        fillIdx = 0;
        firstOutput = gate.pendingMessages();
    }

    @Override
    public void onFills(List<ExchangeTrade> trades) {
        String prefix = epoch + "-" + seq + "-";
        for (ExchangeTrade t : trades) {
            t.setTradeId(prefix + (fillIdx++));
        }
        if (replaying) {
            for (ExchangeTrade t : trades) {
                if (expectedIdx >= expectedFills.size() || !sameFill(expectedFills.get(expectedIdx), t)) {
                    throw new RecoveryException("replay diverged at command " + seq + ": fill " + t.getTradeId()
                            + " does not match the logged fill");
                }
                expectedIdx++;
            }
            return;
        }
        StringBuilder sb = new StringBuilder(64 + trades.size() * 240);
        sb.append("{\"s\":").append(seq).append(",\"t\":\"F\",\"ts\":").append(cmdTs).append(",\"f\":[");
        for (int i = 0; i < trades.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            Codec.trade(sb, trades.get(i));
        }
        sb.append("]}");
        append(sb);
    }

    @Override
    public void onCompleted(List<ExchangeOrder> orders) {
        for (ExchangeOrder o : orders) {
            toTerminal(o, State.COMPLETED);
        }
    }

    @Override
    public void onCancelled(ExchangeOrder removed) {
        toTerminal(removed, State.CANCELED);
    }

    @Override
    public void onTradeFailed(ExchangeOrder order) {
        toTerminal(order, State.FAILED);
        if (!replaying) {
            append(new StringBuilder("{\"s\":").append(seq).append(",\"t\":\"E\"}"));
        }
    }

    @Override
    public CancelOutcome resolveCancelMiss(ExchangeOrder req) {
        String id = req.getOrderId();
        if (id == null) {
            return CancelOutcome.none();
        }
        Fate f = terminal.get(id);
        if (f != null) {
            fateCancelFinished++;
            log.info("[{}] cancel of finished order {} answered from registry ({})", symbol, id, f.state);
            return f.state == State.COMPLETED ? CancelOutcome.reemitCompleted(f.order) : CancelOutcome.reemitCancel(f.order);
        }
        if (active.contains(id)) {
            log.warn("[{}] cancel of {}: accepted but not in the book at the given price/side - ignored", symbol, id);
            return CancelOutcome.none();
        }
        //never seen: the order may still be on its way through Kafka -> tombstone so it is never matched.
        // A previously unseen order has no fills. A completed order is kept in the fate registry.
        fateTombstone++;
        log.info("[{}] cancel of unknown order {} -> tombstone + cancel event", symbol, id);
        ExchangeOrder authoritative = JSON.parseObject(JSON.toJSONString(req), ExchangeOrder.class);
        authoritative.setTradedAmount(BigDecimal.ZERO);
        authoritative.setTurnover(BigDecimal.ZERO);
        toTerminal(authoritative, State.TOMBSTONE);
        return CancelOutcome.reemitCancel(authoritative);
    }

    @Override
    public void commit() {
        if (replaying) {
            if (expectedIdx != expectedFills.size()) {
                throw new RecoveryException("replay diverged at command " + seq + ": " + expectedFills.size()
                        + " fills logged, " + expectedIdx + " regenerated");
            }
            return;
        }
        StringBuilder record = new StringBuilder("{\"s\":").append(seq).append(",\"t\":\"K\",\"out\":");
        record.append(JSON.toJSONString(gate.settlementSince(firstOutput))).append('}');
        append(record);
        cmdsSinceSnapshot++;
    }

    @Override
    public void flush() {
        synchronized (lock) {
            JournalObserver obs = observer;
            try {
                if (obs == JournalObserver.NOOP) {
                    wal.flush();
                } else {
                    long b0 = wal.bytesWritten();
                    long t0 = System.nanoTime();
                    wal.flush();
                    long dt = System.nanoTime() - t0;
                    long bytes = wal.bytesWritten() - b0;
                    long cmds = seq - lastFlushSeq;
                    if (bytes > 0 || cmds > 0) {
                        flushCount++;
                        lastFlushNanos = dt;
                        lastFlushSeq = seq;
                        obs.onFlush(dt, bytes, cmds);
                    }
                }
            } catch (IOException e) {
                throw fail("flush", e);
            }
            if (afterWalFlushHook != null) {
                afterWalFlushHook.run();
            }
            release(gate.drain());
            maybeSnapshot();
            if (obs != JournalObserver.NOOP) {
                publishLocked();
            }
        }
    }

    // ===================================================================== registry

    private void toTerminal(ExchangeOrder o, State st) {
        String id = o.getOrderId();
        if (id == null) {
            return;
        }
        active.remove(id);
        terminal.remove(id);
        terminal.put(id, new Fate(st, o, cmdTs));
    }

    private static boolean sameFill(ExchangeTrade a, ExchangeTrade b) {
        return eq(a.getBuyOrderId(), b.getBuyOrderId()) && eq(a.getSellOrderId(), b.getSellOrderId())
                && a.getDirection() == b.getDirection()
                && cmp(a.getAmount(), b.getAmount()) && cmp(a.getPrice(), b.getPrice())
                && cmp(a.getBuyTurnover(), b.getBuyTurnover()) && cmp(a.getSellTurnover(), b.getSellTurnover())
                && eq(a.getTradeId(), b.getTradeId());
    }

    private static boolean eq(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    private static boolean cmp(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    // ===================================================================== WAL / Kafka

    private void requireWalSpace() {
        // ponytail: retain all WAL for this single-node candidate; stop before disk exhaustion.
        if (dir.getUsableSpace() < 256L * 1024 * 1024) throw new IllegalStateException("Ruang WAL Spot terlalu rendah");
    }

    private void append(StringBuilder record) {
        try {
            wal.append(record);
        } catch (IOException e) {
            throw fail("append", e);
        }
    }

    private RuntimeException fail(String what, IOException e) {
        log.error("[{}] FATAL durability failure ({}): {}", symbol, what, e.toString(), e);
        if (cfg.haltOnWalError) {
            Runtime.getRuntime().halt(70);
        }
        return new IllegalStateException("WAL " + what + " failed for " + symbol, e);
    }

    private void release(GatedKafkaTemplate.Batch b) {
        for (String[] m : b.acked) {
            if (GatedKafkaTemplate.PLATE_TOPIC.equals(m[0])) send(m[0], m[1]);
            else publishSettlement(m[0], m[1]);
        }
        for (String p : b.plates) {
            send(GatedKafkaTemplate.PLATE_TOPIC, p);
        }
    }

    private void publishSettlement(String type, String body) {
        try {
            delegate.send("muani-spot-settlement", 0, type, body).get(20, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException | java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException | RuntimeException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            log.error("[{}] Publikasi settlement gagal; keluaran tersimpan di WAL", symbol, e);
            Runtime.getRuntime().halt(73);
            throw new IllegalStateException("Settlement Spot belum dikonfirmasi broker", e);
        }
    }

    private void send(final String topic, String data) {
        delegate.send(topic, data).addCallback(
                new org.springframework.util.concurrent.ListenableFutureCallback<Object>() {
                    @Override
                    public void onSuccess(Object result) {
                    }

                    @Override
                    public void onFailure(Throwable ex) {
                        publishFailures.incrementAndGet();
                        lastPublishFailureAt = System.currentTimeMillis();
                        observer.onPublishFailure(topic);
                        log.error("[{}] kafka publish to {} FAILED (state is in the WAL, a restart re-publishes unsettled fills): {}",
                                symbol, topic, ex.toString());
                    }
                });
    }

    // ===================================================================== snapshot

    private void maybeSnapshot() {
        if (cmdsSinceSnapshot == 0) {
            return;
        }
        if (cmdsSinceSnapshot >= cfg.snapshotEveryCommands
                || System.currentTimeMillis() - lastSnapshotAt >= cfg.snapshotIntervalSec * 1000L) {
            doSnapshot();
        }
    }

    /** Forces a snapshot now (graceful shutdown, tests, ops). */
    public void snapshot() {
        synchronized (lock) {
            doSnapshot();
        }
    }

    private void doSnapshot() {
        final JournalObserver obs = observer;
        final long snapT0 = obs == JournalObserver.NOOP ? 0 : System.nanoTime();
        long snapLen = 0;
        try {
            wal.flush();
            List<ExchangeOrder> book = trader.bookInRestoreOrder();
            StringBuilder sb = new StringBuilder(1024 + (book.size() + terminal.size()) * 320);
            sb.append("{\"v\":1,\"symbol\":");
            Codec.str(sb, symbol);
            sb.append(",\"epoch\":").append(epoch).append(",\"seq\":").append(seq)
                    .append(",\"at\":").append(System.currentTimeMillis()).append(",\"book\":[");
            for (int i = 0; i < book.size(); i++) {
                if (i > 0) {
                    sb.append(',');
                }
                Codec.order(sb, book.get(i));
            }
            sb.append("],\"active\":[");
            boolean first = true;
            for (String id : active) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                Codec.str(sb, id);
            }
            sb.append("],\"terminal\":[");
            first = true;
            for (Map.Entry<String, Fate> e : terminal.entrySet()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                sb.append("{\"id\":");
                Codec.str(sb, e.getKey());
                sb.append(",\"st\":\"").append(e.getValue().state.name()).append("\",\"at\":").append(e.getValue().at)
                        .append(",\"o\":");
                Codec.order(sb, e.getValue().order);
                sb.append('}');
            }
            sb.append("]}");
            snapLen = sb.length();
            snapshots.write(sb.toString());
            wal.rotate(seq + 1);
            walRotations++;
            // ponytail: keep every committed output until retention can use a durable settlement cursor.
        } catch (IOException e) {
            snapshotFailures++;
            log.error("[{}] snapshot failed (WAL keeps growing, state stays recoverable): {}", symbol, e.toString());
            return;
        }
        snapshotSeq = seq;
        cmdsSinceSnapshot = 0;
        lastSnapshotAt = System.currentTimeMillis();
        if (obs != JournalObserver.NOOP) {
            // cold (per snapshot, ~60 s per symbol): directory listing is allowed here, never in a gauge.
            snapshotNanos = System.nanoTime() - snapT0;
            snapshotBytes = snapLen;
            walSegments = wal.segments().size();
            obs.onSnapshot(snapshotNanos, snapLen);
        }
    }

    // ===================================================================== recovery

    /** Pulihkan snapshot dan WAL, lalu kirim ulang hasil yang belum dikomit di MySQL. */
    public RecoveryReport recover(SettlementProbe probe) {
        long t0 = System.currentTimeMillis();
        RecoveryReport rep = new RecoveryReport();
        rep.symbol = symbol;
        synchronized (lock) {
            try {
                recoverFromDisk(probe, rep);
            } catch (IOException e) {
                throw new RecoveryException("WAL tidak dapat dipulihkan untuk " + symbol, e);
            }
            lastFlushSeq = seq; // E5e/K1: set BEFORE flush(): boot replay is not a "batch" for wal.flush.commands
            flush();
            if (cmdsSinceSnapshot > 0) {
                doSnapshot();
            }
        }
        rep.lastSeq = seq;
        rep.tookMs = System.currentTimeMillis() - t0;
        lastReport = rep;
        log.info("[{}] recovery done: {}", symbol, rep.toJson());
        return rep;
    }

    private void recoverFromDisk(SettlementProbe probe, RecoveryReport rep) throws IOException {
        Files.createDirectories(dir.toPath());
        epoch = readOrCreateEpoch();
        JSONObject snap = snapshots.read();
        Wal.ReadResult rr = wal.readAll();
        if (rr.corrupt) {
            throw new RecoveryException("WAL corrupt at " + rr.corruptReason);
        }
        rr.trimToLastCommit();
        rep.tornTail = rr.tornTail || rr.uncommitted > 0;
        long committed = 0;
        for (Wal.Rec rec : rr.records) {
            if ("K".equals(rec.type) && (rec.seq != ++committed || rec.json.getJSONArray("out") == null)) {
                throw new RecoveryException("Urutan atau format WAL Spot tidak valid");
            }
        }
        if (snap != null && snap.getLongValue("seq") > committed) {
            throw new RecoveryException("Snapshot Spot lebih baru daripada WAL");
        }

        if (snap == null && rr.records.isEmpty()) {
            rep.mode = "FRESH";
            wal.openForAppend(rr, 1);
            seq = 0;
            // Pending orders not yet in the WAL arrive from the durable command topic.
            // A prior fill in SQL without matching WAL requires explicit recovery, not a new book.
            for (ExchangeOrder row : probe.findTradingOrders(symbol)) {
                if (row.getTradedAmount().signum() != 0 || row.getTurnover().signum() != 0) {
                    throw new RecoveryException("WAL Spot hilang untuk order yang telah terisi sebagian");
                }
            }
            return;
        }

        gate.setSuppress(true);
        try {
            if (snap != null) {
                restoreSnapshot(snap, rep);
            }
            replay(rr, rep);
        } finally {
            replaying = false;
            gate.setSuppress(false);
        }
        wal.openForAppend(rr, seq + 1);
        snapshotSeq = Math.min(snapshotSeq, seq);
        for (Wal.Rec rec : rr.records) {
            if (!"K".equals(rec.type)) continue;
            JSONArray outputs = rec.json.getJSONArray("out");
            if (outputs == null) throw new RecoveryException("Format WAL Spot lama tidak didukung");
            for (int i = 0; i < outputs.size(); i++) {
                JSONArray output = outputs.getJSONArray(i);
                String type = output.getString(0);
                String payload = output.getString(1);
                if (!settled(type, payload, probe)) {
                    publishSettlement(type, payload);
                    rep.republishedOutputs++;
                }
            }
        }
        // A started matcher may accept later commands only after the prior ledger writes are visible.
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(30);
        for (Wal.Rec rec : rr.records) {
            if (!"K".equals(rec.type)) continue;
            JSONArray outputs = rec.json.getJSONArray("out");
            for (int i = 0; i < outputs.size(); i++) {
                JSONArray output = outputs.getJSONArray(i);
                while (!settled(output.getString(0), output.getString(1), probe)) {
                    if (System.nanoTime() >= deadline) throw new RecoveryException("Settlement WAL Spot belum selesai");
                    try {
                        Thread.sleep(100);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RecoveryException("Pemulihan Spot terhenti", e);
                    }
                }
            }
        }
    }

    private void restoreSnapshot(JSONObject snap, RecoveryReport rep) {
        if (snap.getLongValue("epoch") != epoch) {
            throw new RecoveryException("snapshot epoch " + snap.getLongValue("epoch") + " != meta epoch " + epoch);
        }
        if (!symbol.equals(snap.getString("symbol"))) {
            throw new RecoveryException("snapshot belongs to " + snap.getString("symbol"));
        }
        seq = snap.getLongValue("seq");
        snapshotSeq = seq;
        JSONArray book = snap.getJSONArray("book");
        for (int i = 0; i < book.size(); i++) {
            trader.restoreOrder(Codec.parseOrder(book.getJSONObject(i)));
        }
        JSONArray act = snap.getJSONArray("active");
        for (int i = 0; i < act.size(); i++) {
            active.add(act.getString(i));
        }
        JSONArray term = snap.getJSONArray("terminal");
        for (int i = 0; i < term.size(); i++) {
            JSONObject t = term.getJSONObject(i);
            terminal.put(t.getString("id"), new Fate(State.valueOf(t.getString("st")),
                    Codec.parseOrder(t.getJSONObject("o")), t.getLongValue("at")));
        }
        rep.mode = "SNAPSHOT";
        rep.snapshotSeq = seq;
        rep.restoredOrders = book.size();
    }

    private void replay(Wal.ReadResult rr, RecoveryReport rep) {
        long next = snapshotSeq + 1;
        List<Wal.Rec> group = new ArrayList<Wal.Rec>();
        boolean sawFirst = false;
        for (Wal.Rec rec : rr.records) {
            if (rec.seq <= snapshotSeq) {
                continue;
            }
            if (!group.isEmpty() && group.get(0).seq != rec.seq) {
                throw new RecoveryException("record " + rec.type + " seq " + rec.seq + " inside command " + group.get(0).seq);
            }
            group.add(rec);
            if ("K".equals(rec.type)) {
                if (group.get(0).seq != next) {
                    throw new RecoveryException("WAL gap: expected command " + next + " but found " + group.get(0).seq);
                }
                replayCommand(group, rep);
                next++;
                group.clear();
                sawFirst = true;
            }
        }
        if (!group.isEmpty()) {
            throw new RecoveryException("unterminated command " + group.get(0).seq + " after trimming");
        }
        if (!sawFirst && snapshotSeq == 0 && !rr.records.isEmpty() && rr.records.get(0).seq != 1) {
            throw new RecoveryException("WAL does not start at command 1 and there is no snapshot");
        }
        seq = next - 1;
        cmdsSinceSnapshot = rep.replayedCommands;
        if (rep.replayedCommands > 0) {
            rep.mode = "REPLAY";
        } else if (!"SNAPSHOT".equals(rep.mode)) {
            rep.mode = "REPLAY";
        }
    }

    private void replayCommand(List<Wal.Rec> group, RecoveryReport rep) {
        Wal.Rec head = group.get(0);
        List<ExchangeTrade> fills = new ArrayList<ExchangeTrade>();
        boolean expectFailure = false;
        for (Wal.Rec r : group) {
            if ("F".equals(r.type)) {
                JSONArray arr = r.json.getJSONArray("f");
                for (int i = 0; i < arr.size(); i++) {
                    fills.add(Codec.parseTrade(arr.getJSONObject(i)));
                }
            } else if ("E".equals(r.type)) {
                expectFailure = true;
            }
        }
        replaying = true;
        replaySeq = head.seq;
        replayTs = head.json.getLongValue("ts");
        expectedFills = fills;
        expectedIdx = 0;
        try {
            if ("O".equals(head.type)) {
                trader.trade(Codec.parseOrder(head.json.getJSONObject("o")));
            } else if ("C".equals(head.type)) {
                trader.cancel(Codec.parseOrder(head.json.getJSONObject("o")));
            } else {
                throw new RecoveryException("command " + head.seq + " starts with record " + head.type);
            }
        } catch (RecoveryException e) {
            throw e;
        } catch (Exception e) {
            if (!expectFailure) {
                throw new RecoveryException("replay of command " + head.seq + " threw but the original run did not", e);
            }
        }
        if (seq != head.seq) {
            throw new RecoveryException("replay diverged: command " + head.seq + " was not executed");
        }
        rep.replayedCommands++;
    }

    private boolean settled(String type, String payload, SettlementProbe probe) {
        if ("exchange-trade".equals(type)) {
            return JSON.parseArray(payload, ExchangeTrade.class).stream().allMatch(probe::isFillSettled);
        }
        if ("exchange-order-completed".equals(type)) {
            return JSON.parseArray(payload, ExchangeOrder.class).stream().allMatch(order ->
                    probe.isTerminalSettled(order, ExchangeOrderStatus.COMPLETED));
        }
        if ("exchange-order-cancel-success".equals(type)) {
            return probe.isTerminalSettled(JSON.parseObject(payload, ExchangeOrder.class), ExchangeOrderStatus.CANCELED);
        }
        throw new RecoveryException("Jenis keluaran WAL Spot tidak dikenal");
    }

    /** meta.json holds the epoch that is part of every tradeId; a wiped directory gets a new one (no id collisions). */
    private long readOrCreateEpoch() throws IOException {
        File meta = new File(dir, "meta.json");
        if (meta.isFile()) {
            try {
                long value = JSON.parseObject(new String(Files.readAllBytes(meta.toPath()), StandardCharsets.UTF_8)).getLongValue("epoch");
                if (value <= 0) throw new IllegalArgumentException("Epoch tidak valid");
                return value;
            } catch (RuntimeException e) {
                throw new IOException("unreadable " + meta, e);
            }
        }
        if (snapshots.file().exists() || !wal.segments().isEmpty()) throw new IOException("Metadata WAL Spot hilang");
        long e = System.currentTimeMillis();
        File tmp = new File(dir, "meta.json.tmp");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) {
            out.write(("{\"epoch\":" + e + "}").getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        Files.move(tmp.toPath(), meta.toPath(), StandardCopyOption.ATOMIC_MOVE);
        return e;
    }

    // ===================================================================== lifecycle / diagnostics

    /** Graceful stop: flush + snapshot (fast next boot) + close. */
    public void close() {
        synchronized (lock) {
            try {
                flush();
                if (cmdsSinceSnapshot > 0) {
                    doSnapshot();
                }
                wal.close();
            } catch (IOException | RuntimeException e) {
                log.error("[{}] closing journal failed: {}", symbol, e.toString());
            }
        }
    }

    /** Test helper = kill -9: drops the unflushed WAL buffer and the held Kafka messages, no snapshot. */
    void abandon() {
        synchronized (lock) {
            try {
                wal.abandon();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            gate.setSuppress(true);
        }
    }

    public JSONObject stats() {
        synchronized (lock) {
            JSONObject j = new JSONObject(true);
            j.put("symbol", symbol);
            j.put("epoch", epoch);
            j.put("lastSeq", seq);
            j.put("snapshotSeq", snapshotSeq);
            j.put("cmdsSinceSnapshot", cmdsSinceSnapshot);
            j.put("active", active.size());
            j.put("terminal", terminal.size());
            j.put("walSegments", wal.segments().size());
            j.put("dir", dir.getPath());
            return j;
        }
    }

    // ---- test visibility
    Set<String> activeIds() {
        synchronized (lock) {
            return new HashSet<String>(active);
        }
    }

    Map<String, String> terminalStates() {
        synchronized (lock) {
            Map<String, String> m = new LinkedHashMap<>();
            for (Map.Entry<String, Fate> e : terminal.entrySet()) {
                m.put(e.getKey(), e.getValue().state.name());
            }
            return m;
        }
    }

    GatedKafkaTemplate gate() {
        return gate;
    }

    long lastSeq() {
        return seq;
    }
}
