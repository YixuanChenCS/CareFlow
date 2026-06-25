package com.pm.patientservice.kafka;

import billing.events.BillingAccountEvent;
import com.pm.patientservice.model.Patient;
import com.pm.patientservice.model.KafkaOutboxEvent;
import com.pm.patientservice.service.KafkaOutboxService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import patient.events.PatientEvent;

@Component
public class KafkaProducer {

    private static final String PATIENT_CREATED_TOPIC = "patient.created";
    private static final String PATIENT_UPDATED_TOPIC = "patient.updated";
    private static final String BILLING_ACCOUNT_TOPIC = "billing-account";
    private static final Logger log = LoggerFactory.getLogger(KafkaProducer.class);
    private final KafkaTemplate<String, byte[]> kafkaTemplate;
    private final KafkaOutboxService kafkaOutboxService;
    private final long sendTimeoutMs;

    public KafkaProducer(
            KafkaTemplate<String, byte[]> kafkaTemplate,
            KafkaOutboxService kafkaOutboxService,
            @Value("${patient.kafka.send-timeout-ms:2000}") long sendTimeoutMs
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.kafkaOutboxService = kafkaOutboxService;
        this.sendTimeoutMs = sendTimeoutMs;
    }

    public void sendPatientCreatedEvent(Patient patient) {
        PatientEvent event = PatientEvent.newBuilder().setPatientId(patient.getId().toString())
                .setName(patient.getName())
                .setEmail(patient.getEmail())
                .setEventType("PATIENT_CREATED")
                .build();

        sendEvent(
                PATIENT_CREATED_TOPIC,
                event.getEventType(),
                patient.getId().toString(),
                event.toByteArray(),
                true
        );
    }

    public void sendPatientUpdatedEvent(Patient patient) {
        PatientEvent event = PatientEvent.newBuilder().setPatientId(patient.getId().toString())
                .setName(patient.getName())
                .setEmail(patient.getEmail())
                .setEventType("PATIENT_UPDATED")
                .build();

        sendEvent(
                PATIENT_UPDATED_TOPIC,
                event.getEventType(),
                patient.getId().toString(),
                event.toByteArray(),
                true
        );
    }

    public void sendBillingAccountEvent(String patientId, String name, String email) {
        BillingAccountEvent event = BillingAccountEvent.newBuilder()
                .setPatientId(patientId)
                .setName(name)
                .setEmail(email)
                .setEventType("BILLING_ACCOUNT_CREATE_REQUESTED")
                .build();

        sendEvent(
                BILLING_ACCOUNT_TOPIC,
                event.getEventType(),
                patientId,
                event.toByteArray(),
                true
        );
    }

    public void resendOutboxEvent(KafkaOutboxEvent event) {
        sendEvent(
                event.getTopic(),
                event.getEventType(),
                event.getAggregateId(),
                event.getPayload(),
                false
        );
    }

    private void sendEvent(
            String topic,
            String eventType,
            String aggregateId,
            byte[] payload,
            boolean persistFailure
    ) {
        try {
            kafkaTemplate.send(topic, payload).get(sendTimeoutMs, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            String errorMessage = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            log.error("Error sending Kafka event topic={} eventType={} aggregateId={}: {}",
                    topic,
                    eventType,
                    aggregateId,
                    errorMessage);
            if (persistFailure) {
                kafkaOutboxService.saveFailedEvent(topic, eventType, aggregateId, payload, errorMessage);
                return;
            }
            throw new IllegalStateException("Failed to resend Kafka outbox event", e);
        }
    }
}
