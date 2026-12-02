package com.pawcare.expense.dto;

import com.pawcare.expense.entity.Expense;
import com.pawcare.expense.entity.ExpenseCategory;
import com.pawcare.expense.entity.ExpenseStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public record ExpenseDto(
        Long id,
        Long householdId,
        Long petId,
        String petName,
        ExpenseCategory category,
        BigDecimal amount,
        LocalDate expenseDate,
        String description,
        String notes,
        String recordedByName,
        ExpenseStatus status,
        Instant createdAt,
        boolean canManage
) {
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static ExpenseDto from(Expense e, boolean canManage) {
        return new ExpenseDto(
                e.getId(),
                e.getHousehold().getId(),
                e.getPet() != null ? e.getPet().getId() : null,
                e.getPet() != null ? e.getPet().getName() : null,
                e.getCategory(),
                e.getAmount(),
                e.getExpenseDate(),
                e.getDescription(),
                e.getNotes(),
                e.getRecordedBy().getFullName(),
                e.getStatus(),
                e.getCreatedAt(),
                canManage
        );
    }

    public ExpenseForm toForm() {
        ExpenseForm form = new ExpenseForm();
        form.setAmount(amount);
        form.setCategory(category);
        form.setDescription(description);
        form.setExpenseDate(expenseDate);
        form.setPetId(petId);
        form.setNotes(notes);
        return form;
    }

    public boolean isArchived() {
        return status == ExpenseStatus.ARCHIVED;
    }

    public String amountFormatted() {
        return CurrencyFormatter.formatVnd(amount);
    }

    public String expenseDateFormatted() {
        return expenseDate == null ? "" : DATE_FMT.format(expenseDate);
    }

    public String createdAtFormatted() {
        return createdAt == null ? "" : DATETIME_FMT.format(createdAt.atZone(VN_ZONE));
    }
}
