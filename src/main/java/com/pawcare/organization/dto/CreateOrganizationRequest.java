package com.pawcare.organization.dto;

import com.pawcare.organization.entity.OrganizationType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class CreateOrganizationRequest {

    @Size(max = 50, message = "Mã tổ chức tối đa 50 ký tự.")
    @Pattern(regexp = "^$|^[A-Za-z0-9_-]{3,50}$", message = "Mã tổ chức chỉ gồm chữ cái, số, gạch ngang hoặc gạch dưới (3–50 ký tự).")
    private String code;

    @NotBlank(message = "Tên tổ chức không được để trống.")
    @Size(max = 150, message = "Tên tổ chức tối đa 150 ký tự.")
    private String name;

    @NotNull(message = "Loại hình tổ chức không được để trống.")
    private OrganizationType type;

    @Size(max = 500, message = "Mô tả tối đa 500 ký tự.")
    private String description;

    @Size(max = 30, message = "Số điện thoại tối đa 30 ký tự.")
    private String phone;

    @Email(message = "Email không đúng định dạng.")
    @Size(max = 190, message = "Email tối đa 190 ký tự.")
    private String email;

    @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự.")
    private String address;

    @Size(max = 60, message = "Múi giờ tối đa 60 ký tự.")
    private String timezone;

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public OrganizationType getType() {
        return type;
    }

    public void setType(OrganizationType type) {
        this.type = type;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }
}
