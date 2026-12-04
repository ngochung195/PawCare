package com.pawcare.customer.dto;

import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public class CustomerPetForm {

    @NotBlank(message = "Vui lòng nhập tên thú cưng.")
    @Size(max = 100, message = "Tên thú cưng tối đa 100 ký tự.")
    private String name;

    @NotNull(message = "Vui lòng chọn loài thú cưng.")
    private PetSpecies species = PetSpecies.DOG;

    @Size(max = 100, message = "Giống tối đa 100 ký tự.")
    private String breed;

    private PetGender gender = PetGender.UNKNOWN;

    @DecimalMin(value = "0.1", message = "Cân nặng phải lớn hơn 0.")
    @DecimalMax(value = "200.0", message = "Cân nặng tối đa 200 kg.")
    private BigDecimal weightKg;

    @Size(max = 80, message = "Màu lông tối đa 80 ký tự.")
    private String coatColor;

    @Size(max = 1000, message = "Ghi chú tối đa 1.000 ký tự.")
    private String notes;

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

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
