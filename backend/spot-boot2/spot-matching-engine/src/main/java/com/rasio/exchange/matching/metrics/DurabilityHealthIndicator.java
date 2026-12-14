package com.rasio.exchange.matching.metrics;

import com.rasio.exchange.matching.Trader.CoinTrader;
import com.rasio.exchange.matching.Trader.CoinTraderFactory;
import com.rasio.exchange.matching.durability.DurableEngine;
import com.rasio.exchange.matching.durability.DurableJournal;
import com.rasio.exchange.matching.durability.RecoveryReport;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.actuate.health.Status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Health group {@code durability} (plans/engine-e5e-observability.md 4.2). Reads ONLY already-published, lock-free
 * state (Published snapshot, volatile fields); never {@code stats()} (journal lock) and never touches the disk.
 * Status {@code DEGRADED} is a WARN that maps to HTTP 200; Eureka is not affected
 * ({@code eureka.client.healthcheck.enabled=false} stays frozen).
 */
public class DurabilityHealthIndicator implements HealthIndicator {

    public static final Status DEGRADED = new Status("DEGRADED");

    private final DurableEngine engine;
    private final CoinTraderFactory factory;
    private final HealthThresholds th;
    private final LongSupplier clockMs;

    public DurabilityHealthIndicator(DurableEngine engine, CoinTraderFactory factory, HealthThresholds th,
                                     LongSupplier clockMs) {
        this.engine = engine;
        this.factory = factory;
        this.th = th;
        this.clockMs = clockMs;
    }

    @Override
    public Health health() {
        if (!engine.isEnabled()) {
            return Health.up().withDetail("durable", false).build();
        }
        long now = clockMs.getAsLong();
        List<String> notReady = new ArrayList<String>();
        List<String> halted = new ArrayList<String>();
        for (Map.Entry<String, CoinTrader> e : factory.getTraderMap().entrySet()) {
            CoinTrader t = e.getValue();
            if (!t.getReady()) {
                notReady.add(e.getKey());
            } else if (t.isTradingHalt()) {
                halted.add(e.getKey());
            }
        }
        List<String> degraded = new ArrayList<String>();
        boolean down = false;
        long lastTick = engine.lastTickAt();
        long tickerAgeSec = lastTick == 0 ? 0 : Math.max(0, (now - lastTick) / 1000);
        long flushSince = engine.tickInFlushSince();
        // a flush/snapshot that is RUNNING right now (started within ticker-down-sec) explains the silence: the ticker is slow, not dead
        boolean flushRunning = flushSince != 0 && (now - flushSince) / 1000 <= th.tickerDownSec;
        if (lastTick != 0) {
            if (tickerAgeSec > th.tickerDownSec && !flushRunning) {
                down = true;
                degraded.add("ticker silent " + tickerAgeSec + "s (> " + th.tickerDownSec + "s)");
            } else if (tickerAgeSec > th.tickerDegradedSec) {
                degraded.add("ticker slow " + tickerAgeSec + "s (> " + th.tickerDegradedSec + "s)");
            }
        }
        for (Map.Entry<String, DurableJournal> e : engine.journals().entrySet()) {
            checkJournal(e.getKey(), e.getValue(), now, degraded);
        }
        Health.Builder b;
        if (down) {
            b = Health.down();
        } else if (!notReady.isEmpty()) {
            b = Health.outOfService();
        } else if (!degraded.isEmpty()) {
            b = Health.status(DEGRADED);
        } else {
            b = Health.up();
        }
        b.withDetail("durable", true).withDetail("tickerAgeSec", tickerAgeSec)
                .withDetail("tickerInFlushSec", flushSince == 0 ? 0 : Math.max(0, (now - flushSince) / 1000));
        if (!notReady.isEmpty()) {
            b.withDetail("notReady", notReady);
        }
        if (!halted.isEmpty()) {
            b.withDetail("halted", halted);
        }
        if (!degraded.isEmpty()) {
            b.withDetail("reasons", degraded);
        }
        return b.build();
    }

    private void checkJournal(String symbol, DurableJournal j, long now, List<String> degraded) {
        DurableJournal.Published p = j.published();
        if (p.cmdsSinceSnapshot > th.commandsSinceSnapshotMax()) {
            degraded.add(symbol + ": commands.since.snapshot=" + p.cmdsSinceSnapshot);
        }
        if (p.walActiveBytes > th.walActiveBytesMax) {
            degraded.add(symbol + ": wal.active.bytes=" + p.walActiveBytes);
        }
        if (j.fateMaxEntries() > 0) {
            double util = p.terminalOrders / (double) j.fateMaxEntries();
            if (util > th.fateUtilizationMax) {
                degraded.add(symbol + ": fate.utilization=" + String.format(java.util.Locale.ROOT, "%.2f", util));
            }
        }
        RecoveryReport rep = j.lastReport();
        if (rep != null && (!rep.mismatches.isEmpty() || rep.fellBack)) {
            degraded.add(symbol + ": recovery mismatches=" + rep.mismatches.size() + " fellBack=" + rep.fellBack);
        }
        long failedAt = j.lastPublishFailureAt();
        if (failedAt > 0 && now - failedAt <= th.publishFailureWindowSec * 1000L) {
            degraded.add(symbol + ": kafka publish failed " + (now - failedAt) / 1000 + "s ago");
        }
    }
}
