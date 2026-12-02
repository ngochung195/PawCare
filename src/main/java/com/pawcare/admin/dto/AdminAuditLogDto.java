package com.pawcare.admin.dto;

import com.pawcare.admin.entity.AdminAuditLog;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record AdminAuditLogDto(
        Long id,
        Long actorId,
        String actorName,
        String actorEmail,
        AuditAction action,
        String targetType,
        Long targetId,
        AuditResult result,
        String description,
        Instant createdAt
) {
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.systemDefault());

    public static AdminAuditLogDto from(AdminAuditLog entity) {
        return new AdminAuditLogDto(
                entity.getId(),
                entity.getActorId(),
                entity.getActorName(),
                entity.getActorEmail(),
                entity.getAction(),
                entity.getTargetType(),
                entity.getTargetId(),
                entity.getResult(),
                entity.getDescription(),
                entity.getCreatedAt()
        );
    }

    public String createdAtFormatted() {
        return createdAt == null ? "—" : DATE_TIME_FORMATTER.format(createdAt);
    }

    public String targetLabel() {
        if (targetId == null) {
            return targetType;
        }
        return targetType + " #" + targetId;
    }
}
