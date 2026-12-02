package com.pawcare.admin.dto;

import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record AdminUserListItemDto(
        Long id,
        String fullName,
        String email,
        SystemRole role,
        UserStatus status,
        Instant createdAt
) {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static AdminUserListItemDto from(User u) {
        return new AdminUserListItemDto(
                u.getId(),
                u.getFullName(),
                u.getEmail(),
                u.getRole(),
                u.getStatus(),
                u.getCreatedAt()
        );
    }

    public String createdAtFormatted() {
        return createdAt == null ? "—" : DATE_FMT.format(createdAt.atZone(VN_ZONE));
    }
}
