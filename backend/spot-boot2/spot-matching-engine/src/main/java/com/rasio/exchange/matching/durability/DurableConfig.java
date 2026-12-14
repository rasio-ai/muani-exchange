package com.rasio.exchange.matching.durability;

import java.io.File;

/** E1 durability settings (bound from {@code engine.durability.*} properties). */
public final class DurableConfig {

    public final File baseDir;
    /** true = force() the WAL to disk at every group commit (power-loss safe); false = OS cache only (process-crash safe). */
    public final boolean fsync;
    public final int snapshotIntervalSec;
    public final long snapshotEveryCommands;
    /** how long / how many finished orders the fate registry remembers (must exceed the worst settlement lag). */
    public final long fateRetentionMs;
    public final int fateMaxEntries;
    /** true = Runtime.halt() on a WAL I/O error (fail-stop); false = throw (tests). */
    public final boolean haltOnWalError;
    /** boot reconcile looks at fills younger than this and republishes the ones settlement has not recorded. */
    public final long reconcileWindowMs;

    public DurableConfig(File baseDir, boolean fsync, int snapshotIntervalSec, long snapshotEveryCommands,
                         long fateRetentionSec, int fateMaxEntries, boolean haltOnWalError, long reconcileWindowSec) {
        this.baseDir = baseDir;
        this.fsync = fsync;
        this.snapshotIntervalSec = snapshotIntervalSec;
        this.snapshotEveryCommands = snapshotEveryCommands;
        this.fateRetentionMs = fateRetentionSec * 1000L;
        this.fateMaxEntries = fateMaxEntries;
        this.haltOnWalError = haltOnWalError;
        this.reconcileWindowMs = reconcileWindowSec * 1000L;
    }

    /** Deterministic settings for tests (snapshots only when the test asks for one). */
    public static DurableConfig forTest(File dir) {
        return new DurableConfig(dir, false, 3600, Long.MAX_VALUE, 86400, 500000, false, 86400);
    }
}
