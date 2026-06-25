package com.pm.appointmentservice.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public class CancelAppointmentRequestDto {

    private String notes;

    @NotNull(message = "version is required")
    @PositiveOrZero(message = "version must be zero or greater")
    private Long version;

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
