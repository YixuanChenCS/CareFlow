package com.pm.appointmentservice.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleAppointmentNotFoundExceptionReturns404() {
        ResponseEntity<Map<String, String>> response = handler.handleAppointmentNotFoundException(
                new AppointmentNotFoundException("Appointment not found with ID: 123"));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals("Appointment not found with ID: 123", response.getBody().get("message"));
    }

    @Test
    void handleConflictExceptionReturns409() {
        ResponseEntity<Map<String, String>> response = handler.handleConflictException(
                new AppointmentConflictException("Appointment version mismatch."));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("Appointment version mismatch.", response.getBody().get("message"));
    }
}
