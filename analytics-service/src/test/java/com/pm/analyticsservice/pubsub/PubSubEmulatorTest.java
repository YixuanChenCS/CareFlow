package com.pm.analyticsservice.pubsub;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import patient.events.PatientEvent;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfSystemProperty(named = "careflow.pubsub.emulator", matches = ".+")
class PubSubEmulatorTest {
    @Test
    void publishesConsumesAndRejectsMissingTopic() throws Exception {
        String host = System.getProperty("careflow.pubsub.emulator");
        String suffix = "test-" + UUID.randomUUID();
        String base = "http://" + host + "/v1/projects/careflow-local/";
        HttpClient client = HttpClient.newHttpClient();
        for (String resource : new String[]{"topics/" + suffix, "subscriptions/" + suffix}) {
            String body = resource.startsWith("topics") ? "{}" :
                    "{\"topic\":\"projects/careflow-local/topics/" + suffix + "\",\"ackDeadlineSeconds\":30}";
            assertEquals(200, client.send(HttpRequest.newBuilder(URI.create(base + resource))
                    .header("Content-Type", "application/json").PUT(HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode());
        }
        try {
            PubSubBridge bridge = new PubSubBridge(new ObjectMapper(), "careflow-local", suffix, suffix, host);
            byte[] event = PatientEvent.newBuilder().setPatientId(suffix).setEventType("PATIENT_CREATED").build().toByteArray();
            bridge.publish(event, "test:0:1");
            assertEquals(1, bridge.processBatch());
            PubSubBridge missing = new PubSubBridge(new ObjectMapper(), "careflow-local", "missing-" + suffix, suffix, host);
            assertThrows(IllegalStateException.class, () -> missing.publish(event, "test:0:2"));
        } finally {
            for (String resource : new String[]{"subscriptions/" + suffix, "topics/" + suffix}) {
                client.send(HttpRequest.newBuilder(URI.create(base + resource)).DELETE().build(), HttpResponse.BodyHandlers.discarding());
            }
        }
    }
}
