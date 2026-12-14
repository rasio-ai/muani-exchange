package com.rasio.exchange.matching.durability;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.util.concurrent.ListenableFuture;
import org.springframework.util.concurrent.SettableListenableFuture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * "WAL before publish" gate. The matcher thinks it talks to Kafka, but every message is parked here and only
 * released to the real template by {@link DurableJournal#flush()} after the WAL records that produced it were
 * written. While the journal replays the log the gate is suppressed (replayed output is never re-sent; recovery
 * re-publishes only what settlement has not seen).
 *
 * Order-book plate messages are full snapshots, so only the latest one per side is kept (and they are not
 * awaited when released): this keeps the gate small under heavy order flow.
 *
 * Thread safety: all mutable state is guarded by {@code held}; {@code suppress} is volatile.
 *
 * E2a-S4 (spring-kafka 2.8): {@code send(topic,data)} is the call the matcher uses, but in 2.8 EVERY send variant
 * (key/value, ProducerRecord, Message, sendDefault) ends in the protected {@link #doSend(ProducerRecord)}. It is
 * intercepted too, so no variant can bypass the gate and hit the (never configured) real producer.
 * ponytail: record key/headers/partition are dropped when parked (the matcher never sets them and the journal
 * releases by topic+payload); keep them if a keyed message is ever emitted through the gate.
 */
public final class GatedKafkaTemplate extends KafkaTemplate<String, String> {

    static final String PLATE_TOPIC = "exchange-trade-plate";
    private static final String DIRECTION_KEY = "\"direction\":\"";

    /** One group-commit worth of held messages. */
    static final class Batch {
        final List<String[]> acked = new ArrayList<String[]>();
        final List<String> plates = new ArrayList<String>(2);

        boolean isEmpty() {
            return acked.isEmpty() && plates.isEmpty();
        }
    }

    private final List<String[]> held = new ArrayList<String[]>();
    private String plateBuy;
    private String plateSell;
    private volatile boolean suppress;

    public GatedKafkaTemplate() {
        // the producer factory is never used: every send variant is intercepted
        super(new DefaultKafkaProducerFactory<String, String>(new HashMap<String, Object>()));
    }

    @Override
    public ListenableFuture<SendResult<String, String>> send(String topic, String data) {
        hold(topic, data);
        return completed();
    }

    /** Choke point of all other send variants in spring-kafka 2.8 (key/value, ProducerRecord, Message, sendDefault). */
    @Override
    protected ListenableFuture<SendResult<String, String>> doSend(ProducerRecord<String, String> record) {
        hold(record.topic(), record.value());
        return completed();
    }

    private void hold(String topic, String data) {
        if (suppress) {
            return;
        }
        synchronized (held) {
            if (PLATE_TOPIC.equals(topic)) {
                int i = data.indexOf(DIRECTION_KEY);
                char side = i >= 0 && i + DIRECTION_KEY.length() < data.length() ? data.charAt(i + DIRECTION_KEY.length()) : '?';
                if (side == 'B') {
                    plateBuy = data;
                } else if (side == 'S') {
                    plateSell = data;
                } else {
                    held.add(new String[]{topic, data});
                }
            } else {
                held.add(new String[]{topic, data});
            }
        }
    }

    private static ListenableFuture<SendResult<String, String>> completed() {
        SettableListenableFuture<SendResult<String, String>> f = new SettableListenableFuture<SendResult<String, String>>();
        f.set(null);
        return f;
    }

    public void setSuppress(boolean suppress) {
        this.suppress = suppress;
        if (suppress) {
            synchronized (held) {
                held.clear();
                plateBuy = null;
                plateSell = null;
            }
        }
    }

    List<String[]> settlementSince(int start) {
        synchronized (held) {
            List<String[]> out = new ArrayList<>();
            for (int i = start; i < held.size(); i++) {
                String[] message = held.get(i);
                if (!PLATE_TOPIC.equals(message[0])) out.add(message);
            }
            return out;
        }
    }

    int pendingMessages() {
        synchronized (held) { return held.size(); }
    }

    Batch drain() {
        Batch b = new Batch();
        synchronized (held) {
            b.acked.addAll(held);
            held.clear();
            if (plateBuy != null) {
                b.plates.add(plateBuy);
                plateBuy = null;
            }
            if (plateSell != null) {
                b.plates.add(plateSell);
                plateSell = null;
            }
        }
        return b;
    }

    boolean isEmpty() {
        synchronized (held) {
            return held.isEmpty() && plateBuy == null && plateSell == null;
        }
    }
}
