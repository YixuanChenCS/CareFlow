package com.pm.billingservice.repository;

import com.pm.billingservice.entity.BillingAccount;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillingAccountRepository extends JpaRepository<BillingAccount, String> {

    Optional<BillingAccount> findByPatientId(String patientId);
}
