package com.pawcare.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class ProfileUpdateForm {

    @NotBlank(message = "Họ và tên không được để trống.")
    @Size(min = 2, max = 120, message = "Họ và tên phải từ 2 đến 120 ký tự.")
    private String fullName;

    @Size(max = 20, message = "Số điện thoại không vượt quá 20 ký tự.")
    @Pattern(
            regexp = "^$|^[0-9+\\-\\s().]{8,20}$",
            message = "Số điện thoại chỉ gồm chữ số và ký tự hợp lệ (8–20 ký tự)."
    )
    private String phone;

    @Size(max = 500, message = "Đường dẫn ảnh đại diện không vượt quá 500 ký tự.")
    @Pattern(
            regexp = "^$|^https?://.*$|^/.*$",
            message = "Đường dẫn ảnh đại diện phải bắt đầu bằng http://, https:// hoặc /."
    )
    private String avatarUrl;

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }
}
