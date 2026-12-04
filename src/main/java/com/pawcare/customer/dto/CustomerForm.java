package com.pawcare.customer.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class CustomerForm {

    @NotBlank(message = "Vui lòng nhập họ tên khách hàng.")
    @Size(max = 150, message = "Họ tên tối đa 150 ký tự.")
    private String fullName;

    @NotBlank(message = "Vui lòng nhập số điện thoại.")
    @Size(min = 8, max = 30, message = "Số điện thoại phải từ 8 đến 30 ký tự.")
    @Pattern(regexp = "^[0-9+\\-\\s().]{8,30}$", message = "Số điện thoại không đúng định dạng.")
    private String phone;

    @Email(message = "Địa chỉ email không đúng định dạng.")
    @Size(max = 150, message = "Email tối đa 150 ký tự.")
    private String email;

    @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự.")
    private String address;

    @Size(max = 2000, message = "Ghi chú tối đa 2.000 ký tự.")
    private String notes;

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

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
