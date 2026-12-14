package com.rasio.exchange.matching.Trader;

import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeTrade;

import java.util.List;

/**
 * E1 durability seam of {@link CoinTrader}. When no journal is attached ({@code null}, the default)
 * the matcher behaves exactly like before E1. When attached, every accepted command is appended to a
 * write-ahead log BEFORE it mutates the book, and all commands are serialised on {@link #lock()} so
 * the log order is the execution order (a precondition for deterministic replay).
 *
 * All callbacks except {@link #flush()} are invoked while the caller holds {@link #lock()}.
 * A command is: {@code beforeOrder|beforeCancel} ... {@code onXxx} callbacks ... {@code commit}.
 */
public interface TradeJournal {

    /** Monitor that serialises commands, snapshots and flushes of one symbol. */
    Object lock();

    /**
     * An order is about to be matched. Returns false when it must be ignored (already seen -
     * Kafka redelivery - or tombstoned by an earlier cancel).
     * Throws if the command cannot be made durable (caller must then NOT match it).
     */
    boolean beforeOrder(ExchangeOrder order);

    /**
     * A cancel command is about to be executed. Always accepted: a repeated cancel is harmless because a miss is
     * answered from the fate registry with an idempotent re-emit.
     */
    void beforeCancel(ExchangeOrder cancelRequest);

    /** Fills produced by the current command; assigns {@link ExchangeTrade#getTradeId()} and logs them. */
    void onFills(List<ExchangeTrade> trades);

    /** Orders fully matched by the current command (final traded amount / turnover). */
    void onCompleted(List<ExchangeOrder> orders);

    /** An order was removed from the book by a cancel command. */
    void onCancelled(ExchangeOrder removed);

    /** Matching an accepted order threw (the caller refunds it); the journal must treat it as terminal. */
    void onTradeFailed(ExchangeOrder order);

    /** The cancel found no order in the book: decide what (if anything) must be re-emitted. */
    CancelOutcome resolveCancelMiss(ExchangeOrder cancelRequest);

    /** The current command is finished (also called after a failure): writes its commit record. */
    void commit();

    /**
     * Group commit: pushes the WAL buffer to the OS (disk when fsync) and then releases the Kafka messages that
     * were held back until their WAL records were durable. Takes {@link #lock()} itself.
     */
    void flush();
}
