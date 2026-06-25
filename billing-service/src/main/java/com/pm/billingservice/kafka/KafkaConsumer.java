package com.pm.billingservice.kafka;

import billing.events.BillingAccountEvent;
import com.pm.billingservice.entity.BillingAccount;
import com.pm.billingservice.entity.BillingCreationSource;
import com.pm.billingservice.service.BillingAccountService;
import com.pm.billingservice.service.BillingCompensationService;
import com.google.protobuf.InvalidProtocolBufferException;
import org.springframework.kafka.annotation.DltHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.retrytopic.DltStrategy;
import org.springframework.retry.annotation.Backoff;
import org.springframework.stereotype.Service;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;

@Service
public class KafkaConsumer {

    private static final Logger log = LoggerFactory.getLogger(KafkaConsumer.class);
    private final BillingAccountService billingAccountService;
    private final BillingCompensationService billingCompensationService;

    public KafkaConsumer(
            BillingAccountService billingAccountService,
            BillingCompensationService billingCompensationService
    ) {
        this.billingAccountService = billingAccountService;
        this.billingCompensationService = billingCompensationService;
    }

    @RetryableTopic(
            attempts = "${billing.kafka.retry.attempts}",
            backoff = @Backoff(
                    delayExpression = "${billing.kafka.retry.delay-ms}",
                    multiplierExpression = "${billing.kafka.retry.multiplier}"
            ),
            autoCreateTopics = "${billing.kafka.retry.auto-create-topics:true}",
            dltStrategy = DltStrategy.ALWAYS_RETRY_ON_ERROR,
            retryTopicSuffix = "-retry",
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(
            topics = "${billing.kafka.topics.account-compensation:billing-account}",
            groupId = "${spring.kafka.consumer.group-id:billing-service}"
    )
    public void consumeEvent(byte[] event) {
        BillingAccountEvent billingAccountEvent = parseEvent(event);

        log.info("Received billing account compensation event: [PatientId = {}, PatientName={}, PatientEmail = {}]",
                billingAccountEvent.getPatientId(),
                billingAccountEvent.getName(),
                billingAccountEvent.getEmail());

        billingCompensationService.recordAttempt(
                billingAccountEvent.getPatientId(),
                billingAccountEvent.getName(),
                billingAccountEvent.getEmail(),
                billingAccountEvent.getEventType()
        );

        try {
            BillingAccount account = billingAccountService.createOrGetAccount(
                    billingAccountEvent.getPatientId(),
                    billingAccountEvent.getName(),
                    billingAccountEvent.getEmail(),
                    BillingCreationSource.KAFKA_COMPENSATION
            );

            billingCompensationService.markCompleted(
                    billingAccountEvent.getPatientId(),
                    account.getId()
            );

            log.info("Compensation account created/resolved for patientId={}, accountId={}",
                    billingAccountEvent.getPatientId(),
                    account.getId());
        } catch (RuntimeException ex) {
            billingCompensationService.markRetryFailure(
                    billingAccountEvent.getPatientId(),
                    ex.getMessage()
            );
            throw ex;
        }
    }

    @DltHandler
    public void handleDlt(
            byte[] event,
            @Header(KafkaHeaders.DLT_EXCEPTION_MESSAGE) String errorMessage,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic
    ) {
        BillingAccountEvent billingAccountEvent = parseEvent(event);
        billingCompensationService.markFailed(
                billingAccountEvent.getPatientId(),
                billingAccountEvent.getName(),
                billingAccountEvent.getEmail(),
                billingAccountEvent.getEventType(),
                errorMessage
        );

        log.error("Billing compensation moved to DLT from topic {} for patientId={}: {}",
                topic,
                billingAccountEvent.getPatientId(),
                errorMessage);
    }

    private BillingAccountEvent parseEvent(byte[] event) {
        try {
            return BillingAccountEvent.parseFrom(event);
        } catch (InvalidProtocolBufferException e) {
            throw new IllegalArgumentException("Error parsing BillingAccountEvent", e);
        }
    }
}
