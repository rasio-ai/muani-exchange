package com.rasio.exchange.api.config;

import com.rasio.shared.config.RasioLocaleResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;

@Configuration
public class MyLocaleResovel {
    @Bean
    public LocaleResolver localeResolver() {
        return new RasioLocaleResolver();
    }
}
