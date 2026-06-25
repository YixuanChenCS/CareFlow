package com.pm.appointmentservice.service;

import com.pm.appointmentservice.dto.AppointmentDetailResponseDto;
import com.pm.appointmentservice.dto.AppointmentResponseDto;
import com.pm.appointmentservice.dto.CancelAppointmentRequestDto;
import com.pm.appointmentservice.dto.CreateAppointmentRequestDto;
import com.pm.appointmentservice.dto.PagedAppointmentResponseDto;
import com.pm.appointmentservice.dto.UpdateAppointmentRequestDto;
import com.pm.appointmentservice.entity.Appointment;
import com.pm.appointmentservice.entity.AppointmentStatus;
import com.pm.appointmentservice.entity.CachedPatient;
import com.pm.appointmentservice.exception.AppointmentConflictException;
import com.pm.appointmentservice.exception.AppointmentNotFoundException;
import com.pm.appointmentservice.exception.InvalidAppointmentStateException;
import com.pm.appointmentservice.repository.AppointmentSpecifications;
import com.pm.appointmentservice.repository.AppointmentRepository;
import com.pm.appointmentservice.repository.CachedPatientRepository;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

@Service
@Transactional
public class AppointmentService {

  private static final Set<String> ALLOWED_SORT_FIELDS = new HashSet<>(Arrays.asList(
      "startTime", "endTime", "createdAt", "updatedAt", "status"
  ));

  private final AppointmentRepository appointmentRepository;
  private final CachedPatientRepository cachedPatientRepository;

  public AppointmentService(AppointmentRepository appointmentRepository,
      CachedPatientRepository cachedPatientRepository) {
    this.appointmentRepository = appointmentRepository;
    this.cachedPatientRepository = cachedPatientRepository;
  }

  @Transactional(Transactional.TxType.SUPPORTS)
  public PagedAppointmentResponseDto listAppointments(
      UUID patientId,
      AppointmentStatus status,
      LocalDateTime from,
      LocalDateTime to,
      int page,
      int size,
      String sort
  ) {
    validateFilterRange(from, to);
    Pageable pageable = PageRequest.of(page - 1, size, buildSort(sort));

    Specification<Appointment> specification = Specification.where(null);

    if (patientId != null) {
      specification = specification.and(AppointmentSpecifications.hasPatientId(patientId));
    }
    if (status != null) {
      specification = specification.and(AppointmentSpecifications.hasStatus(status));
    }
    if (from != null) {
      specification = specification.and(AppointmentSpecifications.startsAtOrAfter(from));
    }
    if (to != null) {
      specification = specification.and(AppointmentSpecifications.startsAtOrBefore(to));
    }

    Page<Appointment> appointmentPage = appointmentRepository.findAll(specification, pageable);

    List<AppointmentResponseDto> appointments = appointmentPage.getContent().stream()
        .map(this::toListResponse)
        .toList();

    return new PagedAppointmentResponseDto(
        appointments,
        appointmentPage.getNumber() + 1,
        appointmentPage.getSize(),
        appointmentPage.getTotalPages(),
        appointmentPage.getTotalElements()
    );
  }

  @Transactional(Transactional.TxType.SUPPORTS)
  public AppointmentDetailResponseDto getAppointmentById(UUID id) {
    return toDetailResponse(findAppointmentById(id));
  }

  public AppointmentDetailResponseDto createAppointment(CreateAppointmentRequestDto request) {
    validateAppointmentWindow(request.getStartTime(), request.getEndTime());
    validateCreateVersion(request.getVersion());

    if (appointmentRepository.existsByPatientIdAndStartTimeLessThanAndEndTimeGreaterThan(
        request.getPatientId(),
        request.getEndTime(),
        request.getStartTime())) {
      throw new AppointmentConflictException(
          "The patient already has an overlapping scheduled appointment.");
    }

    Appointment appointment = new Appointment();
    appointment.setPatientId(request.getPatientId());
    appointment.setStartTime(request.getStartTime());
    appointment.setEndTime(request.getEndTime());
    appointment.setReason(request.getReason());
    appointment.setNotes(request.getNotes());
    appointment.setStatus(AppointmentStatus.SCHEDULED);

    return toDetailResponse(appointmentRepository.saveAndFlush(appointment));
  }

  public AppointmentDetailResponseDto updateAppointment(UUID id, UpdateAppointmentRequestDto request) {
    validateAppointmentWindow(request.getStartTime(), request.getEndTime());

    Appointment appointment = findAppointmentById(id);
    validateVersion(appointment, request.getVersion());
    ensureScheduled(appointment, "Only scheduled appointments can be updated.");

    if (appointmentRepository.existsByPatientIdAndStartTimeLessThanAndEndTimeGreaterThanAndIdNot(
        request.getPatientId(),
        request.getEndTime(),
        request.getStartTime(),
        id)) {
      throw new AppointmentConflictException(
          "The patient already has an overlapping scheduled appointment.");
    }

    appointment.setPatientId(request.getPatientId());
    appointment.setStartTime(request.getStartTime());
    appointment.setEndTime(request.getEndTime());
    appointment.setReason(request.getReason());
    appointment.setNotes(request.getNotes());

    return saveWithOptimisticLockHandling(appointment);
  }

  public AppointmentDetailResponseDto cancelAppointment(UUID id, CancelAppointmentRequestDto request) {
    Appointment appointment = findAppointmentById(id);
    validateVersion(appointment, request.getVersion());
    ensureScheduled(appointment, "Only scheduled appointments can be cancelled.");

    appointment.setStatus(AppointmentStatus.CANCELLED);
    appointment.setCancelledAt(Instant.now());
    if (request.getNotes() != null) {
      appointment.setNotes(request.getNotes());
    }

    return saveWithOptimisticLockHandling(appointment);
  }

  private Appointment findAppointmentById(UUID id) {
    return appointmentRepository.findById(id)
        .orElseThrow(() -> new AppointmentNotFoundException(
            "Appointment not found with ID: " + id));
  }

  private void validateFilterRange(LocalDateTime from, LocalDateTime to) {
    if (from != null && to != null && to.isBefore(from)) {
      throw new IllegalArgumentException(
          "`to` must be greater than or equal to `from`.");
    }
  }

  private void validateAppointmentWindow(LocalDateTime startTime, LocalDateTime endTime) {
    if (!endTime.isAfter(startTime)) {
      throw new IllegalArgumentException(
          "endTime must be after startTime.");
    }
  }

  private void validateCreateVersion(Long requestedVersion) {
    if (requestedVersion != null && requestedVersion != 0L) {
      throw new IllegalArgumentException(
          "New appointments must use version 0.");
    }
  }

  private void validateVersion(Appointment appointment, Long requestedVersion) {
    if (requestedVersion == null || appointment.getVersion() != requestedVersion) {
      throw new AppointmentConflictException(
          "Appointment version mismatch.");
    }
  }

  private void ensureScheduled(Appointment appointment, String message) {
    if (appointment.getStatus() != AppointmentStatus.SCHEDULED) {
      throw new InvalidAppointmentStateException(message);
    }
  }

  private AppointmentDetailResponseDto saveWithOptimisticLockHandling(Appointment appointment) {
    try {
      return toDetailResponse(appointmentRepository.saveAndFlush(appointment));
    } catch (OptimisticLockingFailureException ex) {
      throw new AppointmentConflictException("Appointment version mismatch.");
    }
  }

  private Sort buildSort(String sort) {
    String sortValue = (sort == null || sort.isBlank()) ? "startTime,asc" : sort;
    String[] sortParts = sortValue.split(",", 2);
    String property = sortParts[0].trim();

    if (!ALLOWED_SORT_FIELDS.contains(property)) {
      throw new IllegalArgumentException("Unsupported sort field: " + property);
    }

    Sort.Direction direction = Sort.Direction.ASC;
    if (sortParts.length == 2 && !sortParts[1].isBlank()) {
      direction = Sort.Direction.fromString(sortParts[1].trim().toUpperCase(Locale.ROOT));
    }

    return Sort.by(direction, property);
  }

  private AppointmentResponseDto toListResponse(Appointment appointment) {
    AppointmentResponseDto response = new AppointmentResponseDto();
    response.setId(appointment.getId());
    response.setPatientId(appointment.getPatientId());
    response.setPatientName(resolvePatientName(appointment.getPatientId()));
    response.setStartTime(appointment.getStartTime());
    response.setEndTime(appointment.getEndTime());
    response.setReason(appointment.getReason());
    response.setStatus(appointment.getStatus());
    response.setVersion(appointment.getVersion());
    return response;
  }

  private AppointmentDetailResponseDto toDetailResponse(Appointment appointment) {
    AppointmentDetailResponseDto response = new AppointmentDetailResponseDto();
    response.setId(appointment.getId());
    response.setPatientId(appointment.getPatientId());
    response.setPatientName(resolvePatientName(appointment.getPatientId()));
    response.setStartTime(appointment.getStartTime());
    response.setEndTime(appointment.getEndTime());
    response.setReason(appointment.getReason());
    response.setNotes(appointment.getNotes());
    response.setStatus(appointment.getStatus());
    response.setCreatedAt(appointment.getCreatedAt());
    response.setUpdatedAt(appointment.getUpdatedAt());
    response.setCancelledAt(appointment.getCancelledAt());
    response.setVersion(appointment.getVersion());
    return response;
  }

  private String resolvePatientName(UUID patientId) {
    return cachedPatientRepository.findById(patientId)
        .map(CachedPatient::getFullName)
        .orElse("Unknown");
  }
}
