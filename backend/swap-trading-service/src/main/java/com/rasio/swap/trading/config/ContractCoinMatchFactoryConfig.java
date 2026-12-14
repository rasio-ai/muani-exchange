package com.rasio.swap.trading.config;

import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@Slf4j
public class ContractCoinMatchFactoryConfig {
    @Bean
    public ContractCoinMatchFactory getContractCoinMatchFactory() {

        ContractCoinMatchFactory factory = new ContractCoinMatchFactory();
        return factory;

    }
}
