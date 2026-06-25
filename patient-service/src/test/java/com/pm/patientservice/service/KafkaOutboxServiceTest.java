package com.pm.patientservice.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.pm.patientservice.model.KafkaOutboxEvent;
import com.pm.patientservice.model.KafkaOutboxStatus;
import com.pm.patientservice.repository.KafkaOutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import(KafkaOutboxService.class)
class KafkaOutboxServiceTest {

    @Autowired
    private KafkaOutboxService kafkaOutboxService;

    @Autowired
    private KafkaOutboxEventRepository kafkaOutboxEventRepository;

    @Test
    void saveFailedEventShouldPersistRetryableOutboxRecord() {
        byte[] payload = "payload".getBytes();

        kafkaOutboxService.saveFailedEvent(
                "billing-account",
                "BILLING_ACCOUNT_CREATE_REQUESTED",
                "patient-1",
                payload,
                "broker unavailable"
        );

        KafkaOutboxEvent event = kafkaOutboxEventRepository.findAll().get(0);

        assertEquals(KafkaOutboxStatus.PENDING, event.getStatus());
        assertEquals(1, event.getAttemptCount());
        assertEquals("billing-account", event.getTopic());
        assertEquals("patient-1", event.getAggregateId());
        assertArrayEquals(payload, event.getPayload());
        assertNotNull(event.getNextAttemptAt());
    }

    @Test
    void retryLifecycleShouldMarkEventRetryingThenSent() {
        kafkaOutboxService.saveFailedEvent(
                "billing-account",
                "BILLING_ACCOUNT_CREATE_REQUESTED",
                "patient-2",
                "payload".getBytes(),
                "first failure"
        );

        KafkaOutboxEvent event = kafkaOutboxEventRepository.findAll().get(0);
        kafkaOutboxService.markRetryFailure(event.getId(), "second failure");

        KafkaOutboxEvent retrying = kafkaOutboxEventRepository.findById(event.getId()).orElseThrow();
        assertEquals(KafkaOutboxStatus.RETRYING, retrying.getStatus());
        assertEquals(2, retrying.getAttemptCount());
        assertEquals("second failure", retrying.getLastError());

        kafkaOutboxService.markSent(event.getId());

        KafkaOutboxEvent sent = kafkaOutboxEventRepository.findById(event.getId()).orElseThrow();
        assertEquals(KafkaOutboxStatus.SENT, sent.getStatus());
        assertNotNull(sent.getCompletedAt());
    }
}
