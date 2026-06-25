package com.pm.appointmentservice.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pm.appointmentservice.entity.Appointment;
import com.pm.appointmentservice.entity.AppointmentStatus;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.TestPropertySource;

@DataJpaTest
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.sql.init.mode=never"
})
class AppointmentRepositoryTest {

    @Autowired
    private AppointmentRepository appointmentRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void overlapQueryReturnsTrueForScheduledOverlap() {
        UUID patientId = UUID.randomUUID();
        LocalDateTime start = LocalDateTime.now().plusDays(1).withSecond(0).withNano(0);
        persistAppointment(patientId, start, start.plusMinutes(30), AppointmentStatus.SCHEDULED);

        boolean exists = appointmentRepository.existsByPatientIdAndStartTimeLessThanAndEndTimeGreaterThan(
                patientId, start.plusMinutes(20), start.plusMinutes(10));

        assertTrue(exists);
    }

    @Test
    void statusFilterReturnsOnlyMatchingAppointments() {
        persistAppointment(UUID.randomUUID(), LocalDateTime.now().plusDays(1), LocalDateTime.now().plusDays(1).plusMinutes(30),
                AppointmentStatus.SCHEDULED);
        persistAppointment(UUID.randomUUID(), LocalDateTime.now().plusDays(2), LocalDateTime.now().plusDays(2).plusMinutes(30),
                AppointmentStatus.CANCELLED);
        persistAppointment(UUID.randomUUID(), LocalDateTime.now().plusDays(3), LocalDateTime.now().plusDays(3).plusMinutes(30),
                AppointmentStatus.CANCELLED);

        List<Appointment> appointments = appointmentRepository.findAllByStatusOrderByStartTimeAsc(
                AppointmentStatus.CANCELLED);

        assertEquals(2, appointments.size());
        assertTrue(appointments.stream().allMatch(a -> a.getStatus() == AppointmentStatus.CANCELLED));
    }

    @Test
    void timeRangeSpecificationReturnsOnlyAppointmentsWithinWindow() {
        UUID patientId = UUID.randomUUID();
        LocalDateTime first = LocalDateTime.of(2030, 1, 1, 9, 0);
        LocalDateTime second = LocalDateTime.of(2030, 1, 2, 9, 0);
        LocalDateTime third = LocalDateTime.of(2030, 1, 3, 9, 0);
        persistAppointment(patientId, first, first.plusMinutes(30), AppointmentStatus.SCHEDULED);
        persistAppointment(patientId, second, second.plusMinutes(30), AppointmentStatus.SCHEDULED);
        persistAppointment(patientId, third, third.plusMinutes(30), AppointmentStatus.SCHEDULED);

        List<Appointment> appointments = appointmentRepository.findAll(
                AppointmentSpecifications.startsAtOrAfter(LocalDateTime.of(2030, 1, 2, 0, 0))
                        .and(AppointmentSpecifications.startsAtOrBefore(LocalDateTime.of(2030, 1, 3, 0, 0))),
                Sort.by("startTime"));

        assertEquals(1, appointments.size());
        assertEquals(second, appointments.getFirst().getStartTime());
    }

    private void persistAppointment(UUID patientId, LocalDateTime startTime, LocalDateTime endTime,
            AppointmentStatus status) {
        Appointment appointment = new Appointment();
        appointment.setPatientId(patientId);
        appointment.setStartTime(startTime);
        appointment.setEndTime(endTime);
        appointment.setReason("Reason " + UUID.randomUUID());
        appointment.setStatus(status);
        appointment.setNotes("Notes");
        appointment.setCreatedAt(Instant.now());
        appointment.setUpdatedAt(Instant.now());
        if (status == AppointmentStatus.CANCELLED) {
            appointment.setCancelledAt(Instant.now());
        }
        entityManager.persistAndFlush(appointment);
    }
}
