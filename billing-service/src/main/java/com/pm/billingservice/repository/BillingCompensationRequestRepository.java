package com.pm.billingservice.repository;

import com.pm.billingservice.entity.BillingCompensationRequest;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BillingCompensationRequestRepository extends JpaRepository<BillingCompensationRequest, String> {

    Optional<BillingCompensationRequest> findByPatientId(String patientId);
}
