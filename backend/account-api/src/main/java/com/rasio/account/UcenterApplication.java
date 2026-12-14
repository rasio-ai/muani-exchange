package com.rasio.account;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.boot.autoconfigure.AutoConfigurationExcludeFilter;
import org.springframework.boot.context.TypeExcludeFilter;

import org.springframework.context.annotation.Import;
import com.rasio.shared.config.BackendPackages;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration;
import org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 06 Februari 2020
 *
 *exclude = {MongoAutoConfiguration.class,MongoDataAutoConfiguration.class}
 * Nonaktifkan konfigurasi mongodb bawaan springboot (localhost). Aplikasi tetap bisa berjalan tanpa menonaktifkannya, tetapi akan menampilkan pesan kesalahan setiap kali dimulai
 */

@SpringBootApplication(scanBasePackages = {"com.rasio.account", "com.rasio.exchange.core", "com.rasio.otc.infra", "com.rasio.shared"})
@ComponentScan(basePackages = {"com.rasio.account", "com.rasio.exchange.core", "com.rasio.otc.infra", "com.rasio.shared"}, excludeFilters = {
        @ComponentScan.Filter(type = FilterType.CUSTOM, classes = {TypeExcludeFilter.class, AutoConfigurationExcludeFilter.class}),
        @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = {com.rasio.otc.infra.config.HttpSessionConfig.class, com.rasio.otc.infra.config.RedisCacheConfig.class})})
@Import(BackendPackages.class)
@EnableScheduling
@EnableDiscoveryClient
public class UcenterApplication {
    public static void main(String[] args) {
        SpringApplication.run(UcenterApplication.class, args);
    }
}
