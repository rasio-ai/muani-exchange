package com.rasio.exchange.matching.consumer;

import com.alibaba.fastjson.JSON;
import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.matching.Trader.CoinTrader;
import com.rasio.exchange.matching.Trader.CoinTraderFactory;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.text.ParseException;
import java.util.List;

@Component
public class ExchangeOrderConsumer {
    private final CoinTraderFactory traders;
    private volatile ConsumerObserver observer = ConsumerObserver.NOOP;

    public ExchangeOrderConsumer(CoinTraderFactory traders) {
        this.traders = traders;
    }

    public void setObserver(ConsumerObserver observer) {
        this.observer = SafeConsumerObserver.wrap(observer);
    }

    /** Order baru dan pembatalan mengikuti urutan outbox pada partisi yang sama. */
    @KafkaListener(topics = "muani-spot-command", containerFactory = "kafkaListenerContainerFactory")
    public void handleCommands(List<ConsumerRecord<String, String>> records) throws ParseException {
        ConsumerObserver metrics = observer;
        metrics.onBatch("muani-spot-command", records.size());
        for (ConsumerRecord<String, String> record : records) {
            if (record.partition() != 0) throw new IllegalStateException("Partisi perintah Spot salah");
            ExchangeOrder order = JSON.parseObject(record.value(), ExchangeOrder.class);
            if (order == null || order.getSymbol() == null || order.getOrderId() == null) {
                throw new IllegalStateException("Perintah Spot tidak lengkap");
            }
            CoinTrader trader = traders.getTrader(order.getSymbol());
            if (trader == null || !trader.getReady() || trader.getJournal() == null) {
                throw new IllegalStateException("Matcher Spot belum siap untuk " + order.getSymbol());
            }
            metrics.onRecord(order.getSymbol());
            if ("CANCEL".equals(record.key()) || ("ADD".equals(record.key()) && trader.isTradingHalt())) {
                trader.cancel(order);
            } else if ("ADD".equals(record.key())) {
                trader.trade(order);
            } else {
                throw new IllegalStateException("Jenis perintah Spot tidak dikenal");
            }
            trader.flushJournal();
        }
    }
}
