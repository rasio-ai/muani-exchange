package com.rasio.market.consumer;

import com.alibaba.fastjson.JSON;
import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeTrade;
import com.rasio.exchange.core.entity.TradePlate;
import com.rasio.exchange.core.service.ExchangeOrderService;
import com.rasio.market.job.ExchangePushJob;
import com.rasio.market.processor.CoinProcessor;
import com.rasio.market.processor.CoinProcessorFactory;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class ExchangeTradeConsumer {
    private static final Logger log = LoggerFactory.getLogger(ExchangeTradeConsumer.class);
    private final CoinProcessorFactory processors;
    private final ExchangeOrderService orders;
    private final ExchangePushJob push;
    private final boolean secondReferrerAward;

    public ExchangeTradeConsumer(CoinProcessorFactory processors, ExchangeOrderService orders, ExchangePushJob push,
                                 @Value("${second.referrer.award}") boolean secondReferrerAward) {
        this.processors = processors;
        this.orders = orders;
        this.push = push;
        this.secondReferrerAward = secondReferrerAward;
    }

    /** Semua hasil matcher masuk satu partisi; offset baru maju sesudah SQL dikomit. */
    @KafkaListener(topics = "muani-spot-settlement", containerFactory = "spotSettlementListenerFactory")
    public void settle(List<ConsumerRecord<String, String>> records) {
        for (ConsumerRecord<String, String> record : records) {
            if (record.partition() != 0) throw new IllegalStateException("Partisi settlement Spot salah");
            String type = record.key();
            if ("exchange-trade".equals(type)) {
                List<ExchangeTrade> applied = new ArrayList<>();
                for (ExchangeTrade trade : JSON.parseArray(record.value(), ExchangeTrade.class)) {
                    if (orders.processExchangeTrade(trade, secondReferrerAward)) applied.add(trade);
                }
                publishMarket(applied);
            } else if ("exchange-order-completed".equals(type)) {
                for (ExchangeOrder order : JSON.parseArray(record.value(), ExchangeOrder.class)) {
                    orders.tradeCompleted(order.getOrderId(), order.getTradedAmount(), order.getTurnover());
                }
            } else if ("exchange-order-cancel-success".equals(type)) {
                ExchangeOrder order = JSON.parseObject(record.value(), ExchangeOrder.class);
                orders.cancelOrder(order.getOrderId(), order.getTradedAmount(), order.getTurnover());
            } else {
                throw new IllegalStateException("Jenis settlement Spot tidak dikenal");
            }
        }
    }

    private void publishMarket(List<ExchangeTrade> trades) {
        if (trades.isEmpty()) return;
        // ponytail: siaran pasar lokal tidak menentukan saldo. Data referensi utama berasal dari HTX.
        try {
            String symbol = trades.get(0).getSymbol();
            CoinProcessor processor = processors.getProcessor(symbol);
            if (processor != null) processor.process(trades);
            push.addTrades(symbol, trades);
        } catch (Exception ex) {
            log.warn("Siaran pasar Spot gagal setelah settlement", ex);
        }
    }

    @KafkaListener(topics = "exchange-trade-plate", containerFactory = "kafkaListenerContainerFactory")
    public void handleTradePlate(List<ConsumerRecord<String, String>> records) {
        for (ConsumerRecord<String, String> record : records) {
            try {
                TradePlate plate = JSON.parseObject(record.value(), TradePlate.class);
                push.addPlates(plate.getSymbol(), plate);
            } catch (RuntimeException ex) {
                log.warn("Pembaruan order book Spot gagal", ex);
            }
        }
    }
}
