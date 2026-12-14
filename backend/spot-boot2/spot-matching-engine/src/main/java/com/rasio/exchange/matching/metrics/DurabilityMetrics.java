package com.rasio.exchange.matching.metrics;

import com.rasio.exchange.matching.Trader.CoinTrader;
import com.rasio.exchange.matching.Trader.CoinTraderFactory;
import com.rasio.exchange.matching.consumer.ConsumerObserver;
import com.rasio.exchange.matching.consumer.ExchangeOrderConsumer;
import com.rasio.exchange.matching.durability.DurableEngine;
import com.rasio.exchange.matching.durability.DurableJournal;
import com.rasio.exchange.matching.durability.JournalObserver;
import com.rasio.exchange.matching.durability.RecoveryReport;

import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.beans.factory.SmartInitializingSingleton;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

/**
 * E5e matcher binder (plans/engine-e5e-observability.md 2.1-2.4, 2.8). Registers the {@code rasio.exchange.*} meters
 * and receives the passive callbacks of the journal and the consumer.
 *
 * Hot path (R1-R4): nothing here is called per order from {@code CoinTrader.trade}/{@code beforeOrder}/{@code
 * Wal.append}. Journal callbacks run per BATCH flush/snapshot; gauges only read the immutable
 * {@link DurableJournal.Published} (one volatile read) or fields that are already volatile, and resolve the journal
 * of a symbol on every scrape (reset-trader replaces journals). Timers exist only for flush/fsync/snapshot.
 *
 * Wiring: {@link #bindTo} (called by Boot for every MeterBinder bean) registers the symbol-independent meters;
 * {@link #afterSingletonsInstantiated()} attaches the observers once all beans exist (before the ContextRefreshed
 * boot recovery) and registers the per-symbol meters. Durable-only meters exist only when durable is ON (2.0).
 */
public class DurabilityMetrics implements MeterBinder, SmartInitializingSingleton, JournalObserver, ConsumerObserver {

    static final String P = "rasio.exchange.";
    static final String UNKNOWN_SYMBOL = "unknown";

    private final boolean durableEnabled;
    private final Supplier<DurableEngine> engineSource;
    private final Supplier<CoinTraderFactory> factorySource;
    private final Supplier<ExchangeOrderConsumer> consumerSource;

    private volatile MeterRegistry registry;
    private volatile DurableEngine engine;
    private volatile CoinTraderFactory factory;
    private volatile boolean attached;

    private final Set<String> baseBound = ConcurrentHashMap.newKeySet();
    private final Set<String> durableBound = ConcurrentHashMap.newKeySet();
    private final ConcurrentHashMap<String, AtomicLong> records = new ConcurrentHashMap<String, AtomicLong>();
    private final AtomicLong recordsUnknown = new AtomicLong();
    private final ConcurrentHashMap<String, io.micrometer.core.instrument.Counter> skipped =
            new ConcurrentHashMap<String, io.micrometer.core.instrument.Counter>();
    private final ConcurrentHashMap<String, DistributionSummary> batchSize =
            new ConcurrentHashMap<String, DistributionSummary>();
    private volatile io.micrometer.core.instrument.Counter cancelDropped;

    private volatile Timer walFlush;
    private volatile Timer walFsync;
    private volatile Timer snapshotDuration;
    private volatile DistributionSummary walFlushBytes;
    private volatile DistributionSummary walFlushCommands;
    private volatile DistributionSummary snapshotBytes;

    public DurabilityMetrics(boolean durableEnabled, Supplier<DurableEngine> engine, Supplier<CoinTraderFactory> factory,
                             Supplier<ExchangeOrderConsumer> consumer) {
        this.durableEnabled = durableEnabled;
        this.engineSource = engine;
        this.factorySource = factory;
        this.consumerSource = consumer;
    }

    // ===================================================================== wiring

    @Override
    public synchronized void bindTo(MeterRegistry reg) {
        if (this.registry != null) {
            return; // single registry (Prometheus); a second call must not duplicate meters
        }
        this.registry = reg;
        registerGlobal();
        if (attached) {
            registerAll();
        }
    }

    @Override
    public void afterSingletonsInstantiated() {
        attach();
    }

    /** Resolves the collaborators, hooks the observers and registers the per-symbol meters. Idempotent. */
    public synchronized void attach() {
        if (attached) {
            return;
        }
        this.engine = engineSource.get();
        this.factory = factorySource.get();
        ExchangeOrderConsumer consumer = consumerSource.get();
        if (consumer != null) {
            consumer.setObserver(this);
        }
        if (durableEnabled && engine != null) {
            engine.setObserver(this);
        }
        attached = true;
        if (registry != null) {
            registerAll();
        }
    }

    /** Detaches the observers (tests / shutdown); meters stay registered. */
    public synchronized void detach() {
        ExchangeOrderConsumer consumer = consumerSource.get();
        if (consumer != null) {
            consumer.setObserver(null);
        }
        if (engine != null) {
            engine.setObserver(null);
        }
        attached = false;
    }

    private void registerGlobal() {
        MeterRegistry r = registry;
        cancelDropped = r.counter(P + "consumer.cancel.dropped");
        for (String reason : new String[]{SKIP_UNPARSEABLE, SKIP_EMPTY, SKIP_NO_SYMBOL}) {
            skipped.put(reason, r.counter(P + "consumer.skipped", "reason", reason));
        }
        batchSize.put("muani-spot-command", DistributionSummary.builder(P + "consumer.batch.size")
                .tag("topic", "muani-spot-command").description("records per Kafka poll").register(r));
        if (!durableEnabled) {
            return;
        }
        walFlush = Timer.builder(P + "wal.flush").description("WAL group commit (write + optional fsync) per batch")
                .serviceLevelObjectives(ms(0.1), ms(0.25), ms(0.5), ms(1), ms(2), ms(5), ms(10), ms(25), ms(100), ms(500))
                .register(r);
        walFsync = Timer.builder(P + "wal.fsync").description("channel.force of the WAL (only when fsync=true)")
                .serviceLevelObjectives(ms(0.1), ms(0.25), ms(0.5), ms(1), ms(2), ms(5), ms(10), ms(25), ms(100), ms(500))
                .register(r);
        walFlushBytes = DistributionSummary.builder(P + "wal.flush.bytes").baseUnit("bytes").register(r);
        walFlushCommands = DistributionSummary.builder(P + "wal.flush.commands")
                .description("commands per group commit").register(r);
        snapshotDuration = Timer.builder(P + "snapshot.duration").description("doSnapshot under the journal lock")
                .register(r);
        snapshotBytes = DistributionSummary.builder(P + "snapshot.bytes").baseUnit("bytes").register(r);
        Gauge.builder(P + "ticker.age", this, DurabilityMetrics::tickerAgeSec).baseUnit("seconds")
                .description("seconds since the journal ticker last completed a journal flush").register(r);
        Gauge.builder(P + "ticker.max.flush", this, m -> {
            DurableEngine e = m.engine;
            return e == null ? Double.NaN : e.tickMaxFlushNanos() / 1e9;
        }).baseUnit("seconds").description("longest flush/snapshot of the last ticker round").register(r);
    }

    private void registerAll() {
        CoinTraderFactory f = factory;
        if (f != null) {
            for (String symbol : f.getTraderMap().keySet()) {
                registerBase(symbol);
            }
        }
        DurableEngine e = engine;
        if (durableEnabled && e != null) {
            for (String symbol : e.journals().keySet()) {
                registerDurable(symbol);
            }
        }
    }

    private static Duration ms(double millis) {
        return Duration.ofNanos((long) (millis * 1_000_000));
    }

    // ===================================================================== per-symbol meters

    private AtomicLong registerBase(String symbol) {
        AtomicLong counter = records.computeIfAbsent(symbol, k -> new AtomicLong());
        MeterRegistry r = registry;
        if (r != null && baseBound.add(symbol)) {
            FunctionCounter.builder(P + "consumer.records", counter, AtomicLong::get).tag("symbol", symbol)
                    .description("valid order+cancel commands read from Kafka (replacement for commands when durable OFF)")
                    .register(r);
            Gauge.builder(P + "trader.state", this, m -> m.traderState(symbol)).tag("symbol", symbol)
                    .description("0 not ready, 1 ready, 2 halted").register(r);
        }
        return counter;
    }

    private void registerDurable(String symbol) {
        MeterRegistry r = registry;
        if (r == null || !durableBound.add(symbol)) {
            return;
        }
        registerPub(r, "wal.written.bytes", symbol, "bytes", true, p -> p.walBytesWritten);
        registerPub(r, "wal.active.bytes", symbol, "bytes", false, p -> p.walActiveBytes);
        registerPub(r, "wal.segments", symbol, null, false, p -> p.walSegments);
        registerPub(r, "wal.rotations", symbol, null, true, p -> p.walRotations);
        registerPub(r, "commands", symbol, null, true, p -> p.seq);
        registerPub(r, "commands.since.snapshot", symbol, null, false, p -> p.cmdsSinceSnapshot);
        registerPub(r, "snapshot.failures", symbol, null, true, p -> p.snapshotFailures);
        Gauge.builder(P + "snapshot.age", this, m -> m.pub(symbol,
                p -> p.lastSnapshotAtMs == 0 ? Double.NaN : (System.currentTimeMillis() - p.lastSnapshotAtMs) / 1000.0))
                .tag("symbol", symbol).baseUnit("seconds").register(r);
        Gauge.builder(P + "journal.orders", this, m -> m.pub(symbol, p -> p.activeOrders))
                .tags("symbol", symbol, "state", "active").register(r);
        Gauge.builder(P + "journal.orders", this, m -> m.pub(symbol, p -> p.terminalOrders))
                .tags("symbol", symbol, "state", "terminal").register(r);
        Gauge.builder(P + "fate.utilization", this, m -> m.utilization(symbol)).tag("symbol", symbol).register(r);
        fateHits(r, symbol, "duplicate", p -> p.fateDuplicate);
        fateHits(r, symbol, "cancel_finished", p -> p.fateCancelFinished);
        fateHits(r, symbol, "cancel_unknown", p -> p.fateTombstone);
        FunctionCounter.builder(P + "fate.evictions", this, m -> m.pub(symbol, p -> p.evictByCount))
                .tags("symbol", symbol, "reason", "count").register(r);
        FunctionCounter.builder(P + "fate.evictions", this, m -> m.pub(symbol, p -> p.evictByAge))
                .tags("symbol", symbol, "reason", "age").register(r);
        registerRec(r, "recovery.replayed.commands", symbol, null, rep -> rep.replayedCommands);
        registerRec(r, "recovery.duration", symbol, "seconds", rep -> rep.tookMs / 1000.0);
        registerRec(r, "recovery.mismatches", symbol, null, rep -> rep.mismatches.size());
        registerRec(r, "recovery.fell.back", symbol, null, rep -> rep.fellBack ? 1 : 0);
        registerRec(r, "recovery.republished.fills", symbol, null, rep -> rep.republishedFills);
        registerRec(r, "recovery.unknown.in.db", symbol, null, rep -> rep.unknownInDb);
        registerRec(r, "recovery.torn.tail", symbol, null, rep -> rep.tornTail ? 1 : 0);
    }

    private void registerPub(MeterRegistry r, String name, String symbol, String unit, boolean counter,
                             ToDoubleFunction<DurableJournal.Published> f) {
        if (counter) {
            FunctionCounter.Builder<DurabilityMetrics> b =
                    FunctionCounter.builder(P + name, this, m -> m.pub(symbol, f)).tag("symbol", symbol);
            if (unit != null) {
                b.baseUnit(unit);
            }
            b.register(r);
        } else {
            Gauge.Builder<DurabilityMetrics> b = Gauge.builder(P + name, this, m -> m.pub(symbol, f)).tag("symbol", symbol);
            if (unit != null) {
                b.baseUnit(unit);
            }
            b.register(r);
        }
    }

    private void fateHits(MeterRegistry r, String symbol, String kind, ToDoubleFunction<DurableJournal.Published> f) {
        FunctionCounter.builder(P + "fate.hits", this, m -> m.pub(symbol, f)).tags("symbol", symbol, "kind", kind)
                .description("dedupe/fate registry answers (bounded by the retention window)").register(r);
    }

    private void registerRec(MeterRegistry r, String name, String symbol, String unit, ToDoubleFunction<RecoveryReport> f) {
        Gauge.Builder<DurabilityMetrics> b = Gauge.builder(P + name, this, m -> m.rep(symbol, f)).tag("symbol", symbol);
        if (unit != null) {
            b.baseUnit(unit);
        }
        b.register(r);
    }

    // ===================================================================== gauge readers (scrape time, no locks)

    double pub(String symbol, ToDoubleFunction<DurableJournal.Published> f) {
        DurableEngine e = engine;
        DurableJournal j = e == null ? null : e.journal(symbol);
        return j == null ? Double.NaN : f.applyAsDouble(j.published());
    }

    double rep(String symbol, ToDoubleFunction<RecoveryReport> f) {
        DurableEngine e = engine;
        DurableJournal j = e == null ? null : e.journal(symbol);
        RecoveryReport rep = j == null ? null : j.lastReport();
        return rep == null ? Double.NaN : f.applyAsDouble(rep);
    }

    double utilization(String symbol) {
        DurableEngine e = engine;
        DurableJournal j = e == null ? null : e.journal(symbol);
        if (j == null || j.fateMaxEntries() <= 0) {
            return Double.NaN;
        }
        return j.published().terminalOrders / (double) j.fateMaxEntries();
    }

    double traderState(String symbol) {
        CoinTraderFactory f = factory;
        CoinTrader t = f == null ? null : f.getTrader(symbol);
        if (t == null) {
            return Double.NaN;
        }
        if (!t.getReady()) {
            return 0;
        }
        return t.isTradingHalt() ? 2 : 1;
    }

    double tickerAgeSec() {
        DurableEngine e = engine;
        long last = e == null ? 0 : e.lastTickAt();
        return last == 0 ? 0 : Math.max(0, (System.currentTimeMillis() - last) / 1000.0);
    }

    // ===================================================================== JournalObserver (per batch / cold)

    @Override
    public void onFlush(long nanos, long bytes, long commands) {
        Timer t = walFlush;
        if (t != null) {
            t.record(nanos, TimeUnit.NANOSECONDS);
            walFlushBytes.record(bytes);
            walFlushCommands.record(commands);
        }
    }

    @Override
    public void onFsync(long nanos) {
        Timer t = walFsync;
        if (t != null) {
            t.record(nanos, TimeUnit.NANOSECONDS);
        }
    }

    @Override
    public void onSnapshot(long nanos, long bytes) {
        Timer t = snapshotDuration;
        if (t != null) {
            t.record(nanos, TimeUnit.NANOSECONDS);
            snapshotBytes.record(bytes);
        }
    }

    @Override
    public void onPublishFailure(String topic) {
        MeterRegistry r = registry;
        if (r != null) {
            r.counter(P + "kafka.publish.failures", "topic", String.valueOf(topic)).increment();
        }
    }

    @Override
    public void onJournalAdded(String symbol) {
        registerBase(symbol);
        if (durableEnabled) {
            registerDurable(symbol);
        }
    }

    // ===================================================================== ConsumerObserver (consumer thread, outside the lock)

    @Override
    public void onRecord(String symbol) {
        AtomicLong c = symbol == null ? null : records.get(symbol);
        if (c == null) {
            CoinTraderFactory f = factory;
            // bounded cardinality: only symbols the factory knows get their own series (guard R1 only checks non-blank)
            c = (f != null && symbol != null && f.containsTrader(symbol)) ? registerBase(symbol) : recordsUnknown;
            if (c == recordsUnknown && baseBound.add(UNKNOWN_SYMBOL) && registry != null) {
                FunctionCounter.builder(P + "consumer.records", recordsUnknown, AtomicLong::get)
                        .tag("symbol", UNKNOWN_SYMBOL).register(registry);
            }
        }
        c.incrementAndGet();
    }

    @Override
    public void onSkipped(String reason) {
        io.micrometer.core.instrument.Counter c = skipped.get(reason);
        if (c != null) {
            c.increment();
        }
    }

    @Override
    public void onCancelDropped(String symbol) {
        io.micrometer.core.instrument.Counter c = cancelDropped;
        if (c != null) {
            c.increment();
        }
    }

    @Override
    public void onBatch(String topic, int size) {
        DistributionSummary s = batchSize.get(topic);
        if (s != null) {
            s.record(size);
        }
    }

}
