package com.pawcare.employee.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public class EmployeeForm {

    @NotBlank(message = "Vui lòng nhập mã nhân viên.")
    @Size(max = 40, message = "Mã nhân viên tối đa 40 ký tự.")
    @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Mã nhân viên chỉ gồm chữ cái, số, dấu gạch ngang (-) hoặc gạch dưới (_).")
    private String employeeCode;

    @NotBlank(message = "Vui lòng nhập họ và tên nhân viên.")
    @Size(max = 150, message = "Họ và tên tối đa 150 ký tự.")
    private String fullName;

    @Size(max = 30, message = "Số điện thoại tối đa 30 ký tự.")
    private String phone;

    @Email(message = "Địa chỉ email không hợp lệ.")
    @Size(max = 180, message = "Email tối đa 180 ký tự.")
    private String email;

    @Size(max = 100, message = "Chức danh tối đa 100 ký tự.")
    private String jobTitle;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate hiredAt;

    public String getEmployeeCode() {
        return employeeCode;
    }

    public void setEmployeeCode(String employeeCode) {
        this.employeeCode = employeeCode;
    }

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

    public String getJobTitle() {
        return jobTitle;
    }

    public void setJobTitle(String jobTitle) {
        this.jobTitle = jobTitle;
    }

    public LocalDate getHiredAt() {
        return hiredAt;
    }

    public void setHiredAt(LocalDate hiredAt) {
        this.hiredAt = hiredAt;
    }
}
