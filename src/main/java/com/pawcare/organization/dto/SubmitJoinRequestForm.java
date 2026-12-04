package com.pawcare.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class SubmitJoinRequestForm {

    @NotBlank(message = "Vui lòng nhập mã mời tham gia.")
    @Size(min = 8, max = 12, message = "Mã mời phải có độ dài từ 8 đến 12 ký tự.")
    private String code;

    @Size(max = 500, message = "Lời nhắn tối đa 500 ký tự.")
    private String message;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
