package com.pm.patientservice.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handlePatientNotFoundExceptionReturns404() {
        ResponseEntity<Map<String, String>> response = handler.handlePatientNotFoundException(
                new PatientNotFoundException("Patient not found with ID: 123")
        );

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals("Patient not found", response.getBody().get("message"));
    }
}
