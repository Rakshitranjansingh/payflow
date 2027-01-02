package com.rakshit.payflow.infra;
import com.rakshit.payflow.domain.OutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
/**
 * Publishes unpublished outbox rows to Kafka, oldest first.
 * At-least-once: if we crash after Kafka accepts but before markPublished
 * commits, the row is sent again. Consumers must be idempotent (Phase 2B).
 */
@Component
public class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    public static final String TOPIC = "payment-events";
    private final OutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    public OutboxRelay(OutboxRepository outbox, KafkaTemplate<String, String> kafka) {
        this.outbox = outbox; this.kafka = kafka;
    }
    @Scheduled(fixedDelayString = "${payflow.outbox.poll-ms:2000}")
    @Transactional
    public void publishPending() {
        for (var event : outbox.findTop50ByPublishedAtIsNullOrderByCreatedAtAsc()) {
            try {
                kafka.send(TOPIC, event.getAggregateId().toString(), event.getPayload())
                     .get(); // wait for broker ack before marking published
                event.markPublished();
                log.info("Published {} for payment {}", event.getEventType(), event.getAggregateId());
            } catch (Exception e) {
                log.warn("Outbox publish failed for {}, will retry", event.getId(), e);
                return; // keep order; retry next poll
            }
        }
    }
}
