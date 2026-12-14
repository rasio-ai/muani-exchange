package com.rasio.exchange.matching.consumer;

/**
 * E5e: passive hooks of {@link ExchangeOrderConsumer} (thread of the Kafka consumer, OUTSIDE the journal lock,
 * never inside {@code CoinTrader.trade}). No Micrometer types; {@link #NOOP} is the default so a context without
 * metrics behaves exactly as before. Implementations must be cheap and must not throw.
 */
public interface ConsumerObserver {

    ConsumerObserver NOOP = new ConsumerObserver() {
    };

    String SKIP_UNPARSEABLE = "unparseable";
    String SKIP_EMPTY = "empty";
    String SKIP_NO_SYMBOL = "no_symbol";

    /** one valid command (order or cancel) accepted by the R1 guard. */
    default void onRecord(String symbol) {
    }

    /** R1 guard dropped a record; reason is one of the SKIP_* constants. */
    default void onSkipped(String reason) {
    }

    /** a cancel was skipped silently because the trader is not ready (no cancel-success is emitted). */
    default void onCancelDropped(String symbol) {
    }

    /** one listener invocation (one Kafka poll batch). */
    default void onBatch(String topic, int size) {
    }
}
