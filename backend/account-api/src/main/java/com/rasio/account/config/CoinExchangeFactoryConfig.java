package com.rasio.account.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.rasio.shared.entity.Coin;
import com.rasio.shared.service.CoinService;
import com.rasio.account.system.CoinExchangeFactory;

import java.math.BigDecimal;
import java.util.List;

@Configuration
public class CoinExchangeFactoryConfig {
    @Autowired
    private CoinService coinService;

    @Bean
    public CoinExchangeFactory createCoinExchangeFactory() {
        List<Coin> coinList = coinService.findAll();
        CoinExchangeFactory factory = new CoinExchangeFactory();
        coinList.forEach(coin -> {
            Double usd = coin.getUsdRate();
            factory.set(coin.getUnit(), usd == null || !Double.isFinite(usd) ? BigDecimal.ZERO : BigDecimal.valueOf(usd), null);
        });
        return factory;
    }
}
