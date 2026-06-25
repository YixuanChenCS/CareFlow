package com.pm.appointmentservice.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pm.appointmentservice.dto.AppointmentDetailResponseDto;
import com.pm.appointmentservice.dto.CancelAppointmentRequestDto;
import com.pm.appointmentservice.dto.CreateAppointmentRequestDto;
import com.pm.appointmentservice.dto.UpdateAppointmentRequestDto;
import com.pm.appointmentservice.entity.Appointment;
import com.pm.appointmentservice.entity.AppointmentStatus;
import com.pm.appointmentservice.exception.AppointmentConflictException;
import com.pm.appointmentservice.exception.AppointmentNotFoundException;
import com.pm.appointmentservice.exception.InvalidAppointmentStateException;
import com.pm.appointmentservice.repository.AppointmentRepository;
import com.pm.appointmentservice.repository.CachedPatientRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AppointmentServiceTest {

    @Test
    void createAppointmentSucceeds() {
        AppointmentRepository appointmentRepository = org.mockito.Mockito.mock(AppointmentRepository.class);
        CachedPatientRepository cachedPatientRepository = org.mockito.Mockito.mock(CachedPatientRepository.class);
        AppointmentService appointmentService = new AppointmentService(
                appointmentRepository, cachedPatientRepository);

        CreateAppointmentRequestDto request = createRequest();
        when(appointmentRepository.existsByPatientIdAndStartTimeLessThanAndEndTimeGreaterThan(
                request.getPatientId(), request.getEndTime(), request.getStartTime())).thenReturn(false);
        when(appointmentRepository.saveAndFlush(any(Appointment.class))).thenAnswer(invocation -> {
            Appointment appointment = invocation.getArgument(0);
            appointment.setId(UUID.randomUUID());
            appointment.setCreatedAt(Instant.now());
            appointment.setUpdatedAt(Instant.now());
            appointment.setVersion(0L);
            return appointment;
        });

        AppointmentDetailResponseDto response = appointmentService.createAppointment(request);

        assertNotNull(response.getId());
        assertEquals(AppointmentStatus.SCHEDULED, response.getStatus());
        assertEquals(request.getReason(), response.getReason());
        assertEquals(request.getNotes(), response.getNotes());
    }

    @Test
    void createAppointmentFailsWhenOverlapExists() {
        AppointmentRepository appointmentRepository = org.mockito.Mockito.mock(AppointmentRepository.class);
        CachedPatientRepository cachedPatientRepository = org.mockito.Mockito.mock(CachedPatientRepository.class);
        AppointmentService appointmentService = new AppointmentService(
                appointmentRepository, cachedPatientRepository);

        CreateAppointmentRequestDto request = createRequest();
        when(appointmentRepository.existsByPatientIdAndStartTimeLessThanAndEndTimeGreaterThan(
                request.getPatientId(), request.getEndTime(), request.getStartTime())).thenReturn(true);

        assertThrows(AppointmentConflictException.class,
                () -> appointmentService.createAppointment(request));

        verify(appointmentRepository, never()).saveAndFlush(any(Appointment.class));
    }

    @Test
    void getAppointmentByIdThrowsWhenMissing() {
        AppointmentRepository appointmentRepository = org.mockito.Mockito.mock(AppointmentRepository.class);
        CachedPatientRepository cachedPatientRepository = org.mockito.Mockito.mock(CachedPatientRepository.class);
        AppointmentService appointmentService = new AppointmentService(
                appointmentRepository, cachedPatientRepository);
        UUID appointmentId = UUID.randomUUID();

        when(appointmentRepository.findById(appointmentId)).thenReturn(Optional.empty());

        assertThrows(AppointmentNotFoundException.class,
                () -> appointmentService.getAppointmentById(appointmentId));
    }

    @Test
    void updateAppointmentSucceedsAndVersionIncrements() {
        AppointmentRepository appointmentRepository = org.mockito.Mockito.mock(AppointmentRepository.class);
        CachedPatientRepository cachedPatientRepository = org.mockito.Mockito.mock(CachedPatientRepository.class);
        AppointmentService appointmentService = new AppointmentService(
                appointmentRepository, cachedPatientRepository);

        Appointment appointment = buildAppointment(AppointmentStatus.SCHEDULED, 0L);
        UpdateAppointmentRequestDto request = updateRequest(appointment, 0L);

        when(appointmentRepository.findById(appointment.getId())).thenReturn(Optional.of(appointment));
        when(appointmentRepository.existsByPatientIdAndStartTimeLessThanAndEndTimeGreaterThanAndIdNot(
                request.getPatientId(), request.getEndTime(), request.getStartTime(), appointment.getId()))
                .thenReturn(false);
        when(appointmentRepository.saveAndFlush(any(Appointment.class))).thenAnswer(invocation -> {
            Appointment saved = invocation.getArgument(0);
            saved.setVersion(saved.getVersion() + 1);
            saved.setUpdatedAt(Instant.now());
            return saved;
        });

        AppointmentDetailResponseDto response = appointmentService.updateAppointment(appointment.getId(), request);

        assertEquals(1L, response.getVersion());
        assertEquals(request.getReason(), response.getReason());
        assertEquals(request.getNotes(), response.getNotes());
        assertEquals(request.getStartTime(), response.getStartTime());
    }

    @Test
    void updateAppointmentThrowsConflictForStaleVersion() {
        AppointmentRepository appointmentRepository = org.mockito.Mockito.mock(AppointmentRepository.class);
        CachedPatientRepository cachedPatientRepository = org.mockito.Mockito.mock(CachedPatientRepository.class);
        AppointmentService appointmentService = new AppointmentService(
                appointmentRepository, cachedPatientRepository);

        Appointment appointment = buildAppointment(AppointmentStatus.SCHEDULED, 2L);
        UpdateAppointmentRequestDto request = updateRequest(appointment, 1L);

        when(appointmentRepository.findById(appointment.getId())).thenReturn(Optional.of(appointment));

        assertThrows(AppointmentConflictException.class,
                () -> appointmentService.updateAppointment(appointment.getId(), request));

        verify(appointmentRepository, never()).saveAndFlush(any(Appointment.class));
    }

    @Test
    void cancelAppointmentSucceedsAndSetsCancelledAt() {
        AppointmentRepository appointmentRepository = org.mockito.Mockito.mock(AppointmentRepository.class);
        CachedPatientRepository cachedPatientRepository = org.mockito.Mockito.mock(CachedPatientRepository.class);
        AppointmentService appointmentService = new AppointmentService(
                appointmentRepository, cachedPatientRepository);

        Appointment appointment = buildAppointment(AppointmentStatus.SCHEDULED, 0L);
        CancelAppointmentRequestDto request = new CancelAppointmentRequestDto();
        request.setVersion(0L);
        request.setNotes("Patient cancelled");

        when(appointmentRepository.findById(appointment.getId())).thenReturn(Optional.of(appointment));
        when(appointmentRepository.saveAndFlush(any(Appointment.class))).thenAnswer(invocation -> {
            Appointment saved = invocation.getArgument(0);
            saved.setVersion(saved.getVersion() + 1);
            saved.setUpdatedAt(Instant.now());
            return saved;
        });

        AppointmentDetailResponseDto response = appointmentService.cancelAppointment(appointment.getId(), request);

        assertEquals(AppointmentStatus.CANCELLED, response.getStatus());
        assertNotNull(response.getCancelledAt());
        assertEquals("Patient cancelled", response.getNotes());
        assertEquals(1L, response.getVersion());
    }

    @Test
    void cancelledAppointmentCannotBeUpdated() {
        AppointmentRepository appointmentRepository = org.mockito.Mockito.mock(AppointmentRepository.class);
        CachedPatientRepository cachedPatientRepository = org.mockito.Mockito.mock(CachedPatientRepository.class);
        AppointmentService appointmentService = new AppointmentService(
                appointmentRepository, cachedPatientRepository);

        Appointment appointment = buildAppointment(AppointmentStatus.CANCELLED, 0L);
        appointment.setCancelledAt(Instant.now());
        UpdateAppointmentRequestDto request = updateRequest(appointment, 0L);

        when(appointmentRepository.findById(appointment.getId())).thenReturn(Optional.of(appointment));

        assertThrows(InvalidAppointmentStateException.class,
                () -> appointmentService.updateAppointment(appointment.getId(), request));

        verify(appointmentRepository, never()).saveAndFlush(any(Appointment.class));
    }

    private CreateAppointmentRequestDto createRequest() {
        CreateAppointmentRequestDto request = new CreateAppointmentRequestDto();
        request.setPatientId(UUID.randomUUID());
        request.setStartTime(LocalDateTime.now().plusDays(1).withMinute(0).withSecond(0).withNano(0));
        request.setEndTime(request.getStartTime().plusMinutes(30));
        request.setReason("Initial consultation");
        request.setNotes("Bring reports");
        request.setVersion(0L);
        return request;
    }

    private UpdateAppointmentRequestDto updateRequest(Appointment appointment, long version) {
        UpdateAppointmentRequestDto request = new UpdateAppointmentRequestDto();
        request.setPatientId(appointment.getPatientId());
        request.setStartTime(appointment.getStartTime().plusDays(1));
        request.setEndTime(appointment.getEndTime().plusDays(1));
        request.setReason("Updated consultation");
        request.setNotes("Updated notes");
        request.setVersion(version);
        return request;
    }

    private Appointment buildAppointment(AppointmentStatus status, long version) {
        Appointment appointment = new Appointment();
        appointment.setId(UUID.randomUUID());
        appointment.setPatientId(UUID.randomUUID());
        appointment.setStartTime(LocalDateTime.now().plusDays(2).withSecond(0).withNano(0));
        appointment.setEndTime(appointment.getStartTime().plusMinutes(30));
        appointment.setReason("Consultation");
        appointment.setNotes("Original notes");
        appointment.setStatus(status);
        appointment.setCreatedAt(Instant.now());
        appointment.setUpdatedAt(Instant.now());
        appointment.setVersion(version);
        return appointment;
    }
}
