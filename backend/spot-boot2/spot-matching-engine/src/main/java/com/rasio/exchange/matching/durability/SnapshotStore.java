package com.rasio.exchange.matching.durability;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Single-file snapshot: written to a temp file, forced, then atomically renamed over the previous one. */
final class SnapshotStore {

    private final File dir;

    SnapshotStore(File dir) {
        this.dir = dir;
    }

    File file() {
        return new File(dir, "snapshot.json");
    }

    /** @return the parsed snapshot, or null when none exists. Throws when the file exists but is unreadable. */
    JSONObject read() throws IOException {
        File f = file();
        if (!f.isFile()) {
            return null;
        }
        try {
            JSONObject json = JSON.parseObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
            if (json == null) {
                throw new IOException("empty snapshot");
            }
            return json;
        } catch (RuntimeException e) {
            throw new IOException("unreadable snapshot " + f, e);
        }
    }

    void write(String json) throws IOException {
        Files.createDirectories(dir.toPath());
        File tmp = new File(dir, "snapshot.json.tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(json.getBytes(StandardCharsets.UTF_8));
            out.getFD().sync();
        }
        try {
            Files.move(tmp.toPath(), file().toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp.toPath(), file().toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
