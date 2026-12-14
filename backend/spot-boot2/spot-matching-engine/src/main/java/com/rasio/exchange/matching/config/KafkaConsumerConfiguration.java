package com.rasio.exchange.matching.config;

import java.util.HashMap;
import java.util.Map;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.KafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * E2a-S4 consumer wiring. The E1 guarantee "offset committed =&gt; command is in the WAL" rests on three facts that
 * are pinned HERE instead of being left to library defaults:
 * <ol>
 *   <li>{@code enable.auto.commit=false} (the client never commits on its own),</li>
 *   <li>{@code AckMode.BATCH}: the container commits the offsets of a poll only AFTER the batch listener returned
 *       (the listener flushes the WAL in a {@code finally}, so flush happens-before commit),</li>
 *   <li>an error handler that never commits a failed batch (see {@link #batchErrorHandler(long)}).</li>
 * </ol>
 */
@Configuration
@EnableKafka
public class KafkaConsumerConfiguration {

	/** Pause between redeliveries of a failed batch. */
	static final long RETRY_INTERVAL_MS = 1000L;

	@Value("${spring.kafka.bootstrap-servers}")
	private String servers;
	@Value("${spring.kafka.consumer.session.timeout}")
	private String sessionTimeout;
	@Value("${spring.kafka.consumer.auto.commit.interval}")
	private String autoCommitInterval;
	@Value("${spring.kafka.consumer.group.id}")
	private String groupId;
	@Value("${spring.kafka.consumer.auto.offset.reset}")
	private String autoOffsetReset;
	@Value("${spring.kafka.consumer.concurrency}")
	private int concurrency;
	@Value("${spring.kafka.consumer.maxPollRecordsConfig}")
	private int maxPollRecordsConfig;

	/**
	 * Pure map builder (no Spring needed). {@code enable.auto.commit} is forced to false: the property
	 * {@code spring.kafka.consumer.enable.auto.commit} is deliberately no longer read, because flipping it to true
	 * would silently break the flush-before-commit invariant.
	 * {@code max.poll.interval.ms} is left at the client default (300000, identical in 0.10.2 and 3.1).
	 */
	public static Map<String, Object> frozenConsumerConfigs(String servers, String autoCommitInterval,
			String sessionTimeout, String groupId, String autoOffsetReset, int maxPollRecords) {
		Map<String, Object> propsMap = new HashMap<>();
		propsMap.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, servers);
		propsMap.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
		propsMap.put(ConsumerConfig.AUTO_COMMIT_INTERVAL_MS_CONFIG, autoCommitInterval);
		propsMap.put(ConsumerConfig.SESSION_TIMEOUT_MS_CONFIG, sessionTimeout);
		propsMap.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
		propsMap.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
		propsMap.put(ConsumerConfig.GROUP_ID_CONFIG, groupId);
		propsMap.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, autoOffsetReset);
		propsMap.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, maxPollRecords); // records per batch (benchmark batch = 50)
		return propsMap;
	}

	/**
	 * Error policy of the batch listeners: a batch whose listener threw is NEVER committed. The failed batch is
	 * redelivered to the listener (same records, every {@code intervalMs}) until it succeeds; each attempt flushes
	 * the WAL again (listener {@code finally}) and the journal's fate registry drops commands it already saw, so
	 * redelivery is idempotent.
	 *
	 * Evidence for the choice (kept in plans/e2a-s4-diff.md): spring-kafka 1.1.8 (old) had ackOnError=true and a
	 * BatchLoggingErrorHandler, i.e. a failed batch WAS committed after logging (commands after the failing record
	 * were lost); spring-kafka 2.8 DefaultErrorHandler default (FixedBackOff 0ms, 9 retries) would commit after 10
	 * failed attempts. Both can commit a command that never reached the WAL; this handler cannot.
	 *
	 * ponytail: unlimited retry means a permanently poisonous record blocks its partition (visible in the log, one
	 * ERROR per attempt) instead of being skipped. Add a dead-letter recoverer when E2c introduces a DLQ topic.
	 */
	public static CommonErrorHandler batchErrorHandler(long intervalMs) {
		return new DefaultErrorHandler(new FixedBackOff(intervalMs, FixedBackOff.UNLIMITED_ATTEMPTS));
	}

	/** Container factory for the batch listeners; static so the interop test builds exactly the production one. */
	public static ConcurrentKafkaListenerContainerFactory<String, String> batchContainerFactory(
			ConsumerFactory<String, String> consumerFactory, int concurrency, long retryIntervalMs) {
		ConcurrentKafkaListenerContainerFactory<String, String> factory = new ConcurrentKafkaListenerContainerFactory<>();
		factory.setConsumerFactory(consumerFactory);
		factory.setConcurrency(concurrency);
		factory.getContainerProperties().setPollTimeout(1500);
		factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.BATCH);
		factory.setBatchListener(true);
		factory.setCommonErrorHandler(batchErrorHandler(retryIntervalMs));
		return factory;
	}

	public Map<String, Object> consumerConfigs() {
		return frozenConsumerConfigs(servers, autoCommitInterval, sessionTimeout, groupId, autoOffsetReset,
				maxPollRecordsConfig);
	}

	public ConsumerFactory<String, String> consumerFactory() {
		return new DefaultKafkaConsumerFactory<>(consumerConfigs());
	}

	@Bean
	public KafkaListenerContainerFactory<ConcurrentMessageListenerContainer<String, String>> kafkaListenerContainerFactory() {
		ConcurrentKafkaListenerContainerFactory<String, String> factory = batchContainerFactory(consumerFactory(), concurrency, RETRY_INTERVAL_MS);
		factory.setAutoStartup(false);
		return factory;
	}

}
