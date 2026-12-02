package com.pawcare.dashboard.service;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.care.service.CareTaskService;
import com.pawcare.dashboard.dto.DashboardDto;
import com.pawcare.dashboard.dto.DashboardHealthItemDto;
import com.pawcare.dashboard.dto.DashboardVaccinationItemDto;
import com.pawcare.expense.dto.MonthlyExpenseStatsDto;
import com.pawcare.expense.service.ExpenseService;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.health.repository.VaccinationRepository;
import com.pawcare.household.dto.HouseholdDetailDto;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.notification.dto.NotificationDto;
import com.pawcare.notification.dto.ReminderDto;
import com.pawcare.notification.entity.NotificationStatus;
import com.pawcare.notification.repository.NotificationRepository;
import com.pawcare.notification.repository.ReminderRepository;
import com.pawcare.pet.dto.PetSummaryDto;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.service.PetService;
import com.pawcare.security.HouseholdAccessGuard;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    private static final Pageable TOP_FIVE = PageRequest.of(0, 5);
    private static final Pageable TOP_SIX = PageRequest.of(0, 6);

    private final HouseholdAccessGuard accessGuard;
    private final HouseholdService householdService;
    private final PetService petService;
    private final CareTaskService careTaskService;
    private final CareTaskRepository careTaskRepository;
    private final CareLogRepository careLogRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final VaccinationRepository vaccinationRepository;
    private final ReminderRepository reminderRepository;
    private final NotificationRepository notificationRepository;
    private final ExpenseService expenseService;
    private final Clock clock;

    public DashboardService(
            HouseholdAccessGuard accessGuard,
            HouseholdService householdService,
            PetService petService,
            CareTaskService careTaskService,
            CareTaskRepository careTaskRepository,
            CareLogRepository careLogRepository,
            HealthRecordRepository healthRecordRepository,
            VaccinationRepository vaccinationRepository,
            ReminderRepository reminderRepository,
            NotificationRepository notificationRepository,
            ExpenseService expenseService,
            Clock clock
    ) {
        this.accessGuard = accessGuard;
        this.householdService = householdService;
        this.petService = petService;
        this.careTaskService = careTaskService;
        this.careTaskRepository = careTaskRepository;
        this.careLogRepository = careLogRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.vaccinationRepository = vaccinationRepository;
        this.reminderRepository = reminderRepository;
        this.notificationRepository = notificationRepository;
        this.expenseService = expenseService;
        this.clock = clock;
    }

    public DashboardDto getDashboard(Long userId, Long householdId) {
        // Strictly authorize BEFORE querying any household data
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, householdId);
        boolean isOwner = membership.getRole() == HouseholdRole.OWNER;

        LocalDate today = LocalDate.now(clock);
        Instant now = Instant.now(clock);

        HouseholdDetailDto household = householdService.getHouseholdDetail(userId, householdId);
        List<PetSummaryDto> pets = petService.listPets(userId, householdId, PetStatus.ACTIVE, null, null);

        List<CareTaskDto> todayTasks = careTaskService.getDailyTasks(userId, householdId, today, null);

        List<CareTask> upcomingWindow = careTaskRepository.findPendingTasksUpToDate(
                householdId, today.plusDays(7), null
        );
        List<CareTaskDto> upcomingTasks = upcomingWindow.stream()
                .filter(t -> t.getNextOccurrenceDate() != null && t.getNextOccurrenceDate().isAfter(today))
                .limit(6)
                .map(t -> CareTaskDto.from(t, isOwner || t.getCreatedBy().getId().equals(userId)))
                .toList();

        List<CareLogDto> recentCareLogs = careLogRepository.findRecentByHousehold(householdId, TOP_FIVE)
                .stream()
                .map(CareLogDto::from)
                .toList();

        List<DashboardHealthItemDto> recentHealthRecords = healthRecordRepository
                .findRecentActiveByHousehold(householdId, TOP_FIVE)
                .stream()
                .map(DashboardHealthItemDto::from)
                .toList();

        List<DashboardVaccinationItemDto> upcomingVaccinations = vaccinationRepository
                .findDueOrUpcomingByHousehold(householdId, today.plusDays(30), TOP_FIVE)
                .stream()
                .map(DashboardVaccinationItemDto::from)
                .toList();

        List<ReminderDto> upcomingReminders = reminderRepository
                .findUpcomingPendingByHousehold(householdId, now.plus(Duration.ofDays(14)), TOP_SIX)
                .stream()
                .map(r -> ReminderDto.from(r, isOwner
                        || r.getCreatedBy().getId().equals(userId)
                        || r.getRecipient().getId().equals(userId)))
                .toList();

        long unreadCount = notificationRepository.countByUserIdAndHouseholdIdAndStatus(
                userId, householdId, NotificationStatus.UNREAD
        );
        List<NotificationDto> unreadNotifications = notificationRepository
                .findRecentUnreadByUserAndHousehold(userId, householdId, TOP_FIVE)
                .stream()
                .map(NotificationDto::from)
                .toList();

        MonthlyExpenseStatsDto monthlyExpenseStats = expenseService.getMonthlyStatistics(
                userId, householdId, today.getYear(), today.getMonthValue()
        );

        return new DashboardDto(
                household,
                pets.size(),
                pets,
                todayTasks,
                upcomingTasks,
                recentCareLogs,
                recentHealthRecords,
                upcomingVaccinations,
                upcomingReminders,
                unreadCount,
                unreadNotifications,
                monthlyExpenseStats
        );
    }
}
