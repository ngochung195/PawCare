package com.pawcare.admin.service;

import com.pawcare.admin.dto.AdminDashboardDto;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.expense.repository.ExpenseRepository;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.health.repository.VaccinationRepository;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.notification.repository.ReminderRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@PreAuthorize("hasRole('ADMIN')")
@Transactional(readOnly = true)
public class AdminDashboardService {

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Pageable TOP_FIVE = PageRequest.of(0, 5);

    private final UserRepository userRepository;
    private final HouseholdRepository householdRepository;
    private final PetRepository petRepository;
    private final CareTaskRepository careTaskRepository;
    private final CareLogRepository careLogRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final VaccinationRepository vaccinationRepository;
    private final ReminderRepository reminderRepository;
    private final ExpenseRepository expenseRepository;
    private final Clock clock;

    public AdminDashboardService(
            UserRepository userRepository,
            HouseholdRepository householdRepository,
            PetRepository petRepository,
            CareTaskRepository careTaskRepository,
            CareLogRepository careLogRepository,
            HealthRecordRepository healthRecordRepository,
            VaccinationRepository vaccinationRepository,
            ReminderRepository reminderRepository,
            ExpenseRepository expenseRepository,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.householdRepository = householdRepository;
        this.petRepository = petRepository;
        this.careTaskRepository = careTaskRepository;
        this.careLogRepository = careLogRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.vaccinationRepository = vaccinationRepository;
        this.reminderRepository = reminderRepository;
        this.expenseRepository = expenseRepository;
        this.clock = clock;
    }

    public AdminDashboardDto getDashboardStats(Integer requestedYear) {
        int currentYear = LocalDate.now(clock).getYear();
        int year = (requestedYear == null || requestedYear < 2000 || requestedYear > 2100)
                ? currentYear : requestedYear;

        long totalUsers = userRepository.count();
        long activeUsers = userRepository.countByStatus(UserStatus.ACTIVE);
        long lockedUsers = userRepository.countByStatus(UserStatus.LOCKED);

        long totalHouseholds = householdRepository.count();
        long activeHouseholds = householdRepository.countByStatus(HouseholdStatus.ACTIVE);

        long totalPets = petRepository.count();
        long activePets = petRepository.countByStatus(PetStatus.ACTIVE);

        long totalCareTasks = careTaskRepository.count();
        long totalCareLogs = careLogRepository.count();
        long totalHealthRecords = healthRecordRepository.count();
        long totalVaccinations = vaccinationRepository.count();
        long totalReminders = reminderRepository.count();

        BigDecimal totalExpenseAmount = expenseRepository.sumAllActiveAmount();
        if (totalExpenseAmount == null) {
            totalExpenseAmount = BigDecimal.ZERO;
        }

        // Monthly User & Household registrations in selected year (aggregated at DB)
        Instant yearStart = LocalDate.of(year, 1, 1).atStartOfDay(VN_ZONE).toInstant();
        Instant yearEnd = LocalDate.of(year + 1, 1, 1).atStartOfDay(VN_ZONE).toInstant();

        Map<Integer, Long> usersByMonth = new HashMap<>();
        for (UserRepository.MonthlyCountProjection p : userRepository.countRegisteredByMonth(yearStart, yearEnd)) {
            usersByMonth.put(p.getMonthNumber(), p.getTotalCount());
        }

        Map<Integer, Long> householdsByMonth = new HashMap<>();
        for (HouseholdRepository.MonthlyCountProjection p : householdRepository.countCreatedByMonth(yearStart, yearEnd)) {
            householdsByMonth.put(p.getMonthNumber(), p.getTotalCount());
        }

        List<String> monthlyLabels = new ArrayList<>(12);
        List<Long> monthlyUserCounts = new ArrayList<>(12);
        List<Long> monthlyHouseholdCounts = new ArrayList<>(12);
        for (int m = 1; m <= 12; m++) {
            monthlyLabels.add("T" + m);
            monthlyUserCounts.add(usersByMonth.getOrDefault(m, 0L));
            monthlyHouseholdCounts.add(householdsByMonth.getOrDefault(m, 0L));
        }

        // Species distribution (aggregated at DB)
        List<AdminDashboardDto.SpeciesSlice> speciesSlices = new ArrayList<>();
        for (PetRepository.SpeciesCountProjection p : petRepository.countGroupedBySpecies()) {
            int pct = totalPets > 0 ? (int) Math.round((p.getPetCount() * 100.0) / totalPets) : 0;
            speciesSlices.add(new AdminDashboardDto.SpeciesSlice(
                    p.getSpecies().getDisplayName(),
                    p.getPetCount(),
                    pct
            ));
        }

        // Recent system activities (strictly non-sensitive metadata; NO private health contents)
        List<AdminDashboardDto.RecentActivityItem> activities = new ArrayList<>();

        for (User u : userRepository.findRecentUsers(TOP_FIVE)) {
            activities.add(new AdminDashboardDto.RecentActivityItem(
                    "Người dùng mới",
                    "admin-badge",
                    u.getFullName(),
                    "Vai trò: " + (u.getRole().name().equals("ADMIN") ? "Quản trị viên" : "Người dùng")
                            + " · Trạng thái: " + (u.getStatus() == UserStatus.ACTIVE ? "Hoạt động" : "Bị khóa"),
                    u.getCreatedAt()
            ));
        }

        for (Household h : householdRepository.findRecentWithCreator(TOP_FIVE)) {
            activities.add(new AdminDashboardDto.RecentActivityItem(
                    "Hộ gia đình",
                    "admin-badge-success",
                    h.getName(),
                    "Tạo bởi " + h.getCreatedBy().getFullName() + " · " + h.getStatus().getDisplayName(),
                    h.getCreatedAt()
            ));
        }

        for (Pet p : petRepository.findRecentWithHousehold(TOP_FIVE)) {
            activities.add(new AdminDashboardDto.RecentActivityItem(
                    "Thú cưng mới",
                    "admin-badge-warning",
                    p.getName() + " (" + p.getSpecies().getDisplayName() + ")",
                    "Thuộc hộ gia đình " + p.getHousehold().getName(),
                    p.getCreatedAt()
            ));
        }

        activities.sort(Comparator.comparing(
                AdminDashboardDto.RecentActivityItem::occurredAt,
                Comparator.nullsLast(Comparator.reverseOrder())
        ));
        List<AdminDashboardDto.RecentActivityItem> topActivities = activities.size() > 8
                ? activities.subList(0, 8) : activities;

        return new AdminDashboardDto(
                totalUsers,
                activeUsers,
                lockedUsers,
                totalHouseholds,
                activeHouseholds,
                totalPets,
                activePets,
                totalCareTasks,
                totalCareLogs,
                totalHealthRecords,
                totalVaccinations,
                totalReminders,
                totalExpenseAmount,
                year,
                monthlyLabels,
                monthlyUserCounts,
                monthlyHouseholdCounts,
                speciesSlices,
                topActivities
        );
    }
}
