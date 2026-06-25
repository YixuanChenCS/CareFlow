package com.pm.billingservice.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pm.billingservice.entity.BillingCompensationRequest;
import com.pm.billingservice.entity.BillingCompensationStatus;
import com.pm.billingservice.repository.BillingCompensationRequestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import(BillingCompensationService.class)
class BillingCompensationServiceTest {

    @Autowired
    private BillingCompensationService billingCompensationService;

    @Autowired
    private BillingCompensationRequestRepository billingCompensationRequestRepository;

    @Test
    void recordAttemptAndMarkCompletedShouldPersistCompensationLifecycle() {
        billingCompensationService.recordAttempt(
                "patient-1",
                "Alice",
                "alice@test.com",
                "BILLING_ACCOUNT_CREATE_REQUESTED"
        );
        billingCompensationService.markCompleted("patient-1", "account-1");

        BillingCompensationRequest request = billingCompensationRequestRepository.findByPatientId("patient-1")
                .orElseThrow();

        assertThat(request.getAttemptCount()).isEqualTo(1);
        assertThat(request.getStatus()).isEqualTo(BillingCompensationStatus.COMPLETED);
        assertThat(request.getAccountId()).isEqualTo("account-1");
        assertThat(request.getCompletedAt()).isNotNull();
        assertThat(request.getLastError()).isNull();
    }

    @Test
    void retryAndFailureShouldKeepAuditTrail() {
        billingCompensationService.recordAttempt(
                "patient-2",
                "Bob",
                "bob@test.com",
                "BILLING_ACCOUNT_CREATE_REQUESTED"
        );
        billingCompensationService.markRetryFailure("patient-2", "temporary failure");
        billingCompensationService.recordAttempt(
                "patient-2",
                "Bob",
                "bob@test.com",
                "BILLING_ACCOUNT_CREATE_REQUESTED"
        );
        billingCompensationService.markFailed(
                "patient-2",
                "Bob",
                "bob@test.com",
                "BILLING_ACCOUNT_CREATE_REQUESTED",
                "exhausted retries"
        );

        BillingCompensationRequest request = billingCompensationRequestRepository.findByPatientId("patient-2")
                .orElseThrow();

        assertThat(request.getAttemptCount()).isEqualTo(2);
        assertThat(request.getStatus()).isEqualTo(BillingCompensationStatus.FAILED);
        assertThat(request.getLastError()).isEqualTo("exhausted retries");
        assertThat(request.getLastAttemptAt()).isNotNull();
    }
}
