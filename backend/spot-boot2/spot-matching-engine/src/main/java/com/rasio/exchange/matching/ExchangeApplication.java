package com.rasio.exchange.matching;

import org.springframework.context.annotation.Import;
import com.rasio.shared.config.BackendPackages;


import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.netflix.eureka.EnableEurekaClient;

@SpringBootApplication(scanBasePackages = {"com.rasio.exchange.core", "com.rasio.exchange.matching", "com.rasio.shared"})
@Import(BackendPackages.class)
@EnableDiscoveryClient
@EnableEurekaClient
public class ExchangeApplication {
    public static void main(String[] args){
        SpringApplication.run(ExchangeApplication.class,args);
    }
}
