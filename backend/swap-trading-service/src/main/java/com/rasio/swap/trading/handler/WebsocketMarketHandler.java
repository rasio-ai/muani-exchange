package com.rasio.swap.trading.handler;

import com.rasio.swap.core.entity.CoinThumb;
import com.rasio.swap.core.entity.ContractTrade;
import com.rasio.swap.core.entity.KLine;
import com.rasio.swap.trading.job.ExchangePushJob;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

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
     * @param thumb
     */
    @Override
    public void handleTrade(String symbol, CoinThumb thumb) {
        //Kirim ringkasan data pasar
        pushJob.addThumb(symbol,thumb);
    }

    @Override
    public void handleTrades(String symbol, List<ContractTrade> contractTrades, CoinThumb thumb) {

    }

    @Override
    public void handleKLine(String symbol, KLine kLine) {
        //Kirim data candlestick
        messagingTemplate.convertAndSend("/topic/swap/kline/"+symbol,kLine);
    }
}
