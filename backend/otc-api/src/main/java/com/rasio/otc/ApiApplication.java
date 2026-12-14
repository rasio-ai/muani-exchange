package com.rasio.otc;

import org.springframework.context.annotation.Import;
import com.rasio.shared.config.BackendPackages;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@EnableDiscoveryClient
@SpringBootApplication(scanBasePackages = {"com.rasio.exchange.core", "com.rasio.otc", "com.rasio.otc.infra", "com.rasio.shared"})
@Import(BackendPackages.class)
public class ApiApplication {
	public static void main(String[] args) {
		SpringApplication.run(ApiApplication.class, args);
	}
}
