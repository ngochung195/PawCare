package com.pawcare.admin.dto;

import com.pawcare.expense.dto.CurrencyFormatter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record AdminDashboardDto(
        long totalUsers,
        long activeUsers,
        long lockedUsers,
        long totalHouseholds,
        long activeHouseholds,
        long totalPets,
        long activePets,
        long totalCareTasks,
        long totalCareLogs,
        long totalHealthRecords,
        long totalVaccinations,
        long totalReminders,
        BigDecimal totalExpenseAmount,
        int selectedYear,
        List<String> monthlyLabels,
        List<Long> monthlyUserCounts,
        List<Long> monthlyHouseholdCounts,
        List<SpeciesSlice> speciesDistribution,
        List<RecentActivityItem> recentActivities
) {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATETIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public String totalExpenseFormatted() {
        return CurrencyFormatter.formatVnd(totalExpenseAmount);
    }

    public boolean hasMonthlyTrendData() {
        return monthlyUserCounts.stream().anyMatch(c -> c > 0)
                || monthlyHouseholdCounts.stream().anyMatch(c -> c > 0);
    }

    public record SpeciesSlice(
            String label,
            long count,
            int percentage
    ) {
    }

    public record RecentActivityItem(
            String category,
            String badgeClass,
            String title,
            String subtitle,
            Instant occurredAt
    ) {
        public String occurredAtFormatted() {
            return occurredAt == null ? "" : DATETIME_FMT.format(occurredAt.atZone(VN_ZONE));
        }
    }
}
