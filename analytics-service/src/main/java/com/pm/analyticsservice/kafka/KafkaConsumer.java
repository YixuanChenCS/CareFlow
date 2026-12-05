package com.pm.analyticsservice.kafka;

import com.pm.analyticsservice.pubsub.PubSubBridge;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.ObjectProvider;
import com.google.protobuf.InvalidProtocolBufferException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import patient.events.PatientEvent;

@Service
public class KafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumer.class);

    private final ObjectProvider<PubSubBridge> bridge;

    public KafkaConsumer(ObjectProvider<PubSubBridge> bridge) { this.bridge = bridge; }

    @KafkaListener(topics = {"patient.created", "patient.updated"}, groupId = "analytics-service")
    public void consumeEvent(ConsumerRecord<String, byte[]> record) throws Exception {
        byte[] event = record.value();
        try {
            PatientEvent patientEvent = PatientEvent.parseFrom(event);

            PubSubBridge publisher = bridge.getIfAvailable();
            if (publisher != null) publisher.publish(event, record.topic() + ":" + record.partition() + ":" + record.offset());
            log.info("Received Patient Event: [PatientId = {}, PatientName={}, PatientEmail={}]",patientEvent.getPatientId(), patientEvent.getName(), patientEvent.getEmail());
        } catch (InvalidProtocolBufferException e) {
            log.error("Error deserializing event {}", e.getMessage());
        }
    }
}
