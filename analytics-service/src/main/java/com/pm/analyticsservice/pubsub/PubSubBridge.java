package com.pm.analyticsservice.pubsub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.GoogleCredentials;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import patient.events.PatientEvent;

/** At-least-once Kafka -> Pub/Sub bridge and logging subscriber. */
@Component
@ConditionalOnProperty(name = "careflow.pubsub.enabled", havingValue = "true")
public class PubSubBridge {
    private static final Logger log = LoggerFactory.getLogger(PubSubBridge.class);
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json;
    private final String endpoint, topic, subscription;
    private final GoogleCredentials credentials;

    public PubSubBridge(ObjectMapper json,
            @Value("${careflow.pubsub.project}") String project,
            @Value("${careflow.pubsub.topic:patient-events}") String topic,
            @Value("${careflow.pubsub.subscription:analytics-events}") String subscription,
            @Value("${PUBSUB_EMULATOR_HOST:}") String emulator) throws Exception {
        this.json = json;
        this.topic = "projects/" + project + "/topics/" + topic;
        this.subscription = "projects/" + project + "/subscriptions/" + subscription;
        endpoint = emulator.isBlank() ? "https://pubsub.googleapis.com" : "http://" + emulator;
        credentials = emulator.isBlank() ? GoogleCredentials.getApplicationDefault()
                .createScoped("https://www.googleapis.com/auth/pubsub") : null;
    }

    public void publish(byte[] payload, String eventId) throws Exception {
        call(topic + ":publish", Map.of("messages", List.of(Map.of(
                "data", Base64.getEncoder().encodeToString(payload),
                "attributes", Map.of("eventId", eventId)))));
    }

    @Scheduled(fixedDelayString = "${careflow.pubsub.poll-delay-ms:1000}")
    public int processBatch() throws Exception {
        JsonNode response = call(subscription + ":pull", Map.of("maxMessages", 10));
        int processed = 0;
        for (JsonNode item : response.path("receivedMessages")) {
            PatientEvent event = PatientEvent.parseFrom(Base64.getDecoder().decode(item.path("message").path("data").asText()));
            // The sink is logging only; duplicates are possible and carry a stable eventId.
            log.info("PubSub processed eventId={} type={}",
                    item.path("message").path("attributes").path("eventId").asText(), event.getEventType());
            call(subscription + ":acknowledge", Map.of("ackIds", List.of(item.path("ackId").asText())));
            processed++;
        }
        return processed;
    }

    private JsonNode call(String resource, Object body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(endpoint + "/v1/" + resource))
                .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (credentials != null) {
            credentials.refreshIfExpired();
            request.header("Authorization", "Bearer " + credentials.getAccessToken().getTokenValue());
        }
        HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("Pub/Sub " + resource + " failed with HTTP " + response.statusCode());
        }
        return json.readTree(response.body());
    }
}
