package com.pawcare.notification.dto;

import com.pawcare.notification.entity.Reminder;
import com.pawcare.notification.entity.ReminderSourceType;
import com.pawcare.notification.entity.ReminderStatus;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

public record ReminderDto(
        Long id,
        Long householdId,
        Long petId,
        String petName,
        Long recipientUserId,
        String recipientName,
        ReminderSourceType sourceType,
        Long sourceId,
        String title,
        String content,
        String targetUrl,
        Instant triggerAt,
        ReminderStatus status,
        Instant sentAt,
        String createdByName,
        boolean canManage
) {
    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static ReminderDto from(Reminder r, boolean canManage) {
        return new ReminderDto(
                r.getId(),
                r.getHousehold().getId(),
                r.getPet() != null ? r.getPet().getId() : null,
                r.getPet() != null ? r.getPet().getName() : null,
                r.getRecipient().getId(),
                r.getRecipient().getFullName(),
                r.getSourceType(),
                r.getSourceId(),
                r.getTitle(),
                r.getContent(),
                r.getTargetUrl(),
                r.getTriggerAt(),
                r.getStatus(),
                r.getSentAt(),
                r.getCreatedBy().getFullName(),
                canManage
        );
    }

    public ReminderForm toForm() {
        ReminderForm form = new ReminderForm();
        form.setSourceType(sourceType);
        form.setPetId(petId);
        form.setRecipientUserId(recipientUserId);
        form.setTitle(title);
        form.setContent(content);
        if (triggerAt != null) {
            ZonedDateTime zdt = triggerAt.atZone(VN_ZONE);
            form.setTriggerDate(zdt.toLocalDate());
            form.setTriggerTime(zdt.toLocalTime().withSecond(0).withNano(0));
        }
        return form;
    }

    public boolean isPending() {
        return status == ReminderStatus.PENDING;
    }

    public String triggerAtFormatted() {
        return triggerAt == null ? "" : DATETIME_FMT.format(triggerAt.atZone(VN_ZONE));
    }

    public String sentAtFormatted() {
        return sentAt == null ? null : DATETIME_FMT.format(sentAt.atZone(VN_ZONE));
    }
}
