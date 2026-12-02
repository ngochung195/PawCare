package com.pawcare.expense.dto;

import java.math.BigDecimal;
import java.util.List;

public record MonthlyExpenseStatsDto(
        int year,
        int month,
        BigDecimal monthlyTotal,
        long monthlyCount,
        BigDecimal averageAmount,
        BigDecimal yearlyTotal,
        List<CategorySummaryDto> categories,
        List<MonthTrendItem> yearlyTrend
) {
    public String monthlyTotalFormatted() {
        return CurrencyFormatter.formatVnd(monthlyTotal);
    }

    public String averageAmountFormatted() {
        return CurrencyFormatter.formatVnd(averageAmount);
    }

    public String yearlyTotalFormatted() {
        return CurrencyFormatter.formatVnd(yearlyTotal);
    }

    public record MonthTrendItem(
            int month,
            BigDecimal totalAmount,
            long count,
            int barPercent,
            boolean selected
    ) {
        public String totalAmountFormatted() {
            return CurrencyFormatter.formatVnd(totalAmount);
        }
    }
}
