package com.pm.billingservice.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pm.billingservice.entity.BillingAccount;
import com.pm.billingservice.entity.BillingCreationSource;
import com.pm.billingservice.repository.BillingAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import(BillingAccountService.class)
class BillingAccountServiceTest {

    @Autowired
    private BillingAccountService billingAccountService;

    @Autowired
    private BillingAccountRepository billingAccountRepository;

    @Test
    void createOrGetAccountShouldPersistNewAccount() {
        BillingAccount account = billingAccountService.createOrGetAccount(
                "patient-1",
                "Alice",
                "alice@test.com",
                BillingCreationSource.GRPC
        );

        assertThat(account.getId()).isNotBlank();
        assertThat(account.getStatus().name()).isEqualTo("ACTIVE");
        assertThat(account.getCreatedBy()).isEqualTo(BillingCreationSource.GRPC);
        assertThat(billingAccountRepository.findByPatientId("patient-1")).isPresent();
    }

    @Test
    void createOrGetAccountShouldBeIdempotentForSamePatient() {
        BillingAccount first = billingAccountService.createOrGetAccount(
                "patient-1",
                "Alice",
                "alice@test.com",
                BillingCreationSource.GRPC
        );

        BillingAccount second = billingAccountService.createOrGetAccount(
                "patient-1",
                "Alice Updated",
                "alice+new@test.com",
                BillingCreationSource.KAFKA_COMPENSATION
        );

        assertThat(second.getId()).isEqualTo(first.getId());
        assertThat(second.getName()).isEqualTo("Alice Updated");
        assertThat(second.getEmail()).isEqualTo("alice+new@test.com");
        assertThat(billingAccountRepository.count()).isEqualTo(1);
    }
}
