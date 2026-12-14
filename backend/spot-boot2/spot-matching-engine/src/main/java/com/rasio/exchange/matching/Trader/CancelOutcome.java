package com.rasio.exchange.matching.Trader;

import com.rasio.exchange.core.entity.ExchangeOrder;

/**
 * Result of {@link CoinTrader#cancel(ExchangeOrder)}: tells the consumer which event (if any) to emit.
 * Without a journal this reproduces the legacy contract (event only when the order was found).
 */
public final class CancelOutcome {

    public enum Kind {
        /** nothing to emit */
        NONE,
        /** order removed from the book now: emit exchange-order-cancel-success */
        CANCELED,
        /** order was already cancelled/tombstoned: re-emit exchange-order-cancel-success (idempotent downstream) */
        REEMIT_CANCEL,
        /** order was already completed: re-emit exchange-order-completed (idempotent downstream) */
        REEMIT_COMPLETED
    }

    private static final CancelOutcome NONE = new CancelOutcome(Kind.NONE, null);

    private final Kind kind;
    private final ExchangeOrder order;

    private CancelOutcome(Kind kind, ExchangeOrder order) {
        this.kind = kind;
        this.order = order;
    }

    public static CancelOutcome none() {
        return NONE;
    }

    public static CancelOutcome canceled(ExchangeOrder order) {
        return new CancelOutcome(Kind.CANCELED, order);
    }

    public static CancelOutcome reemitCancel(ExchangeOrder order) {
        return new CancelOutcome(Kind.REEMIT_CANCEL, order);
    }

    public static CancelOutcome reemitCompleted(ExchangeOrder order) {
        return new CancelOutcome(Kind.REEMIT_COMPLETED, order);
    }

    public Kind getKind() {
        return kind;
    }

    /** Order carrying the authoritative traded amount / turnover; null for NONE. */
    public ExchangeOrder getOrder() {
        return order;
    }

    public boolean isCancelEvent() {
        return kind == Kind.CANCELED || kind == Kind.REEMIT_CANCEL;
    }
}
