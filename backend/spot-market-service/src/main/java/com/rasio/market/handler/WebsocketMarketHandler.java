package com.rasio.market.handler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import com.rasio.exchange.core.entity.CoinThumb;
import com.rasio.exchange.core.entity.ExchangeTrade;
import com.rasio.exchange.core.entity.KLine;
import com.rasio.market.job.ExchangePushJob;

@Slf4j
@Component
public class WebsocketMarketHandler implements MarketHandler{
    @Autowired
    private SimpMessagingTemplate messagingTemplate;
    @Autowired
    private ExchangePushJob pushJob;

    /**
     * Kirim informasi ringkas aset
     * @param symbol
     * @param exchangeTrade
     * @param thumb
     */
    @Override
    public void handleTrade(String symbol, ExchangeTrade exchangeTrade, CoinThumb thumb) {
        //Kirim ringkasan data pasar
        pushJob.addThumb(symbol,thumb);
    }

    @Override
    public void handleKLine(String symbol, KLine kLine) {
        //Kirim data candlestick
        messagingTemplate.convertAndSend("/topic/market/kline/"+symbol,kLine);
    }
}
