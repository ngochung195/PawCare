package com.pawcare.notification.dto;

import com.pawcare.notification.entity.ReminderSourceType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalTime;

public class ReminderForm {

    @NotNull(message = "Vui lòng chọn loại nhắc nhở.")
    private ReminderSourceType sourceType = ReminderSourceType.CUSTOM;

    private Long petId;

    @NotNull(message = "Vui lòng chọn người nhận nhắc nhở.")
    private Long recipientUserId;

    @NotBlank(message = "Tiêu đề nhắc nhở không được để trống.")
    @Size(max = 150, message = "Tiêu đề không vượt quá 150 ký tự.")
    private String title;

    @NotBlank(message = "Nội dung nhắc nhở không được để trống.")
    @Size(max = 2000, message = "Nội dung không vượt quá 2000 ký tự.")
    private String content;

    @NotNull(message = "Vui lòng chọn ngày nhắc.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate triggerDate;

    @NotNull(message = "Vui lòng chọn giờ nhắc.")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime triggerTime = LocalTime.of(8, 0);

    public ReminderSourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(ReminderSourceType sourceType) {
        this.sourceType = sourceType;
    }

    public Long getPetId() {
        return petId;
    }

    public void setPetId(Long petId) {
        this.petId = petId;
    }

    public Long getRecipientUserId() {
        return recipientUserId;
    }

    public void setRecipientUserId(Long recipientUserId) {
        this.recipientUserId = recipientUserId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public LocalDate getTriggerDate() {
        return triggerDate;
    }

    public void setTriggerDate(LocalDate triggerDate) {
        this.triggerDate = triggerDate;
    }

    public LocalTime getTriggerTime() {
        return triggerTime;
    }

    public void setTriggerTime(LocalTime triggerTime) {
        this.triggerTime = triggerTime;
    }
}
