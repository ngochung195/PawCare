package com.pawcare.dashboard.dto;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.expense.dto.MonthlyExpenseStatsDto;
import com.pawcare.household.dto.HouseholdDetailDto;
import com.pawcare.notification.dto.NotificationDto;
import com.pawcare.notification.dto.ReminderDto;
import com.pawcare.pet.dto.PetSummaryDto;

import java.util.List;

public record DashboardDto(
        HouseholdDetailDto household,
        int totalPets,
        List<PetSummaryDto> pets,
        List<CareTaskDto> todayTasks,
        List<CareTaskDto> upcomingTasks,
        List<CareLogDto> recentCareLogs,
        List<DashboardHealthItemDto> recentHealthRecords,
        List<DashboardVaccinationItemDto> upcomingVaccinations,
        List<ReminderDto> upcomingReminders,
        long unreadNotificationCount,
        List<NotificationDto> unreadNotifications,
        MonthlyExpenseStatsDto monthlyExpenseStats
) {
}
