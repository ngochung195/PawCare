package com.pawcare.notification.dto;

import com.pawcare.notification.entity.Notification;
import com.pawcare.notification.entity.NotificationStatus;
import com.pawcare.notification.entity.ReminderSourceType;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record NotificationDto(
        Long id,
        Long userId,
        Long householdId,
        String householdName,
        ReminderSourceType type,
        String title,
        String message,
        String targetUrl,
        NotificationStatus status,
        Instant createdAt,
        Instant readAt
) {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static NotificationDto from(Notification n) {
        return new NotificationDto(
                n.getId(),
                n.getUser().getId(),
                n.getHousehold().getId(),
                n.getHousehold().getName(),
                n.getType(),
                n.getTitle(),
                n.getMessage(),
                n.getTargetUrl(),
                n.getStatus(),
                n.getCreatedAt(),
                n.getReadAt()
        );
    }

    public boolean isUnread() {
        return status == NotificationStatus.UNREAD;
    }

    public String createdAtFormatted() {
        return createdAt == null ? "" : DATETIME_FMT.format(createdAt.atZone(VN_ZONE));
    }

    public String readAtFormatted() {
        return readAt == null ? null : DATETIME_FMT.format(readAt.atZone(VN_ZONE));
    }
}
