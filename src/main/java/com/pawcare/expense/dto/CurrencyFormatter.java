package com.pawcare.expense.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public final class CurrencyFormatter {

    private static final DecimalFormatSymbols VN_SYMBOLS;

    static {
        VN_SYMBOLS = new DecimalFormatSymbols(Locale.forLanguageTag("vi-VN"));
        VN_SYMBOLS.setGroupingSeparator('.');
        VN_SYMBOLS.setDecimalSeparator(',');
    }

    private CurrencyFormatter() {
    }

    public static String formatVnd(BigDecimal amount) {
        if (amount == null) {
            return "0 ₫";
        }
        BigDecimal normalized = amount.stripTrailingZeros();
        boolean hasFraction = normalized.scale() > 0;
        DecimalFormat fmt = new DecimalFormat(hasFraction ? "#,##0.##" : "#,##0", VN_SYMBOLS);
        fmt.setRoundingMode(RoundingMode.HALF_UP);
        return fmt.format(amount) + " ₫";
    }
}
