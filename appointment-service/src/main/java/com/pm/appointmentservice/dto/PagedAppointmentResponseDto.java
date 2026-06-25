package com.pm.appointmentservice.dto;

import java.util.List;

public class PagedAppointmentResponseDto {

    private List<AppointmentResponseDto> appointments;
    private int page;
    private int size;
    private int totalPages;
    private long totalElements;

    public PagedAppointmentResponseDto() {
    }

    public PagedAppointmentResponseDto(List<AppointmentResponseDto> appointments, int page, int size,
            int totalPages, long totalElements) {
        this.appointments = appointments;
        this.page = page;
        this.size = size;
        this.totalPages = totalPages;
        this.totalElements = totalElements;
    }

    public List<AppointmentResponseDto> getAppointments() {
        return appointments;
    }

    public void setAppointments(List<AppointmentResponseDto> appointments) {
        this.appointments = appointments;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public void setTotalPages(int totalPages) {
        this.totalPages = totalPages;
    }

    public long getTotalElements() {
        return totalElements;
    }

    public void setTotalElements(long totalElements) {
        this.totalElements = totalElements;
    }
}
