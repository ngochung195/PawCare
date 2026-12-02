package com.pawcare.expense.entity;

public enum ExpenseStatus {
    ACTIVE("Đang tính"),
    ARCHIVED("Đã lưu trữ");

    private final String displayName;

    ExpenseStatus(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
