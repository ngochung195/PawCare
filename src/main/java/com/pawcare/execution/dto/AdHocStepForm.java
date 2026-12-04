package com.pawcare.execution.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AdHocStepForm {

    @NotBlank(message = "Vui lòng nhập tên bước phát sinh.")
    @Size(max = 150, message = "Tên bước tối đa 150 ký tự.")
    private String title;

    @Size(max = 1000, message = "Hướng dẫn tối đa 1000 ký tự.")
    private String instructions;

    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự.")
    private String notes;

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

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
