package com.pm.appointmentservice.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pm.appointmentservice.dto.AppointmentDetailResponseDto;
import com.pm.appointmentservice.dto.CancelAppointmentRequestDto;
import com.pm.appointmentservice.dto.CreateAppointmentRequestDto;
import com.pm.appointmentservice.dto.UpdateAppointmentRequestDto;
import com.pm.appointmentservice.entity.AppointmentStatus;
import com.pm.appointmentservice.exception.AppointmentConflictException;
import com.pm.appointmentservice.exception.AppointmentNotFoundException;
import com.pm.appointmentservice.exception.GlobalExceptionHandler;
import com.pm.appointmentservice.service.AppointmentService;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AppointmentController.class)
@Import(GlobalExceptionHandler.class)
class AppointmentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private AppointmentService appointmentService;

    @Test
    void createAppointmentReturns400ForInvalidRequest() throws Exception {
        CreateAppointmentRequestDto request = new CreateAppointmentRequestDto();
        request.setPatientId(UUID.randomUUID());
        request.setStartTime(LocalDateTime.now().plusDays(1));
        request.setEndTime(LocalDateTime.now().plusDays(1).minusMinutes(5));
        request.setReason("");
        request.setVersion(0L);

        mockMvc.perform(post("/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getAppointmentReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(appointmentService.getAppointmentById(id))
                .thenThrow(new AppointmentNotFoundException("Appointment not found with ID: " + id));

        mockMvc.perform(get("/appointments/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Appointment not found with ID: " + id));
    }

    @Test
    void updateAppointmentReturns409OnConflict() throws Exception {
        UUID id = UUID.randomUUID();
        UpdateAppointmentRequestDto request = validUpdateRequest();
        when(appointmentService.updateAppointment(eq(id), any(UpdateAppointmentRequestDto.class)))
                .thenThrow(new AppointmentConflictException("Appointment version mismatch."));

        mockMvc.perform(put("/appointments/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Appointment version mismatch."));
    }

    @Test
    void createAppointmentReturns201() throws Exception {
        CreateAppointmentRequestDto request = validCreateRequest();
        AppointmentDetailResponseDto response = detailResponse();
        when(appointmentService.createAppointment(any(CreateAppointmentRequestDto.class))).thenReturn(response);

        mockMvc.perform(post("/appointments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(response.getId().toString()))
                .andExpect(jsonPath("$.status").value("SCHEDULED"));
    }

    @Test
    void updateAppointmentReturns200() throws Exception {
        UUID id = UUID.randomUUID();
        UpdateAppointmentRequestDto request = validUpdateRequest();
        AppointmentDetailResponseDto response = detailResponse();
        response.setVersion(1L);
        when(appointmentService.updateAppointment(eq(id), any(UpdateAppointmentRequestDto.class)))
                .thenReturn(response);

        mockMvc.perform(put("/appointments/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void cancelAppointmentReturns200() throws Exception {
        UUID id = UUID.randomUUID();
        CancelAppointmentRequestDto request = new CancelAppointmentRequestDto();
        request.setVersion(0L);
        request.setNotes("Cancelled");
        AppointmentDetailResponseDto response = detailResponse();
        response.setStatus(AppointmentStatus.CANCELLED);
        response.setCancelledAt(Instant.now());
        when(appointmentService.cancelAppointment(eq(id), any(CancelAppointmentRequestDto.class)))
                .thenReturn(response);

        mockMvc.perform(post("/appointments/{id}/cancel", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    private CreateAppointmentRequestDto validCreateRequest() {
        CreateAppointmentRequestDto request = new CreateAppointmentRequestDto();
        request.setPatientId(UUID.randomUUID());
        request.setStartTime(LocalDateTime.now().plusDays(2).withSecond(0).withNano(0));
        request.setEndTime(request.getStartTime().plusMinutes(30));
        request.setReason("Consultation");
        request.setNotes("Notes");
        request.setVersion(0L);
        return request;
    }

    private UpdateAppointmentRequestDto validUpdateRequest() {
        UpdateAppointmentRequestDto request = new UpdateAppointmentRequestDto();
        request.setPatientId(UUID.randomUUID());
        request.setStartTime(LocalDateTime.now().plusDays(3).withSecond(0).withNano(0));
        request.setEndTime(request.getStartTime().plusMinutes(45));
        request.setReason("Updated consultation");
        request.setNotes("Updated notes");
        request.setVersion(0L);
        return request;
    }

    private AppointmentDetailResponseDto detailResponse() {
        AppointmentDetailResponseDto response = new AppointmentDetailResponseDto();
        response.setId(UUID.randomUUID());
        response.setPatientId(UUID.randomUUID());
        response.setPatientName("John Doe");
        response.setStartTime(LocalDateTime.now().plusDays(2).withSecond(0).withNano(0));
        response.setEndTime(response.getStartTime().plusMinutes(30));
        response.setReason("Consultation");
        response.setNotes("Notes");
        response.setStatus(AppointmentStatus.SCHEDULED);
        response.setCreatedAt(Instant.now());
        response.setUpdatedAt(Instant.now());
        response.setVersion(0L);
        return response;
    }
}
