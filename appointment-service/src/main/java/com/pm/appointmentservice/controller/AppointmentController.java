package com.pm.appointmentservice.controller;

import com.pm.appointmentservice.dto.AppointmentDetailResponseDto;
import com.pm.appointmentservice.dto.CancelAppointmentRequestDto;
import com.pm.appointmentservice.dto.CreateAppointmentRequestDto;
import com.pm.appointmentservice.dto.PagedAppointmentResponseDto;
import com.pm.appointmentservice.dto.UpdateAppointmentRequestDto;
import com.pm.appointmentservice.entity.AppointmentStatus;
import com.pm.appointmentservice.service.AppointmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/appointments")
public class AppointmentController {

  private final AppointmentService appointmentService;

  public AppointmentController(AppointmentService appointmentService) {
    this.appointmentService = appointmentService;
  }

  @GetMapping
  public PagedAppointmentResponseDto listAppointments(
      @RequestParam(required = false) UUID patientId,
      @RequestParam(required = false) AppointmentStatus status,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
      LocalDateTime from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
      LocalDateTime to,
      @RequestParam(defaultValue = "1") @Min(value = 1, message = "page must be greater than 0")
      int page,
      @RequestParam(defaultValue = "10") @Min(value = 1, message = "size must be greater than 0")
      int size,
      @RequestParam(defaultValue = "startTime,asc") String sort
  ) {
    return appointmentService.listAppointments(patientId, status, from, to, page, size, sort);
  }

  @GetMapping("/{id}")
  public AppointmentDetailResponseDto getAppointment(@PathVariable UUID id) {
    return appointmentService.getAppointmentById(id);
  }

  @PostMapping
  public ResponseEntity<AppointmentDetailResponseDto> createAppointment(
      @Valid @RequestBody CreateAppointmentRequestDto request
  ) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(appointmentService.createAppointment(request));
  }

  @PutMapping("/{id}")
  public AppointmentDetailResponseDto updateAppointment(
      @PathVariable UUID id,
      @Valid @RequestBody UpdateAppointmentRequestDto request
  ) {
    return appointmentService.updateAppointment(id, request);
  }

  @PostMapping("/{id}/cancel")
  public AppointmentDetailResponseDto cancelAppointment(
      @PathVariable UUID id,
      @Valid @RequestBody CancelAppointmentRequestDto request
  ) {
    return appointmentService.cancelAppointment(id, request);
  }
}
