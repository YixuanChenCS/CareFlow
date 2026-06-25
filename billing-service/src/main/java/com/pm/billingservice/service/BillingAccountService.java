package com.pm.billingservice.service;

import com.pm.billingservice.entity.BillingAccount;
import com.pm.billingservice.entity.BillingAccountStatus;
import com.pm.billingservice.entity.BillingCreationSource;
import com.pm.billingservice.repository.BillingAccountRepository;
import jakarta.transaction.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class BillingAccountService {

    private final BillingAccountRepository billingAccountRepository;

    public BillingAccountService(BillingAccountRepository billingAccountRepository) {
        this.billingAccountRepository = billingAccountRepository;
    }

    @Transactional
    public BillingAccount createOrGetAccount(
            String patientId,
            String name,
            String email,
            BillingCreationSource creationSource
    ) {
        return billingAccountRepository.findByPatientId(patientId)
                .map(existing -> refreshExistingAccount(existing, name, email))
                .orElseGet(() -> createNewAccount(patientId, name, email, creationSource));
    }

    private BillingAccount refreshExistingAccount(BillingAccount existing, String name, String email) {
        existing.refreshPatientSnapshot(name, email);
        return billingAccountRepository.save(existing);
    }

    private BillingAccount createNewAccount(
            String patientId,
            String name,
            String email,
            BillingCreationSource creationSource
    ) {
        BillingAccount account = new BillingAccount();
        account.setPatientId(patientId);
        account.setName(name);
        account.setEmail(email);
        account.setStatus(BillingAccountStatus.ACTIVE);
        account.setCreatedBy(creationSource);

        try {
            return billingAccountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException ex) {
            return billingAccountRepository.findByPatientId(patientId)
                    .map(existing -> refreshExistingAccount(existing, name, email))
                    .orElseThrow(() -> ex);
        }
    }
}
