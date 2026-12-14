package com.rasio.swap.trading;

import org.springframework.context.annotation.Import;
import com.rasio.shared.config.BackendPackages;


import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.netflix.eureka.EnableEurekaClient;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication(scanBasePackages = {"com.rasio.shared", "com.rasio.swap.core", "com.rasio.swap.trading"})
@Import(BackendPackages.class)
@EnableDiscoveryClient
@EnableEurekaClient
public class ContractPerpetualApiApplication {

    public static void main(String[] args){
        SpringApplication.run(ContractPerpetualApiApplication.class,args);
    }
}
