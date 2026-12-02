package com.pawcare.dashboard.service;

import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.care.service.CareTaskService;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.expense.service.ExpenseService;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.health.repository.VaccinationRepository;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.notification.repository.NotificationRepository;
import com.pawcare.notification.repository.ReminderRepository;
import com.pawcare.pet.service.PetService;
import com.pawcare.security.HouseholdAccessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock
    private HouseholdAccessGuard accessGuard;
    @Mock
    private HouseholdService householdService;
    @Mock
    private PetService petService;
    @Mock
    private CareTaskService careTaskService;
    @Mock
    private CareTaskRepository careTaskRepository;
    @Mock
    private CareLogRepository careLogRepository;
    @Mock
    private HealthRecordRepository healthRecordRepository;
    @Mock
    private VaccinationRepository vaccinationRepository;
    @Mock
    private ReminderRepository reminderRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private ExpenseService expenseService;

    private DashboardService dashboardService;

    @BeforeEach
    void setUp() {
        dashboardService = new DashboardService(
                accessGuard,
                householdService,
                petService,
                careTaskService,
                careTaskRepository,
                careLogRepository,
                healthRecordRepository,
                vaccinationRepository,
                reminderRepository,
                notificationRepository,
                expenseService,
                Clock.systemUTC()
        );
    }

    @Test
    void unauthorizedUserIsBlockedBeforeAnyModuleQueryRuns() {
        when(accessGuard.requireMemberAllowLocked(99L, 10L))
                .thenThrow(new AccessDeniedHouseholdException("Không có quyền truy cập hộ gia đình."));

        assertThatThrownBy(() -> dashboardService.getDashboard(99L, 10L))
                .isInstanceOf(AccessDeniedHouseholdException.class);

        verifyNoInteractions(
                householdService,
                petService,
                careTaskService,
                careTaskRepository,
                careLogRepository,
                healthRecordRepository,
                vaccinationRepository,
                reminderRepository,
                notificationRepository,
                expenseService
        );
    }
}
