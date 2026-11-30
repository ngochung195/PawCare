package com.pawcare.pet.dto;

import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

public class PetForm {

    @NotBlank(message = "Tên thú cưng không được để trống.")
    @Size(max = 100, message = "Tên thú cưng không vượt quá 100 ký tự.")
    private String name;

    @NotNull(message = "Vui lòng chọn loài thú cưng.")
    private PetSpecies species;

    @Size(max = 100, message = "Giống không vượt quá 100 ký tự.")
    private String breed;

    private PetGender gender = PetGender.UNKNOWN;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    @PastOrPresent(message = "Ngày sinh không được ở tương lai.")
    private LocalDate birthDate;

    @DecimalMin(value = "0.01", message = "Cân nặng phải lớn hơn 0 kg.")
    @DecimalMax(value = "500.00", message = "Cân nặng không hợp lệ (tối đa 500 kg).")
    private BigDecimal weightKg;

    @Size(max = 80, message = "Màu lông không vượt quá 80 ký tự.")
    private String coatColor;

    @Size(max = 500, message = "Mô tả không vượt quá 500 ký tự.")
    private String description;

    @Size(max = 2000, message = "Ghi chú không vượt quá 2000 ký tự.")
    private String notes;

    @Size(max = 500, message = "Đường dẫn ảnh không vượt quá 500 ký tự.")
    @Pattern(
            regexp = "^$|^https?://.*$|^/.*$",
            message = "Đường dẫn ảnh phải bắt đầu bằng http://, https:// hoặc /."
    )
    private String avatarUrl;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public PetSpecies getSpecies() {
        return species;
    }

    public void setSpecies(PetSpecies species) {
        this.species = species;
    }

    public String getBreed() {
        return breed;
    }

    public void setBreed(String breed) {
        this.breed = breed;
    }

    public PetGender getGender() {
        return gender;
    }

    public void setGender(PetGender gender) {
        this.gender = gender;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public void setBirthDate(LocalDate birthDate) {
        this.birthDate = birthDate;
    }

    public BigDecimal getWeightKg() {
        return weightKg;
    }

    public void setWeightKg(BigDecimal weightKg) {
        this.weightKg = weightKg;
    }

    public String getCoatColor() {
        return coatColor;
    }

    public void setCoatColor(String coatColor) {
        this.coatColor = coatColor;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
    }
}
