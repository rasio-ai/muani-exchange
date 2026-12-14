package com.rasio.exchange.matching.durability;

import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeOrderStatus;
import com.rasio.exchange.core.entity.ExchangeTrade;

import java.util.List;

/** Bukti settlement yang dibaca dari transaksi MySQL. */
public interface SettlementProbe {

    /** true when the fill (identified by tradeId) was settled for BOTH of its orders, i.e. wallets were moved. */
    boolean isFillSettled(ExchangeTrade trade);

    boolean isTerminalSettled(ExchangeOrder event, ExchangeOrderStatus status);

    List<ExchangeOrder> findTradingOrders(String symbol);
}
