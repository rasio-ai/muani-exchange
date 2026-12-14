package com.rasio.swap.trading.handler;

import com.rasio.swap.core.entity.CoinThumb;
import com.rasio.swap.core.entity.ContractTrade;
import com.rasio.swap.core.entity.KLine;
import org.apache.http.annotation.Contract;

import java.util.List;

public interface MarketHandler {

    /**
     * Simpan informasi transaksi
     */
    void handleTrade(String symbol, CoinThumb thumb);

    /**
     * Kirim informasi perdagangan (digunakan oleh Netty)
     */
    void handleTrades(String symbol, List<ContractTrade> contractTrades, CoinThumb thumb);

    /**
     * Simpan data candlestick
     *
     * @param kLine
     */
    void handleKLine(String symbol, KLine kLine);
}
