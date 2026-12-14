package com.rasio.market;

import org.springframework.context.annotation.Import;
import com.rasio.shared.config.BackendPackages;


import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.netflix.eureka.EnableEurekaClient;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication(scanBasePackages = {"com.rasio.exchange.core", "com.rasio.market", "com.rasio.shared"})
@Import(BackendPackages.class)
@EnableDiscoveryClient
@EnableEurekaClient
@EnableAsync
public class MarketApplication {
    public static void main(String[] args){
        SpringApplication.run(MarketApplication.class,args);
    }
}
