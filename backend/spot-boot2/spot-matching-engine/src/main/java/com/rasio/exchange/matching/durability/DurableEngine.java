package com.rasio.exchange.matching.durability;

import com.alibaba.fastjson.JSONObject;
import com.rasio.exchange.matching.Trader.CoinTrader;
import com.rasio.exchange.matching.Trader.CoinTraderFactory;
import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeOrderStatus;
import com.rasio.exchange.core.entity.ExchangeTrade;
import com.rasio.exchange.core.service.ExchangeOrderDetailService;
import com.rasio.exchange.core.service.ExchangeOrderService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;
import java.io.File;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Spring entry point of E1. Everything here is inert unless {@code engine.durability.enabled=true}
 * (default {@code false} = the pre-E1 matcher, bit for bit).
 *
 * Properties (env var form works too, e.g. ENGINE_DURABILITY_ENABLED=true):
 * <pre>
 * engine.durability.enabled=false
 * engine.durability.dir=engine-data              # keep OUTSIDE target/ (mvn clean would wipe it)
 * engine.durability.fsync=false                  # true = survive power loss, costs one fsync per Kafka batch
 * engine.durability.snapshot-interval-sec=60
 * engine.durability.snapshot-every-commands=100000
 * engine.durability.fate-retention-sec=86400
 * engine.durability.fate-max-entries=500000
 * engine.durability.reconcile-window-sec=86400
 * engine.durability.halt-on-wal-error=true
 * </pre>
 */
@Component
public class DurableEngine implements SettlementProbe {

    private static final Logger log = LoggerFactory.getLogger(DurableEngine.class);

    @Value("${engine.durability.enabled:false}")
    private boolean enabled;
    @Value("${engine.durability.dir:engine-data}")
    private String dir;
    @Value("${engine.durability.fsync:false}")
    private boolean fsync;
    @Value("${engine.durability.snapshot-interval-sec:60}")
    private int snapshotIntervalSec;
    @Value("${engine.durability.snapshot-every-commands:100000}")
    private long snapshotEveryCommands;
    @Value("${engine.durability.fate-retention-sec:86400}")
    private long fateRetentionSec;
    @Value("${engine.durability.fate-max-entries:500000}")
    private int fateMaxEntries;
    @Value("${engine.durability.reconcile-window-sec:86400}")
    private long reconcileWindowSec;
    @Value("${engine.durability.halt-on-wal-error:true}")
    private boolean haltOnWalError;

    @Autowired
    private ExchangeOrderService exchangeOrderService;
    @Autowired
    private ExchangeOrderDetailService exchangeOrderDetailService;
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    private final Map<String, DurableJournal> journals = new ConcurrentHashMap<String, DurableJournal>();
    /**
     * Safety net for the batch-driven group commit: flushes idle journals (messages emitted outside a Kafka
     * batch, e.g. the boot re-publish) and takes the interval snapshots.
     */
    private final java.util.concurrent.ScheduledExecutorService ticker =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(new java.util.concurrent.ThreadFactory() {
                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "durable-journal-ticker");
                    t.setDaemon(true);
                    return t;
                }
            });
    private boolean tickerStarted;

    // ---- E5e passive instrumentation (read by DurabilityMetrics / health; ticker runs at 5 Hz, not a hot path)
    private volatile JournalObserver observer = JournalObserver.NOOP;
    /** epoch ms: set when the ticker starts and after EVERY journal flush of the ticker loop. 0 = ticker not started. */
    private volatile long lastTickAt;
    /** epoch ms the ticker entered the flush that is running now; 0 = ticker idle between flushes. */
    private volatile long tickInFlushSince;
    /** longest single flush/snapshot (nanos) of the last completed ticker round. */
    private volatile long tickMaxFlushNanos;

    public boolean isEnabled() {
        return enabled;
    }

    /** E5e: binder attaches itself before any journal exists (bootstrap runs on ContextRefreshed) or later (cold). */
    public void setObserver(JournalObserver obs) {
        this.observer = SafeJournalObserver.wrap(obs); // E5e-S4b/K2: also covers onJournalAdded
        for (DurableJournal j : journals.values()) {
            j.setObserver(this.observer);
        }
    }

    /** read-only view; gauges resolve journals per scrape so reset-trader replacements are followed. */
    public Map<String, DurableJournal> journals() {
        return java.util.Collections.unmodifiableMap(journals);
    }

    public long lastTickAt() {
        return lastTickAt;
    }

    public long tickInFlushSince() {
        return tickInFlushSince;
    }

    public long tickMaxFlushNanos() {
        return tickMaxFlushNanos;
    }

    private DurableConfig config() {
        return new DurableConfig(new File(dir), fsync, snapshotIntervalSec, snapshotEveryCommands,
                fateRetentionSec, fateMaxEntries, haltOnWalError, reconcileWindowSec);
    }

    /** Boot: recover every trader of the factory (symbols that already have a journal are left alone). */
    public synchronized void bootstrapAll(CoinTraderFactory factory) {
        if (!enabled || !fsync || !haltOnWalError) throw new IllegalStateException("Matcher Spot memerlukan WAL dengan fsync dan fail-stop");
        log.info("======durable engine: recovering {} traders from {} (fsync={})======",
                factory.getTraderMap().size(), new File(dir).getAbsolutePath(), fsync);
        for (Map.Entry<String, CoinTrader> e : factory.getTraderMap().entrySet()) {
            if (journals.containsKey(e.getKey())) {
                continue;
            }
            bootstrap(e.getValue());
        }
    }

    private void bootstrap(CoinTrader trader) {
        String symbol = trader.getSymbol();
        DurableJournal journal = new DurableJournal(symbol, config(), kafkaTemplate);
        journal.attach(trader);
        JournalObserver obs = observer;
        if (obs != JournalObserver.NOOP) {
            journal.setObserver(obs);
        }
        journal.recover(this);
        journals.put(symbol, journal);
        trader.setReady(true);
        startTicker();
        if (obs != JournalObserver.NOOP) {
            obs.onJournalAdded(symbol);
        }
    }

    private void startTicker() {
        if (tickerStarted) {
            return;
        }
        tickerStarted = true;
        lastTickAt = System.currentTimeMillis();
        ticker.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                long longest = 0;
                for (DurableJournal j : journals.values()) {
                    long t0 = System.nanoTime();
                    tickInFlushSince = System.currentTimeMillis();
                    try {
                        j.flush();
                    } catch (RuntimeException e) {
                        log.error("periodic journal flush failed: {}", e.toString());
                    } finally {
                        tickInFlushSince = 0;
                    }
                    long dt = System.nanoTime() - t0;
                    if (dt > longest) {
                        longest = dt;
                    }
                    lastTickAt = System.currentTimeMillis();
                }
                tickMaxFlushNanos = longest;
                lastTickAt = System.currentTimeMillis();
            }
        }, 200, 200, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    public DurableJournal journal(String symbol) {
        return journals.get(symbol);
    }

    public JSONObject status() {
        JSONObject out = new JSONObject(true);
        out.put("enabled", enabled);
        out.put("dir", new File(dir).getAbsolutePath());
        out.put("fsync", fsync);
        for (Map.Entry<String, DurableJournal> e : journals.entrySet()) {
            JSONObject s = e.getValue().stats();
            RecoveryReport r = e.getValue().lastReport();
            if (r != null) {
                s.put("lastRecovery", r.toJson());
            }
            out.put(e.getKey(), s);
        }
        return out;
    }

    @PreDestroy
    public void shutdown() {
        ticker.shutdownNow();
        for (DurableJournal j : journals.values()) {
            j.close();
        }
    }

    // ===================================================================== SettlementProbe

    @Override
    public boolean isFillSettled(ExchangeTrade t) {
        return t.getTradeId() != null
                && exchangeOrderDetailService.matchesFill(t.getBuyOrderId(), t.getTradeId(), t.getPrice(),
                        t.getAmount(), t.getBuyTurnover(), t.getTime())
                && exchangeOrderDetailService.matchesFill(t.getSellOrderId(), t.getTradeId(), t.getPrice(),
                        t.getAmount(), t.getSellTurnover(), t.getTime());
    }

    @Override
    public List<ExchangeOrder> findTradingOrders(String symbol) {
        return exchangeOrderService.findAllTradingOrderBySymbol(symbol);
    }

    @Override
    public boolean isTerminalSettled(ExchangeOrder event, ExchangeOrderStatus status) {
        ExchangeOrder row = exchangeOrderService.findOne(event.getOrderId());
        if (row == null) throw new RecoveryException("Order WAL tidak ditemukan di MySQL");
        if (row.getStatus() == ExchangeOrderStatus.TRADING) return false;
        if (row.getStatus() != status || row.getTradedAmount().compareTo(event.getTradedAmount()) != 0
                || row.getTurnover().compareTo(event.getTurnover()) != 0) {
            throw new RecoveryException("Status order WAL tidak cocok dengan MySQL");
        }
        return true;
    }
}
