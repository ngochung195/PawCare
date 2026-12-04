package com.pawcare.shift.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public class ShiftAssignmentForm {

    @NotNull(message = "Vui lòng chọn mẫu ca làm việc.")
    private Long shiftId;

    @NotNull(message = "Vui lòng chọn nhân viên.")
    private Long employeeId;

    @NotNull(message = "Vui lòng chọn ngày làm việc.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate workDate;

    @Size(max = 500, message = "Ghi chú tối đa 500 ký tự.")
    private String notes;

    public Long getShiftId() {
        return shiftId;
    }

    public void setShiftId(Long shiftId) {
        this.shiftId = shiftId;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public LocalDate getWorkDate() {
        return workDate;
    }

    public void setWorkDate(LocalDate workDate) {
        this.workDate = workDate;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
