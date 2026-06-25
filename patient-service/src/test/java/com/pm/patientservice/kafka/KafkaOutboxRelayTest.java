package com.pm.patientservice.kafka;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pm.patientservice.model.KafkaOutboxEvent;
import com.pm.patientservice.service.KafkaOutboxService;
import java.util.List;
import org.junit.jupiter.api.Test;

class KafkaOutboxRelayTest {

    @Test
    void replayFailedEventsShouldMarkEventSentWhenResendSucceeds() {
        KafkaProducer kafkaProducer = mock(KafkaProducer.class);
        KafkaOutboxService kafkaOutboxService = mock(KafkaOutboxService.class);
        KafkaOutboxRelay relay = new KafkaOutboxRelay(kafkaProducer, kafkaOutboxService);
        KafkaOutboxEvent event = buildEvent("event-1");

        when(kafkaOutboxService.findRetryableEvents()).thenReturn(List.of(event));

        relay.replayFailedEvents();

        verify(kafkaProducer).resendOutboxEvent(event);
        verify(kafkaOutboxService).markSent("event-1");
    }

    @Test
    void replayFailedEventsShouldMarkRetryFailureWhenResendFails() {
        KafkaProducer kafkaProducer = mock(KafkaProducer.class);
        KafkaOutboxService kafkaOutboxService = mock(KafkaOutboxService.class);
        KafkaOutboxRelay relay = new KafkaOutboxRelay(kafkaProducer, kafkaOutboxService);
        KafkaOutboxEvent event = buildEvent("event-2");

        when(kafkaOutboxService.findRetryableEvents()).thenReturn(List.of(event));
        doThrow(new IllegalStateException("still down")).when(kafkaProducer).resendOutboxEvent(event);

        relay.replayFailedEvents();

        verify(kafkaOutboxService).markRetryFailure(eq("event-2"), eq("still down"));
    }

    private KafkaOutboxEvent buildEvent(String id) {
        KafkaOutboxEvent event = new KafkaOutboxEvent();
        event.setId(id);
        event.setTopic("billing-account");
        event.setEventType("BILLING_ACCOUNT_CREATE_REQUESTED");
        event.setAggregateId("patient-1");
        event.setPayload("payload".getBytes());
        return event;
    }
}
