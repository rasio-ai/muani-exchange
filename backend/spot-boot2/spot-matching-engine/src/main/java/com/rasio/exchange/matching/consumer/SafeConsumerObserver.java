package com.rasio.exchange.matching.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * E5e-S4b/K2: isolates {@link ExchangeOrderConsumer} from a faulty {@link ConsumerObserver} (e.g. a Gauge registration
 * that fails on the consumer thread). A {@link RuntimeException} is swallowed (INFO, class name only, rate-limited
 * 1 line / 60 s; stack at DEBUG); an {@link Error} is NOT caught. Success path: one extra virtual call, no allocation.
 */
final class SafeConsumerObserver implements ConsumerObserver {

    // Stable log category, not a Java class name.
    private static final Logger log = LoggerFactory.getLogger("com.rasio.exchange.matching.metrics.observer");
    private static final long LOG_EVERY_MS = 60_000;

    private final ConsumerObserver d;
    private volatile long lastLogAt;

    private SafeConsumerObserver(ConsumerObserver d) {
        this.d = d;
    }

    static ConsumerObserver wrap(ConsumerObserver o) {
        if (o == null || o == NOOP || o instanceof SafeConsumerObserver) {
            return o == null ? NOOP : o;
        }
        return new SafeConsumerObserver(o);
    }

    private void failed(String what, RuntimeException e) {
        long now = System.currentTimeMillis();
        if (now - lastLogAt >= LOG_EVERY_MS) {
            lastLogAt = now;
            log.info("metrics observer {} failed (ignored): {}", what, e.getClass().getSimpleName());
        }
        log.debug("metrics observer {} failure detail", what, e);
    }

    @Override
    public void onRecord(String symbol) {
        try {
            d.onRecord(symbol);
        } catch (RuntimeException e) {
            failed("onRecord", e);
        }
    }

    @Override
    public void onSkipped(String reason) {
        try {
            d.onSkipped(reason);
        } catch (RuntimeException e) {
            failed("onSkipped", e);
        }
    }

    @Override
    public void onCancelDropped(String symbol) {
        try {
            d.onCancelDropped(symbol);
        } catch (RuntimeException e) {
            failed("onCancelDropped", e);
        }
    }

    @Override
    public void onBatch(String topic, int size) {
        try {
            d.onBatch(topic, size);
        } catch (RuntimeException e) {
            failed("onBatch", e);
        }
    }
}
