package com.pm.billingservice.service;

import com.pm.billingservice.entity.BillingCompensationRequest;
import com.pm.billingservice.repository.BillingCompensationRequestRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

@Service
public class BillingCompensationService {

    private final BillingCompensationRequestRepository billingCompensationRequestRepository;

    public BillingCompensationService(BillingCompensationRequestRepository billingCompensationRequestRepository) {
        this.billingCompensationRequestRepository = billingCompensationRequestRepository;
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public BillingCompensationRequest recordAttempt(
            String patientId,
            String name,
            String email,
            String eventType
    ) {
        BillingCompensationRequest request = billingCompensationRequestRepository.findByPatientId(patientId)
                .orElseGet(BillingCompensationRequest::new);

        request.setPatientId(patientId);
        request.refreshPayload(name, email, eventType);
        request.recordAttempt();
        return billingCompensationRequestRepository.saveAndFlush(request);
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void markCompleted(String patientId, String accountId) {
        BillingCompensationRequest request = loadByPatientId(patientId);
        request.markCompleted(accountId);
        billingCompensationRequestRepository.save(request);
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void markRetryFailure(String patientId, String errorMessage) {
        BillingCompensationRequest request = loadByPatientId(patientId);
        request.markRetryFailure(errorMessage);
        billingCompensationRequestRepository.save(request);
    }

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public void markFailed(
            String patientId,
            String name,
            String email,
            String eventType,
            String errorMessage
    ) {
        BillingCompensationRequest request = billingCompensationRequestRepository.findByPatientId(patientId)
                .orElseGet(BillingCompensationRequest::new);
        request.setPatientId(patientId);
        request.refreshPayload(name, email, eventType);
        request.markFailed(errorMessage);
        billingCompensationRequestRepository.saveAndFlush(request);
    }

    private BillingCompensationRequest loadByPatientId(String patientId) {
        return billingCompensationRequestRepository.findByPatientId(patientId)
                .orElseThrow(() -> new IllegalStateException(
                        "Compensation request not found for patientId=" + patientId));
    }
}
