package com.pawcare.catalog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class CatalogStepForm {

    @NotBlank(message = "Vui lòng nhập tên bước thực hiện.")
    @Size(max = 150, message = "Tên bước tối đa 150 ký tự.")
    private String title;

    @Size(max = 1000, message = "Hướng dẫn tối đa 1.000 ký tự.")
    private String instructions;

    @NotNull(message = "Vui lòng nhập thời lượng ước tính.")
    @Min(value = 0, message = "Thời lượng không được âm.")
    @Max(value = 360, message = "Thời lượng tối đa 360 phút.")
    private Integer estimatedMinutes = 5;

    private boolean requirePhoto = false;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getInstructions() {
        return instructions;
    }

    public void setInstructions(String instructions) {
        this.instructions = instructions;
    }

    public Integer getEstimatedMinutes() {
        return estimatedMinutes;
    }

    public void setEstimatedMinutes(Integer estimatedMinutes) {
        this.estimatedMinutes = estimatedMinutes;
    }

    public boolean isRequirePhoto() {
        return requirePhoto;
    }

    public void setRequirePhoto(boolean requirePhoto) {
        this.requirePhoto = requirePhoto;
    }
}
