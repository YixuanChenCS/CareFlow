package com.pm.appointmentservice.repository;

import com.pm.appointmentservice.entity.Appointment;
import com.pm.appointmentservice.entity.AppointmentStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppointmentRepository extends JpaRepository<Appointment, UUID>,
    JpaSpecificationExecutor<Appointment> {

  @Query("""
      select (count(a) > 0) from Appointment a
      where a.patientId = :patientId
        and a.status = com.pm.appointmentservice.entity.AppointmentStatus.SCHEDULED
        and a.startTime < :endTime
        and a.endTime > :startTime
      """)
  boolean existsByPatientIdAndStartTimeLessThanAndEndTimeGreaterThan(
      @Param("patientId") UUID patientId,
      @Param("endTime") LocalDateTime endTime,
      @Param("startTime") LocalDateTime startTime
  );

  @Query("""
      select (count(a) > 0) from Appointment a
      where a.patientId = :patientId
        and a.status = com.pm.appointmentservice.entity.AppointmentStatus.SCHEDULED
        and a.startTime < :endTime
        and a.endTime > :startTime
        and a.id <> :id
      """)
  boolean existsByPatientIdAndStartTimeLessThanAndEndTimeGreaterThanAndIdNot(
      @Param("patientId") UUID patientId,
      @Param("endTime") LocalDateTime endTime,
      @Param("startTime") LocalDateTime startTime,
      @Param("id") UUID id
  );

  List<Appointment> findAllByStatusOrderByStartTimeAsc(AppointmentStatus status);
}
