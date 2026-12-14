package com.rasio.exchange.matching.metrics;

import com.rasio.exchange.matching.Trader.CoinTraderFactory;
import com.rasio.exchange.matching.consumer.ExchangeOrderConsumer;
import com.rasio.exchange.matching.durability.DurableEngine;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * E5e matcher metrics. Master flag {@code exchange.metrics.enabled} (default true, passive). OFF = this class is not
 * loaded: no binder, no sampler, no health indicator; the journal/consumer keep their NOOP observers and the
 * remaining cost is the plain {@code long++} counters of the journal (plans/engine-e5e-observability.md 3.3).
 */
@Configuration
@ConditionalOnClass(MeterRegistry.class)
@ConditionalOnProperty(prefix = "exchange.metrics", name = "enabled", havingValue = "true", matchIfMissing = true)
public class MetricsConfiguration {

    @Bean
    public DurabilityMetrics durabilityMetrics(@Value("${engine.durability.enabled:false}") boolean durable,
                                               ObjectProvider<DurableEngine> engine,
                                               ObjectProvider<CoinTraderFactory> factory,
                                               ObjectProvider<ExchangeOrderConsumer> consumer) {
        return new DurabilityMetrics(durable, engine::getIfAvailable, factory::getIfAvailable, consumer::getIfAvailable);
    }

    @Bean
    public HealthThresholds durabilityHealthThresholds(
            @Value("${exchange.metrics.health.ticker-degraded-sec:5}") long tickerDegradedSec,
            @Value("${exchange.metrics.health.ticker-down-sec:60}") long tickerDownSec,
            @Value("${exchange.metrics.health.fate-utilization-max:0.8}") double fateUtilizationMax,
            @Value("${exchange.metrics.health.commands-since-snapshot-factor:2.0}") double cssFactor,
            @Value("${exchange.metrics.health.wal-active-bytes-max:536870912}") long walActiveBytesMax,
            @Value("${engine.durability.snapshot-every-commands:100000}") long snapshotEveryCommands) {
        HealthThresholds t = new HealthThresholds();
        t.tickerDegradedSec = tickerDegradedSec;
        t.tickerDownSec = tickerDownSec;
        t.fateUtilizationMax = fateUtilizationMax;
        t.commandsSinceSnapshotFactor = cssFactor;
        t.walActiveBytesMax = walActiveBytesMax;
        t.snapshotEveryCommands = snapshotEveryCommands;
        return t;
    }

    /** Bean name "durabilityHealthIndicator" => health contributor "durability" (group {@code durability}). */
    @Bean
    public DurabilityHealthIndicator durabilityHealthIndicator(DurableEngine engine, CoinTraderFactory factory,
                                                               HealthThresholds durabilityHealthThresholds) {
        return new DurabilityHealthIndicator(engine, factory, durabilityHealthThresholds, System::currentTimeMillis);
    }

    @Bean(initMethod = "start", destroyMethod = "stop")
    @ConditionalOnProperty(prefix = "exchange.metrics.kafka-lag", name = "enabled", havingValue = "true", matchIfMissing = true)
    public KafkaLagSampler kafkaLagSampler(
            @Value("${spring.kafka.bootstrap-servers}") String servers,
            @Value("${spring.kafka.consumer.group.id}") String group,
            @Value("${exchange.metrics.kafka-lag.interval-sec:15}") long intervalSec,
            @Value("${exchange.metrics.kafka-lag.timeout-ms:5000}") long timeoutMs,
            @Value("${exchange.metrics.kafka-lag.topics:muani-spot-command}") String topics) {
        List<String> list = new ArrayList<String>(Arrays.asList(topics.trim().split("\\s*,\\s*")));
        list.removeIf(String::isEmpty);
        return new KafkaLagSampler(KafkaLagSampler.adminSource(servers), group, list, intervalSec, timeoutMs,
                System::currentTimeMillis);
    }
}
