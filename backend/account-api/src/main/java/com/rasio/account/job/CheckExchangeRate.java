package com.rasio.account.job;

import com.rasio.account.system.CoinExchangeFactory;
import com.rasio.shared.service.CoinService;
import com.rasio.shared.util.MarketRates;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;

@Component
public class CheckExchangeRate {
    @Autowired private RestTemplate restTemplate;
    @Autowired private CoinExchangeFactory factory;
    @Autowired private CoinService coinService;

    @Scheduled(fixedDelay = 60_000)
    public void syncRate() {
        factory.getCoins().forEach((symbol, saved) -> {
            BigDecimal usd = MarketRates.read(restTemplate, "usd/{coin}", symbol);
            BigDecimal idr = MarketRates.read(restTemplate, "idr/{coin}", symbol);
            factory.set(symbol, usd == null ? saved.getUsdRate() : usd, idr);
        });
    }

    @Scheduled(cron = "0 */10 * * * *")
    public void checkIfHasNewCoin() {
        coinService.findAll().forEach(coin -> {
            if (factory.get(coin.getUnit()) == null) {
                Double usd = coin.getUsdRate();
                factory.set(coin.getUnit(), usd == null || !Double.isFinite(usd) ? BigDecimal.ZERO : BigDecimal.valueOf(usd), null);
            }
        });
    }
}
