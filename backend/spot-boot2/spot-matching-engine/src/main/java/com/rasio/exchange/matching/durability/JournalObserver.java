package com.rasio.exchange.matching.durability;

/**
 * E5e: passive observation hooks of the durability layer. No Micrometer types here, so {@link Wal} /
 * {@link DurableJournal} stay pure and benchmarkable without Spring. {@link #NOOP} is the default: with it the
 * journal takes no {@code nanoTime}, builds no snapshot and writes no volatile.
 *
 * Callbacks run on the thread that owns the event (flush/snapshot: under the journal lock, per BATCH, never per
 * order; publish failure: the Kafka producer callback thread). Implementations must be cheap and must not throw.
 */
public interface JournalObserver {

    JournalObserver NOOP = new JournalObserver() {
    };

    /** WAL group commit that wrote {@code bytes} &gt; 0 for {@code commands} commands. */
    default void onFlush(long nanos, long bytes, long commands) {
    }

    /** {@code channel.force} of the WAL (only when fsync is ON). */
    default void onFsync(long nanos) {
    }

    default void onSnapshot(long nanos, long bytes) {
    }

    default void onPublishFailure(String topic) {
    }

    /** A journal was registered (boot, start-trader, reset-trader): the observer may bind per-symbol meters. */
    default void onJournalAdded(String symbol) {
    }
}
