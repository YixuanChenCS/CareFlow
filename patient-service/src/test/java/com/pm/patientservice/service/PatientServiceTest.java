package com.pm.patientservice.service;

import com.pm.patientservice.dto.PatientRequestDTO;
import com.pm.patientservice.exception.PatientNotFoundException;
import com.pm.patientservice.model.Patient;
import com.pm.patientservice.repository.PatientRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PatientServiceTest {

    @Test
    void deletePatientThrowsWhenPatientDoesNotExist() {
        PatientRepository patientRepository = mock(PatientRepository.class);
        PatientService patientService = new PatientService(patientRepository, null, null);
        UUID patientId = UUID.randomUUID();
        when(patientRepository.findByIdAndDeletedFalse(patientId)).thenReturn(Optional.empty());

        assertThrows(PatientNotFoundException.class, () -> patientService.deletePatient(patientId));

        verify(patientRepository, never()).save(any(Patient.class));
    }

    @Test
    void deletePatientMarksPatientAsDeleted() {
        PatientRepository patientRepository = mock(PatientRepository.class);
        PatientService patientService = new PatientService(patientRepository, null, null);
        UUID patientId = UUID.randomUUID();
        Patient patient = buildPatient(patientId);
        when(patientRepository.findByIdAndDeletedFalse(patientId)).thenReturn(Optional.of(patient));

        patientService.deletePatient(patientId);

        assertTrue(patient.isDeleted());
        assertNotNull(patient.getDeletedAt());
        assertNull(patient.getActiveEmail());
        verify(patientRepository).save(patient);
    }

    @Test
    void updatePatientThrowsWhenPatientWasSoftDeleted() {
        PatientRepository patientRepository = mock(PatientRepository.class);
        PatientService patientService = new PatientService(patientRepository, null, null);
        UUID patientId = UUID.randomUUID();
        PatientRequestDTO request = new PatientRequestDTO();
        request.setName("Jane Doe");
        request.setEmail("jane.doe@example.com");
        request.setAddress("123 Main St");
        request.setDateOfBirth("1990-01-01");

        when(patientRepository.findByIdAndDeletedFalse(patientId)).thenReturn(Optional.empty());

        assertThrows(PatientNotFoundException.class, () -> patientService.updatePatient(patientId, request));
    }

    private Patient buildPatient(UUID id) {
        Patient patient = new Patient();
        patient.setId(id);
        patient.setName("John Doe");
        patient.setEmail("john.doe@example.com");
        patient.setActiveEmail("john.doe@example.com");
        patient.setAddress("123 Main St");
        patient.setDateOfBirth(LocalDate.parse("1990-01-01"));
        patient.setRegisteredDate(LocalDate.parse("2024-01-01"));
        return patient;
    }
}
