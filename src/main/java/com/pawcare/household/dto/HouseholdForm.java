package com.pawcare.household.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class HouseholdForm {

    @NotBlank(message = "Tên hộ gia đình không được để trống.")
    @Size(min = 2, max = 120, message = "Tên hộ gia đình phải từ 2 đến 120 ký tự.")
    private String name;

    @Size(max = 500, message = "Mô tả không vượt quá 500 ký tự.")
    private String description;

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
}
