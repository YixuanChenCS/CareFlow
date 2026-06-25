package com.pm.patientservice.service;

import com.pm.patientservice.model.KafkaOutboxEvent;
import com.pm.patientservice.model.KafkaOutboxStatus;
import com.pm.patientservice.repository.KafkaOutboxEventRepository;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

@Service
public class KafkaOutboxService {

    private final KafkaOutboxEventRepository kafkaOutboxEventRepository;
    private final long retryDelayMs;
    private final int batchSize;
    private final int maxAttempts;

    public KafkaOutboxService(
            KafkaOutboxEventRepository kafkaOutboxEventRepository,
            @Value("${patient.kafka.outbox.retry-delay-ms:30000}") long retryDelayMs,
            @Value("${patient.kafka.outbox.batch-size:20}") int batchSize,
            @Value("${patient.kafka.outbox.max-attempts:10}") int maxAttempts
    ) {
        this.kafkaOutboxEventRepository = kafkaOutboxEventRepository;
        this.retryDelayMs = retryDelayMs;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
    }

    @Transactional
    public void saveFailedEvent(String topic, String eventType, String aggregateId, byte[] payload, String errorMessage) {
        KafkaOutboxEvent event = new KafkaOutboxEvent();
        event.setTopic(topic);
        event.setEventType(eventType);
        event.setAggregateId(aggregateId);
        event.setPayload(payload);
        event.markInitialFailure(errorMessage, nextRetryTime());
        kafkaOutboxEventRepository.save(event);
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public List<KafkaOutboxEvent> findRetryableEvents() {
        return kafkaOutboxEventRepository.findByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                List.of(KafkaOutboxStatus.PENDING, KafkaOutboxStatus.RETRYING),
                Instant.now(),
                PageRequest.of(0, batchSize)
        );
    }

    @Transactional
    public void markSent(String eventId) {
        KafkaOutboxEvent event = load(eventId);
        event.markSent();
        kafkaOutboxEventRepository.save(event);
    }

    @Transactional
    public void markRetryFailure(String eventId, String errorMessage) {
        KafkaOutboxEvent event = load(eventId);
        if (event.getAttemptCount() >= maxAttempts) {
            event.markFailed(errorMessage);
        } else {
            event.markRetryFailure(errorMessage, nextRetryTime());
        }
        kafkaOutboxEventRepository.save(event);
    }

    private KafkaOutboxEvent load(String eventId) {
        return kafkaOutboxEventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalStateException("Kafka outbox event not found: " + eventId));
    }

    private Instant nextRetryTime() {
        return Instant.now().plusMillis(retryDelayMs);
    }
}
