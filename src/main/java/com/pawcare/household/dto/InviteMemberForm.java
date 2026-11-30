package com.pawcare.household.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class InviteMemberForm {

    @NotBlank(message = "Vui lòng nhập địa chỉ email người được mời.")
    @Email(message = "Định dạng email không hợp lệ.")
    @Size(max = 255, message = "Email không vượt quá 255 ký tự.")
    private String email;

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
