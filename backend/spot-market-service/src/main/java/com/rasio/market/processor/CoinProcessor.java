package com.rasio.market.processor;

import java.math.BigDecimal;
import java.util.List;

import com.rasio.market.component.CoinExchangeRate;
import com.rasio.exchange.core.entity.CoinThumb;
import com.rasio.exchange.core.entity.ExchangeTrade;
import com.rasio.exchange.core.entity.KLine;
import com.rasio.market.handler.MarketHandler;
import com.rasio.market.service.MarketService;

public interface CoinProcessor {

    void setIsHalt(boolean status);

    void setIsStopKLine(boolean stop);
    
    boolean isStopKline();
    /**
     * Proses informasi transaksi yang baru dihasilkan
     * @param trades
     * @return
     */
    void process(List<ExchangeTrade> trades);

    /**
     * Tambahkan penyimpanan
     * @param storage
     */
    void addHandler(MarketHandler storage);

    CoinThumb getThumb();

    BigDecimal recentTradePrice(long notBefore, long now);

    void setMarketService(MarketService service);

    void generateKLine(int range, int field, long time);

    void generateKLine1min(int range, int field, long time);

    KLine getKLine();

    void initializeThumb();

    void autoGenerate();

    void resetThumb();

    void setExchangeRate(CoinExchangeRate coinExchangeRate);

    void update24HVolume(long time);

    void initializeUsdRate();

    void generateKLine(long time, int minute, int hour);
}
