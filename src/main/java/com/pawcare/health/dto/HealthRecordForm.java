package com.pawcare.health.dto;

import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.entity.HealthSourceType;
import com.pawcare.health.validation.ValidDateOrder;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@ValidDateOrder(
        startField = "visitDate",
        endField = "followUpDate",
        message = "Ngày tái khám dự kiến không được trước ngày khám/ghi nhận."
)
public class HealthRecordForm {

    @NotNull(message = "Vui lòng chọn loại hồ sơ sức khỏe.")
    private HealthRecordType recordType = HealthRecordType.VET_VISIT;

    @NotBlank(message = "Tiêu đề không được để trống.")
    @Size(max = 150, message = "Tiêu đề không vượt quá 150 ký tự.")
    private String title;

    @NotBlank(message = "Nội dung chi tiết không được để trống.")
    @Size(max = 3000, message = "Nội dung không vượt quá 3000 ký tự.")
    private String description;

    @NotNull(message = "Vui lòng chọn nguồn thông tin.")
    private HealthSourceType sourceType = HealthSourceType.OWNER;

    @Size(max = 150, message = "Tên phòng khám / bác sĩ không vượt quá 150 ký tự.")
    private String sourceName;

    @NotNull(message = "Vui lòng chọn ngày khám hoặc ngày ghi nhận.")
    @PastOrPresent(message = "Ngày khám / ghi nhận không được ở tương lai.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate visitDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate followUpDate;

    public HealthRecordType getRecordType() {
        return recordType;
    }

    public void setRecordType(HealthRecordType recordType) {
        this.recordType = recordType;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public HealthSourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(HealthSourceType sourceType) {
        this.sourceType = sourceType;
    }

    public String getSourceName() {
        return sourceName;
    }

    public void setSourceName(String sourceName) {
        this.sourceName = sourceName;
    }

    public LocalDate getVisitDate() {
        return visitDate;
    }

    public void setVisitDate(LocalDate visitDate) {
        this.visitDate = visitDate;
    }

    public LocalDate getFollowUpDate() {
        return followUpDate;
    }

    public void setFollowUpDate(LocalDate followUpDate) {
        this.followUpDate = followUpDate;
    }
}
