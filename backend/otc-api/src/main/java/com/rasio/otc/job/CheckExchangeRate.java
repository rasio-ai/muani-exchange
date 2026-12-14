package com.rasio.otc.job;

import com.rasio.otc.coin.CoinExchangeFactory;
import com.rasio.shared.entity.OtcCoin;
import com.rasio.shared.service.OtcCoinService;
import com.rasio.shared.util.MarketRates;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
public class CheckExchangeRate {
    @Autowired private RestTemplate restTemplate;
    @Autowired private CoinExchangeFactory factory;
    @Autowired private OtcCoinService otcCoinService;

    @Scheduled(fixedDelay = 20_000)
    public void syncRate() {
        sync("USDT");
        for (OtcCoin coin : otcCoinService.getNormalCoin()) {
            if (!"USDT".equals(coin.getUnit())) sync(coin.getUnit());
        }
    }

    private void sync(String symbol) {
        if (symbol != null) factory.set(symbol, MarketRates.read(restTemplate, "otc-idr/{coin}", symbol));
    }
}
