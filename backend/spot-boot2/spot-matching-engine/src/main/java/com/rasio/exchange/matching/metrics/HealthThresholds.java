package com.rasio.exchange.matching.metrics;

/** Thresholds of {@link DurabilityHealthIndicator} (plans/engine-e5e-observability.md 4.2; USULAN, tuned after soak). */
public final class HealthThresholds {

    /** ticker silent longer than this = DEGRADED (HTTP 200): one snapshot of a big book may legitimately hold it. */
    public long tickerDegradedSec = 5;
    /** ticker silent longer than this = DOWN (HTTP 503). */
    public long tickerDownSec = 60;
    public double fateUtilizationMax = 0.8;
    /** DEGRADED when commands.since.snapshot &gt; factor * engine.durability.snapshot-every-commands. */
    public double commandsSinceSnapshotFactor = 2.0;
    public long snapshotEveryCommands = 100000;
    public long walActiveBytesMax = 512L * 1024 * 1024;
    public long publishFailureWindowSec = 60;

    public long commandsSinceSnapshotMax() {
        return (long) (commandsSinceSnapshotFactor * snapshotEveryCommands);
    }
}
