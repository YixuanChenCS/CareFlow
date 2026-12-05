package com.pm.analyticsservice.pubsub;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "careflow.pubsub.enabled", havingValue = "true")
public class PubSubConfiguration {
    @Bean
    DefaultErrorHandler pubSubDeliveryErrorHandler() {
        // Never commit a failed bridge delivery. Recovery may republish a duplicate.
        return new DefaultErrorHandler(new FixedBackOff(1000L, FixedBackOff.UNLIMITED_ATTEMPTS));
    }
}
