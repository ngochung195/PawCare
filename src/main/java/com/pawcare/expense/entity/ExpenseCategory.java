package com.pawcare.expense.entity;

public enum ExpenseCategory {
    FOOD("Thức ăn"),
    HEALTHCARE("Khám chữa bệnh"),
    VACCINATION("Tiêm phòng"),
    GROOMING("Tắm & làm đẹp"),
    ACCESSORIES("Phụ kiện & đồ chơi"),
    OTHER("Khác");

    private final String displayName;

    ExpenseCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
