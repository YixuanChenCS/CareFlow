package com.pm.patientservice.repository;

import com.pm.patientservice.model.Patient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
class PatientRepositoryTest {

    @Autowired
    private PatientRepository patientRepository;

    @Test
    void allowsReusingEmailAfterSoftDelete() {
        String email = "reuse-" + UUID.randomUUID() + "@example.com";
        String deletedName = "reuse-deleted-" + UUID.randomUUID();
        String activeName = "reuse-active-" + UUID.randomUUID();

        Patient deletedPatient = buildPatient(deletedName, email);
        deletedPatient.setDeleted(true);
        deletedPatient.setDeletedAt(java.time.LocalDateTime.now());
        deletedPatient.setActiveEmail(null);
        patientRepository.saveAndFlush(deletedPatient);

        Patient activePatient = buildPatient(activeName, email);
        patientRepository.saveAndFlush(activePatient);

        assertTrue(patientRepository.existsByActiveEmail(email));
        assertEquals(
                1,
                patientRepository.findByNameContainingIgnoreCaseAndDeletedFalse("reuse-active-", PageRequest.of(0, 10))
                        .getTotalElements()
        );
    }

    private Patient buildPatient(String name, String email) {
        Patient patient = new Patient();
        patient.setName(name);
        patient.setEmail(email);
        patient.setActiveEmail(email);
        patient.setAddress("123 Main St");
        patient.setDateOfBirth(LocalDate.parse("1990-01-01"));
        patient.setRegisteredDate(LocalDate.parse("2024-01-01"));
        return patient;
    }
}
