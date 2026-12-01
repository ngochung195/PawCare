package com.pawcare.health.dto;

import com.pawcare.health.entity.HealthSourceType;
import com.pawcare.health.validation.ValidDateOrder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@ValidDateOrder(
        startField = "vaccinatedDate",
        endField = "nextDueDate",
        message = "Ngày tiêm nhắc lại không được trước ngày đã tiêm."
)
public class VaccinationForm {

    @NotBlank(message = "Tên vắc-xin không được để trống.")
    @Size(max = 150, message = "Tên vắc-xin không vượt quá 150 ký tự.")
    private String vaccineName;

    @NotNull(message = "Vui lòng chọn ngày tiêm.")
    @PastOrPresent(message = "Ngày tiêm không được ở tương lai.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate vaccinatedDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate nextDueDate;

    @Size(max = 150, message = "Tên cơ sở thú y không vượt quá 150 ký tự.")
    private String clinicName;

    @Size(max = 80, message = "Số lô vắc-xin không vượt quá 80 ký tự.")
    private String batchNumber;

    @NotNull(message = "Vui lòng chọn nguồn thông tin.")
    private HealthSourceType sourceType = HealthSourceType.VET_CLINIC;

    @Size(max = 2000, message = "Ghi chú không vượt quá 2000 ký tự.")
    private String notes;

    public String getVaccineName() {
        return vaccineName;
    }

    public void setVaccineName(String vaccineName) {
        this.vaccineName = vaccineName;
    }

    public LocalDate getVaccinatedDate() {
        return vaccinatedDate;
    }

    public void setVaccinatedDate(LocalDate vaccinatedDate) {
        this.vaccinatedDate = vaccinatedDate;
    }

    public LocalDate getNextDueDate() {
        return nextDueDate;
    }

    public void setNextDueDate(LocalDate nextDueDate) {
        this.nextDueDate = nextDueDate;
    }

    public String getClinicName() {
        return clinicName;
    }

    public void setClinicName(String clinicName) {
        this.clinicName = clinicName;
    }

    public String getBatchNumber() {
        return batchNumber;
    }

    public void setBatchNumber(String batchNumber) {
        this.batchNumber = batchNumber;
    }

    public HealthSourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(HealthSourceType sourceType) {
        this.sourceType = sourceType;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
