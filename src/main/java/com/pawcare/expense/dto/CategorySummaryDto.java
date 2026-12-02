package com.pawcare.expense.dto;

import com.pawcare.expense.entity.ExpenseCategory;

import java.math.BigDecimal;

public record CategorySummaryDto(
        ExpenseCategory category,
        BigDecimal totalAmount,
        long count,
        int percentage
) {
    public String totalAmountFormatted() {
        return CurrencyFormatter.formatVnd(totalAmount);
    }
}
