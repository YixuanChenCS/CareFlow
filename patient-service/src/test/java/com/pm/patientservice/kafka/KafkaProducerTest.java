package com.pm.patientservice.kafka;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pm.patientservice.model.Patient;
import com.pm.patientservice.service.KafkaOutboxService;
import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

class KafkaProducerTest {

    @Test
    void sendBillingAccountEventShouldPersistOutboxWhenKafkaSendFails() {
        KafkaTemplate<String, byte[]> kafkaTemplate = mock(KafkaTemplate.class);
        KafkaOutboxService kafkaOutboxService = mock(KafkaOutboxService.class);
        KafkaProducer kafkaProducer = new KafkaProducer(kafkaTemplate, kafkaOutboxService, 100);

        when(kafkaTemplate.send(eq("billing-account"), any(byte[].class)))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("broker down")));

        kafkaProducer.sendBillingAccountEvent("patient-1", "Alice", "alice@test.com");

        verify(kafkaOutboxService).saveFailedEvent(
                eq("billing-account"),
                eq("BILLING_ACCOUNT_CREATE_REQUESTED"),
                eq("patient-1"),
                any(byte[].class),
                eq("java.lang.RuntimeException: broker down")
        );
    }

    @Test
    void sendPatientCreatedEventShouldNotPersistOutboxWhenKafkaSendSucceeds() {
        KafkaTemplate<String, byte[]> kafkaTemplate = mock(KafkaTemplate.class);
        KafkaOutboxService kafkaOutboxService = mock(KafkaOutboxService.class);
        KafkaProducer kafkaProducer = new KafkaProducer(kafkaTemplate, kafkaOutboxService, 100);

        when(kafkaTemplate.send(eq("patient.created"), any(byte[].class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        kafkaProducer.sendPatientCreatedEvent(buildPatient());

        verify(kafkaOutboxService, never()).saveFailedEvent(any(), any(), any(), any(), any());
    }

    private Patient buildPatient() {
        Patient patient = new Patient();
        patient.setId(java.util.UUID.fromString("123e4567-e89b-12d3-a456-426614174999"));
        patient.setName("Alice");
        patient.setEmail("alice@test.com");
        patient.setActiveEmail("alice@test.com");
        patient.setAddress("123 Main St");
        patient.setDateOfBirth(LocalDate.parse("1990-01-01"));
        patient.setRegisteredDate(LocalDate.parse("2024-01-01"));
        return patient;
    }
}
