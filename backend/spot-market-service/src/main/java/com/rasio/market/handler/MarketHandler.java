package com.rasio.market.handler;

import com.rasio.exchange.core.entity.CoinThumb;
import com.rasio.exchange.core.entity.ExchangeTrade;
import com.rasio.exchange.core.entity.KLine;

public interface MarketHandler {

    /**
     * Simpan informasi transaksi
     * @param exchangeTrade
     */
    void handleTrade(String symbol, ExchangeTrade exchangeTrade, CoinThumb thumb);


    /**
     * Simpan data candlestick
     *
     * @param kLine
     */
    void handleKLine(String symbol,KLine kLine);
}
