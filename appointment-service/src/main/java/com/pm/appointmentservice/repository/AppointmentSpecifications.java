package com.pm.appointmentservice.repository;

import com.pm.appointmentservice.entity.Appointment;
import com.pm.appointmentservice.entity.AppointmentStatus;
import java.time.LocalDateTime;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

public final class AppointmentSpecifications {

    private AppointmentSpecifications() {
    }

    public static Specification<Appointment> hasPatientId(UUID patientId) {
        return (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("patientId"), patientId);
    }

    public static Specification<Appointment> hasStatus(AppointmentStatus status) {
        return (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("status"), status);
    }

    public static Specification<Appointment> startsAtOrAfter(LocalDateTime from) {
        return (root, query, criteriaBuilder) ->
                criteriaBuilder.greaterThanOrEqualTo(root.get("startTime"), from);
    }

    public static Specification<Appointment> startsAtOrBefore(LocalDateTime to) {
        return (root, query, criteriaBuilder) ->
                criteriaBuilder.lessThanOrEqualTo(root.get("startTime"), to);
    }
}
