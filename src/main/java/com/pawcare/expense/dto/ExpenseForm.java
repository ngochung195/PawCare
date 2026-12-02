package com.pawcare.expense.dto;

import com.pawcare.expense.entity.ExpenseCategory;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDate;

public class ExpenseForm {

    @NotNull(message = "Vui lòng nhập số tiền.")
    @DecimalMin(value = "0.01", message = "Số tiền phải lớn hơn 0.")
    @Digits(integer = 12, fraction = 2, message = "Số tiền không hợp lệ (tối đa 12 chữ số nguyên và 2 chữ số thập phân).")
    private BigDecimal amount;

    @NotNull(message = "Vui lòng chọn danh mục chi phí.")
    private ExpenseCategory category = ExpenseCategory.FOOD;

    @NotBlank(message = "Mô tả khoản chi không được để trống.")
    @Size(max = 255, message = "Mô tả không vượt quá 255 ký tự.")
    private String description;

    @NotNull(message = "Vui lòng chọn ngày chi tiêu.")
    @PastOrPresent(message = "Ngày chi tiêu không được ở tương lai.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate expenseDate;

    private Long petId;

    @Size(max = 2000, message = "Ghi chú không vượt quá 2000 ký tự.")
    private String notes;

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public ExpenseCategory getCategory() {
        return category;
    }

    public void setCategory(ExpenseCategory category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDate getExpenseDate() {
        return expenseDate;
    }

    public void setExpenseDate(LocalDate expenseDate) {
        this.expenseDate = expenseDate;
    }

    public Long getPetId() {
        return petId;
    }

    public void setPetId(Long petId) {
        this.petId = petId;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
