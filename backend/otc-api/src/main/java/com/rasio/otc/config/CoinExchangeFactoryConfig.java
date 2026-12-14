package com.rasio.otc.config;

import com.rasio.otc.coin.CoinExchangeFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CoinExchangeFactoryConfig {
    @Bean
    public CoinExchangeFactory getCoinExchangeFactory() {
        return new CoinExchangeFactory();
    }
}
