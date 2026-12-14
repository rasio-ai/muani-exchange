package com.rasio.exchange.api.job;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Slf4j
@Component
public class SpotOrderOutboxPublisher {
    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;

    public SpotOrderOutboxPublisher(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka) {
        this.jdbc = jdbc;
        this.kafka = kafka;
    }

    // ponytail: one Spot API replica. Coordinate publishers before adding replicas.
    @Scheduled(fixedDelay = 1000)
    public void publish() {
        List<Map<String, Object>> rows;
        try {
            rows = jdbc.queryForList("SELECT id, kind, body FROM spot_order_outbox ORDER BY id LIMIT 100");
        } catch (DataAccessException e) {
            log.warn("Cannot read Spot outbox ({})", errorType(e));
            return;
        }
        for (Map<String, Object> row : rows) {
            long id = ((Number) row.get("id")).longValue();
            String kind = (String) row.get("kind");
            if (!"ADD".equals(kind) && !"CANCEL".equals(kind)) {
                log.error("Invalid command kind in Spot outbox row {}", id);
                return;
            }
            try {
                kafka.send("muani-spot-command", 0, kind, (String) row.get("body")).get(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Interrupted while awaiting Kafka acknowledgement for Spot outbox row {}", id);
                return;
            } catch (ExecutionException | TimeoutException | RuntimeException e) {
                log.warn("Kafka send not acknowledged for Spot outbox row {} ({})", id, errorType(e));
                return;
            }
            try {
                if (jdbc.update("DELETE FROM spot_order_outbox WHERE id = ?", id) != 1) {
                    log.warn("Spot outbox row {} missing after Kafka acknowledgement", id);
                    return;
                }
            } catch (DataAccessException e) {
                log.warn("Cannot delete acknowledged Spot outbox row {} ({})", id, errorType(e));
                return;
            }
        }
    }

    private static String errorType(Throwable error) {
        return NestedExceptionUtils.getMostSpecificCause(error).getClass().getSimpleName();
    }
}
