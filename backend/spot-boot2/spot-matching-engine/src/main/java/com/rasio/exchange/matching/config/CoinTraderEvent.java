package com.rasio.exchange.matching.config;

import com.rasio.exchange.matching.Trader.CoinTraderFactory;
import com.rasio.exchange.matching.durability.DurableEngine;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.stereotype.Component;

@Component
public class CoinTraderEvent implements ApplicationListener<ContextRefreshedEvent> {
    private final CoinTraderFactory traders;
    private final DurableEngine engine;
    private final KafkaListenerEndpointRegistry listeners;

    public CoinTraderEvent(CoinTraderFactory traders, DurableEngine engine, KafkaListenerEndpointRegistry listeners) {
        this.traders = traders;
        this.engine = engine;
        this.listeners = listeners;
    }

    @Override
    public void onApplicationEvent(ContextRefreshedEvent event) {
        engine.bootstrapAll(traders);
        listeners.getListenerContainers().forEach(container -> container.start());
    }
}
