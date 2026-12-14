package com.rasio.exchange.matching.metrics;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.ListOffsetsResult;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Consumer-group lag of the matcher input AND of the settlement topic, sampled with an {@code AdminClient} on its OWN
 * thread (plans/engine-e5e-observability.md 2.4, R4): correct even when the listener container is stuck (client
 * metrics {@code records-lag} only move on poll). A scrape never touches Kafka; it reads the last sample.
 *
 * Failure policy (rule F1): the lag gauges turn NaN once the sample is older than {@code staleSec}, the sample-age
 * gauge keeps growing, the log goes to logger {@value #LOGGER} at INFO (rate limited, 1/60 s) and only escalates to
 * WARN after more than {@value #WARN_AFTER_FAILURES} consecutive failures, still rate limited and WITHOUT the word
 * "outbox" (plans/e5a-i2-live-e.ps1 counts WARN/ERROR lines containing it).
 *
 * Only partitions with a committed offset are reported (a group that never committed has no lag by definition here).
 */
public class KafkaLagSampler implements MeterBinder {

    public static final String LOGGER = "com.rasio.exchange.matching.metrics.sampler";
    static final int WARN_AFTER_FAILURES = 4;
    static final long LOG_EVERY_MS = 60_000;
    private static final Logger slog = LoggerFactory.getLogger(LOGGER);

    /** Source of (committed, end) offsets per partition; replaceable in tests. */
    public interface LagSource extends AutoCloseable {
        Map<TopicPartition, long[]> fetch(String group, List<String> topics, long timeoutMs) throws Exception;

        @Override
        default void close() {
        }
    }

    /** Immutable result of one successful sample. */
    static final class Sample {
        final Map<TopicPartition, Long> lag;
        final long atMs;

        Sample(Map<TopicPartition, Long> lag, long atMs) {
            this.lag = lag;
            this.atMs = atMs;
        }
    }

    private final LagSource source;
    private final String group;
    private final List<String> topics;
    private final long intervalSec;
    private final long timeoutMs;
    private final long staleSec;
    private final LongSupplier clockMs;

    private volatile MeterRegistry registry;
    private volatile Sample sample;
    private final Map<TopicPartition, Boolean> bound = new ConcurrentHashMap<TopicPartition, Boolean>();
    private ScheduledExecutorService executor;
    private int consecutiveFailures;
    private long lastLogAt;
    private volatile long startedAt;

    public KafkaLagSampler(LagSource source, String group, List<String> topics, long intervalSec, long timeoutMs,
                           LongSupplier clockMs) {
        this.source = source;
        this.group = group;
        this.topics = topics;
        this.intervalSec = intervalSec;
        this.timeoutMs = timeoutMs;
        this.staleSec = Math.max(3 * intervalSec, 30);
        this.clockMs = clockMs;
    }

    /** Production source: one AdminClient, created lazily on the sampler thread (no broker contact at startup). */
    public static LagSource adminSource(final String bootstrapServers) {
        return new LagSource() {
            private AdminClient admin;

            @Override
            public synchronized Map<TopicPartition, long[]> fetch(String group, List<String> topics, long timeoutMs)
                    throws Exception {
                if (admin == null) {
                    Map<String, Object> cfg = new HashMap<String, Object>();
                    cfg.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
                    cfg.put(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, (int) timeoutMs);
                    cfg.put(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, (int) timeoutMs);
                    cfg.put(AdminClientConfig.CLIENT_ID_CONFIG, "rasio-lag-sampler");
                    admin = AdminClient.create(cfg);
                }
                Map<TopicPartition, OffsetAndMetadata> committed = admin.listConsumerGroupOffsets(group)
                        .partitionsToOffsetAndMetadata().get(timeoutMs, TimeUnit.MILLISECONDS);
                Map<TopicPartition, OffsetSpec> want = new HashMap<TopicPartition, OffsetSpec>();
                for (TopicPartition tp : committed.keySet()) {
                    if (topics.contains(tp.topic())) {
                        want.put(tp, OffsetSpec.latest());
                    }
                }
                Map<TopicPartition, long[]> out = new HashMap<TopicPartition, long[]>();
                if (want.isEmpty()) {
                    return out;
                }
                Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> ends =
                        admin.listOffsets(want).all().get(timeoutMs, TimeUnit.MILLISECONDS);
                for (Map.Entry<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> e : ends.entrySet()) {
                    out.put(e.getKey(), new long[]{committed.get(e.getKey()).offset(), e.getValue().offset()});
                }
                return out;
            }

            @Override
            public synchronized void close() {
                if (admin != null) {
                    admin.close(java.time.Duration.ofSeconds(2));
                    admin = null;
                }
            }
        };
    }

    // ===================================================================== lifecycle

    public synchronized void start() {
        if (executor != null) {
            return;
        }
        startedAt = clockMs.getAsLong();
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "kafka-lag-sampler");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleWithFixedDelay(this::sampleOnce, 1, intervalSec, TimeUnit.SECONDS);
    }

    public synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        source.close();
    }

    // ===================================================================== sampling (sampler thread)

    /** One sampling round; never throws. Public for tests. */
    public void sampleOnce() {
        try {
            Map<TopicPartition, long[]> raw = source.fetch(group, topics, timeoutMs);
            Map<TopicPartition, Long> lag = new HashMap<TopicPartition, Long>();
            for (Map.Entry<TopicPartition, long[]> e : raw.entrySet()) {
                lag.put(e.getKey(), Math.max(0, e.getValue()[1] - e.getValue()[0]));
            }
            sample = new Sample(Collections.unmodifiableMap(lag), clockMs.getAsLong());
            consecutiveFailures = 0;
            bindNew(lag.keySet());
        } catch (Throwable t) {
            if (t instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            failed(t);
        }
    }

    private void failed(Throwable t) {
        consecutiveFailures++;
        long now = clockMs.getAsLong();
        if (now - lastLogAt < LOG_EVERY_MS && lastLogAt != 0) {
            return;
        }
        lastLogAt = now;
        // E5e-S4b/K3: class name only (a message may carry SQL / table names); the detail goes to DEBUG only
        if (consecutiveFailures > WARN_AFTER_FAILURES) {
            slog.warn("kafka-lag-sampler: {} consecutive failures, lag gauges are NaN/stale: {}", consecutiveFailures,
                    t.getClass().getSimpleName());
        } else {
            slog.info("kafka-lag-sampler: sample failed ({} in a row): {}", consecutiveFailures,
                    t.getClass().getSimpleName());
        }
        slog.debug("kafka-lag-sampler: failure detail", t);
    }

    // ===================================================================== meters

    @Override
    public void bindTo(MeterRegistry reg) {
        this.registry = reg;
        Gauge.builder("rasio.exchange.kafka.lag.sample.age", this, KafkaLagSampler::sampleAgeSec).baseUnit("seconds")
                .description("seconds since the last successful AdminClient lag sample").register(reg);
        Sample s = sample;
        if (s != null) {
            bindNew(s.lag.keySet());
        }
    }

    private void bindNew(Iterable<TopicPartition> partitions) {
        MeterRegistry r = registry;
        if (r == null) {
            return;
        }
        for (final TopicPartition tp : partitions) {
            if (bound.put(tp, Boolean.TRUE) == null) {
                Gauge.builder("rasio.exchange.kafka.lag", this, m -> m.lag(tp))
                        .tags("group", group, "topic", tp.topic(), "partition", String.valueOf(tp.partition()))
                        .description("committed offset behind the log end of the group").register(r);
            }
        }
    }

    double lag(TopicPartition tp) {
        Sample s = sample;
        if (s == null || (clockMs.getAsLong() - s.atMs) / 1000 > staleSec) {
            return Double.NaN;
        }
        Long v = s.lag.get(tp);
        return v == null ? Double.NaN : v;
    }

    double sampleAgeSec() {
        Sample s = sample;
        long base = s == null ? startedAt : s.atMs;
        return base == 0 ? 0 : Math.max(0, (clockMs.getAsLong() - base) / 1000.0);
    }
}
