package com.pm.patientservice.kafka;

import com.pm.patientservice.model.KafkaOutboxEvent;
import com.pm.patientservice.service.KafkaOutboxService;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class KafkaOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(KafkaOutboxRelay.class);

    private final KafkaProducer kafkaProducer;
    private final KafkaOutboxService kafkaOutboxService;

    public KafkaOutboxRelay(KafkaProducer kafkaProducer, KafkaOutboxService kafkaOutboxService) {
        this.kafkaProducer = kafkaProducer;
        this.kafkaOutboxService = kafkaOutboxService;
    }

    @Scheduled(fixedDelayString = "${patient.kafka.outbox.fixed-delay-ms:5000}")
    public void replayFailedEvents() {
        List<KafkaOutboxEvent> retryableEvents = kafkaOutboxService.findRetryableEvents();

        for (KafkaOutboxEvent event : retryableEvents) {
            try {
                kafkaProducer.resendOutboxEvent(event);
                kafkaOutboxService.markSent(event.getId());
                log.info("Replayed Kafka outbox event id={} topic={} aggregateId={}",
                        event.getId(),
                        event.getTopic(),
                        event.getAggregateId());
            } catch (RuntimeException ex) {
                kafkaOutboxService.markRetryFailure(event.getId(), ex.getMessage());
                log.warn("Failed to replay Kafka outbox event id={} topic={}: {}",
                        event.getId(),
                        event.getTopic(),
                        ex.getMessage());
            }
        }
    }
}
