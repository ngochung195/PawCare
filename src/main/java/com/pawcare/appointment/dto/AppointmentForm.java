package com.pawcare.appointment.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class AppointmentForm {

    @NotNull(message = "Vui lòng chọn khách hàng.")
    private Long customerId;

    @NotNull(message = "Vui lòng chọn thú cưng.")
    private Long petId;

    @NotNull(message = "Vui lòng chọn thời gian bắt đầu.")
    @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm")
    private LocalDateTime startAt;

    @NotEmpty(message = "Vui lòng chọn ít nhất một dịch vụ.")
    private List<Long> catalogIds = new ArrayList<>();

    @Size(max = 1000, message = "Ghi chú tối đa 1.000 ký tự.")
    private String notes;

    private Long primaryEmployeeId;

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public Long getPetId() {
        return petId;
    }

    public void setPetId(Long petId) {
        this.petId = petId;
    }

    public LocalDateTime getStartAt() {
        return startAt;
    }

    public void setStartAt(LocalDateTime startAt) {
        this.startAt = startAt;
    }

    public List<Long> getCatalogIds() {
        return catalogIds;
    }

    public void setCatalogIds(List<Long> catalogIds) {
        this.catalogIds = catalogIds == null ? new ArrayList<>() : new ArrayList<>(catalogIds);
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public Long getPrimaryEmployeeId() {
        return primaryEmployeeId;
    }

    public void setPrimaryEmployeeId(Long primaryEmployeeId) {
        this.primaryEmployeeId = primaryEmployeeId;
    }
}
