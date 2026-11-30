package com.pawcare.user.dto;

import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;

import java.time.Instant;

public record UserProfileDto(
        Long id,
        String email,
        String fullName,
        String phone,
        String avatarUrl,
        SystemRole role,
        UserStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static UserProfileDto from(User user) {
        return new UserProfileDto(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.getPhone(),
                user.getAvatarUrl(),
                user.getRole(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    public ProfileUpdateForm toUpdateForm() {
        ProfileUpdateForm form = new ProfileUpdateForm();
        form.setFullName(this.fullName);
        form.setPhone(this.phone);
        form.setAvatarUrl(this.avatarUrl);
        return form;
    }
}
