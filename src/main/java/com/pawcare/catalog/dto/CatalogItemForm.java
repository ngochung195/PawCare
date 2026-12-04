package com.pawcare.catalog.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public class CatalogItemForm {

    @NotBlank(message = "Vui lòng nhập mã dịch vụ.")
    @Size(max = 50, message = "Mã dịch vụ tối đa 50 ký tự.")
    @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Mã dịch vụ chỉ gồm chữ cái, số, dấu gạch ngang (-) hoặc gạch dưới (_).")
    private String code;

    @NotBlank(message = "Vui lòng nhập tên dịch vụ.")
    @Size(max = 150, message = "Tên dịch vụ tối đa 150 ký tự.")
    private String name;

    @Size(max = 1000, message = "Mô tả tối đa 1.000 ký tự.")
    private String description;

    @NotNull(message = "Vui lòng nhập thời lượng mặc định.")
    @Min(value = 5, message = "Thời lượng tối thiểu 5 phút.")
    @Max(value = 720, message = "Thời lượng tối đa 720 phút.")
    private Integer defaultDurationMinutes = 30;

    @NotNull(message = "Vui lòng nhập giá cơ bản (ước tính).")
    @DecimalMin(value = "0.00", message = "Giá dịch vụ không được âm.")
    private BigDecimal basePrice = BigDecimal.ZERO;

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

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getDefaultDurationMinutes() {
        return defaultDurationMinutes;
    }

    public void setDefaultDurationMinutes(Integer defaultDurationMinutes) {
        this.defaultDurationMinutes = defaultDurationMinutes;
    }

    public BigDecimal getBasePrice() {
        return basePrice;
    }

    public void setBasePrice(BigDecimal basePrice) {
        this.basePrice = basePrice;
    }
}
