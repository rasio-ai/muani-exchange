package com.rasio.shared.kafka;

import java.util.Map;

import org.apache.kafka.clients.producer.Partitioner;
import org.apache.kafka.common.Cluster;

public class kafkaPartitioner implements Partitioner {

	@Override
	public void configure(Map<String, ?> configs) {
		
	}

	@Override
	public int partition(String topic, Object key, byte[] keyBytes, Object value, byte[] valueBytes, Cluster cluster) {
        // Data terkait perdagangan didistribusikan secara acak; data lainnya masuk ke partisi 0
		if(topic.startsWith("exchange")) {
            return random();
        }else {
        	return 0;
        }
	}

	@Override
	public void close() {
		
	}
	
	private static int random() {
		return (int)(Math.random()*9)+1;
	}
}
