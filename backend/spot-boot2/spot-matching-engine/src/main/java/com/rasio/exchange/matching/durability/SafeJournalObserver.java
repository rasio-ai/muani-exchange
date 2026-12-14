package com.rasio.exchange.matching.durability;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * E5e-S4b/K2: isolates the journal/engine from a faulty {@link JournalObserver}. A {@link RuntimeException} of the
 * observer is swallowed (INFO, class name only, rate-limited 1 line / 60 s; full stack at DEBUG); an {@link Error}
 * (OOM, ...) is NOT caught. Cost on the success path: one extra virtual call per callback (per flush / snapshot, never
 * per order) and no allocation. {@link #wrap} is idempotent and keeps {@link JournalObserver#NOOP} as is (the journal
 * compares against NOOP by identity to skip all instrumentation).
 */
final class SafeJournalObserver implements JournalObserver {

    private static final Logger log = LoggerFactory.getLogger("com.rasio.exchange.matching.metrics.observer");
    private static final long LOG_EVERY_MS = 60_000;

    private final JournalObserver d;
    private volatile long lastLogAt;

    private SafeJournalObserver(JournalObserver d) {
        this.d = d;
    }

    static JournalObserver wrap(JournalObserver o) {
        if (o == null || o == NOOP || o instanceof SafeJournalObserver) {
            return o == null ? NOOP : o;
        }
        return new SafeJournalObserver(o);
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
    public void onFlush(long nanos, long bytes, long commands) {
        try {
            d.onFlush(nanos, bytes, commands);
        } catch (RuntimeException e) {
            failed("onFlush", e);
        }
    }

    @Override
    public void onFsync(long nanos) {
        try {
            d.onFsync(nanos);
        } catch (RuntimeException e) {
            failed("onFsync", e);
        }
    }

    @Override
    public void onSnapshot(long nanos, long bytes) {
        try {
            d.onSnapshot(nanos, bytes);
        } catch (RuntimeException e) {
            failed("onSnapshot", e);
        }
    }

    @Override
    public void onPublishFailure(String topic) {
        try {
            d.onPublishFailure(topic);
        } catch (RuntimeException e) {
            failed("onPublishFailure", e);
        }
    }

    @Override
    public void onJournalAdded(String symbol) {
        try {
            d.onJournalAdded(symbol);
        } catch (RuntimeException e) {
            failed("onJournalAdded", e);
        }
    }
}
