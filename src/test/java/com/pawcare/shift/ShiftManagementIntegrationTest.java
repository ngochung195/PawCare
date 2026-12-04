package com.pawcare.shift;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.employee.dto.EmployeeDetailDto;
import com.pawcare.employee.dto.EmployeeForm;
import com.pawcare.employee.entity.EmploymentStatus;
import com.pawcare.employee.service.EmployeeService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.shift.dto.ShiftAssignmentDto;
import com.pawcare.shift.dto.ShiftAssignmentForm;
import com.pawcare.shift.dto.WorkShiftDto;
import com.pawcare.shift.dto.WorkShiftForm;
import com.pawcare.shift.entity.ShiftAssignmentStatus;
import com.pawcare.shift.service.ShiftService;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ShiftManagementIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ShiftService shiftService;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User shopAOwner;
    private User shopBOwner;

    @BeforeEach
    void setUp() {
        shopAOwner = createUser("shift-owner-a@test.local", "Chủ Shop Ca A");
        shopBOwner = createUser("shift-owner-b@test.local", "Chủ Shop Ca B");
    }

    @Test
    void createsShiftTemplatesHandlesOvernightAndBlocksOverlappingAssignments() {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Shift A");
        EmployeeDetailDto emp = createEmployee(shopAOwner.getId(), shopA.id(), "NV-S1", "Nguyễn An");

        // Invalid equal start/end time rejected
        WorkShiftForm invalid = new WorkShiftForm();
        invalid.setName("Ca lỗi");
        invalid.setStartTime(LocalTime.of(9, 0));
        invalid.setEndTime(LocalTime.of(9, 0));
        assertThatThrownBy(() -> shiftService.createShiftTemplate(shopAOwner.getId(), shopA.id(), invalid))
                .isInstanceOf(BusinessRuleException.class);

        // Create Morning (08:00-12:00), Overlapping Midday (10:00-14:00), and Overnight (22:00-06:00)
        WorkShiftDto morning = createShift(shopAOwner.getId(), shopA.id(), "Ca sáng", LocalTime.of(8, 0), LocalTime.of(12, 0));
        WorkShiftDto overlapShift = createShift(shopAOwner.getId(), shopA.id(), "Ca trưa", LocalTime.of(10, 0), LocalTime.of(14, 0));
        WorkShiftDto overnight = createShift(shopAOwner.getId(), shopA.id(), "Ca đêm", LocalTime.of(22, 0), LocalTime.of(6, 0));
        assertThat(overnight.overnight()).isTrue();

        LocalDate workDay = LocalDate.of(2026, 12, 7); // Monday
        ShiftAssignmentForm a1 = new ShiftAssignmentForm();
        a1.setShiftId(morning.id());
        a1.setEmployeeId(emp.id());
        a1.setWorkDate(workDay);
        ShiftAssignmentDto assignedMorning = shiftService.assignShift(shopAOwner.getId(), shopA.id(), a1);
        assertThat(assignedMorning.startAt()).isEqualTo(LocalDateTime.of(workDay, LocalTime.of(8, 0)));
        assertThat(assignedMorning.endAt()).isEqualTo(LocalDateTime.of(workDay, LocalTime.of(12, 0)));

        // Overlapping shift on same employee -> BLOCKED
        ShiftAssignmentForm aOverlap = new ShiftAssignmentForm();
        aOverlap.setShiftId(overlapShift.id());
        aOverlap.setEmployeeId(emp.id());
        aOverlap.setWorkDate(workDay);
        assertThatThrownBy(() -> shiftService.assignShift(shopAOwner.getId(), shopA.id(), aOverlap))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("chồng lấn");

        // Overnight shift on Monday 22:00 -> Tuesday 06:00 succeeds
        ShiftAssignmentForm aNight = new ShiftAssignmentForm();
        aNight.setShiftId(overnight.id());
        aNight.setEmployeeId(emp.id());
        aNight.setWorkDate(workDay);
        ShiftAssignmentDto assignedNight = shiftService.assignShift(shopAOwner.getId(), shopA.id(), aNight);
        assertThat(assignedNight.endAt()).isEqualTo(LocalDateTime.of(workDay.plusDays(1), LocalTime.of(6, 0)));

        // Early shift on Tuesday 05:00-09:00 overlaps Monday's overnight shift -> BLOCKED!
        WorkShiftDto earlyTue = createShift(shopAOwner.getId(), shopA.id(), "Ca sớm", LocalTime.of(5, 0), LocalTime.of(9, 0));
        ShiftAssignmentForm aTueEarly = new ShiftAssignmentForm();
        aTueEarly.setShiftId(earlyTue.id());
        aTueEarly.setEmployeeId(emp.id());
        aTueEarly.setWorkDate(workDay.plusDays(1));
        assertThatThrownBy(() -> shiftService.assignShift(shopAOwner.getId(), shopA.id(), aTueEarly))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("chồng lấn");
    }

    @Test
    void blocksResignedOnLeaveExternalEmployeesAndAbsentAppointmentAvailability() {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Rules A");
        OrganizationSummaryDto shopB = createShop(shopBOwner.getId(), "Shop Rules B");

        WorkShiftDto morningA = createShift(shopAOwner.getId(), shopA.id(), "Ca sáng", LocalTime.of(8, 0), LocalTime.of(12, 0));
        EmployeeDetailDto activeEmp = createEmployee(shopAOwner.getId(), shopA.id(), "NV-ACT", "Trần Bình");
        EmployeeDetailDto onLeaveEmp = createEmployee(shopAOwner.getId(), shopA.id(), "NV-LV", "Lê Chi");
        EmployeeDetailDto resignedEmp = createEmployee(shopAOwner.getId(), shopA.id(), "NV-RES", "Phạm Dũng");
        EmployeeDetailDto externalEmpB = createEmployee(shopBOwner.getId(), shopB.id(), "NV-EXT", "Hoàng Shop B");

        employeeService.changeStatus(shopAOwner.getId(), shopA.id(), onLeaveEmp.id(), EmploymentStatus.ON_LEAVE);
        employeeService.markResigned(shopAOwner.getId(), shopA.id(), resignedEmp.id(), LocalDate.now());

        LocalDate day = LocalDate.of(2026, 12, 8);

        // ON_LEAVE blocked
        assertThatThrownBy(() -> shiftService.assignShift(shopAOwner.getId(), shopA.id(), buildForm(morningA.id(), onLeaveEmp.id(), day)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("nghỉ phép");

        // RESIGNED blocked
        assertThatThrownBy(() -> shiftService.assignShift(shopAOwner.getId(), shopA.id(), buildForm(morningA.id(), resignedEmp.id(), day)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("nghỉ việc");

        // External Shop B employee blocked
        assertThatThrownBy(() -> shiftService.assignShift(shopAOwner.getId(), shopA.id(), buildForm(morningA.id(), externalEmpB.id(), day)))
                .isInstanceOf(ResourceNotFoundException.class);

        // Active employee assigned -> available for Appointment in 09:00-10:00
        ShiftAssignmentDto assigned = shiftService.assignShift(shopAOwner.getId(), shopA.id(), buildForm(morningA.id(), activeEmp.id(), day));
        assertThat(shiftService.isEmployeeAvailableForAppointment(
                shopA.id(), activeEmp.id(),
                LocalDateTime.of(day, LocalTime.of(9, 0)),
                LocalDateTime.of(day, LocalTime.of(10, 0))
        )).isTrue();

        // Mark ABSENT -> NO LONGER available for Appointment!
        ShiftAssignmentDto absent = shiftService.markAbsent(shopAOwner.getId(), shopA.id(), assigned.id(), "Nghỉ không phép");
        assertThat(absent.status()).isEqualTo(ShiftAssignmentStatus.ABSENT);
        assertThat(shiftService.isEmployeeAvailableForAppointment(
                shopA.id(), activeEmp.id(),
                LocalDateTime.of(day, LocalTime.of(9, 0)),
                LocalDateTime.of(day, LocalTime.of(10, 0))
        )).isFalse();

        // Cross-org isolation: Shop B owner cannot view Shop A's shift assignment
        assertThatThrownBy(() -> shiftService.getAssignmentDetail(shopBOwner.getId(), shopB.id(), assigned.id()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void supportsWeeklyScheduleLifecycleAndControllerRendering() throws Exception {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Weekly A");
        WorkShiftDto morning = createShift(shopAOwner.getId(), shopA.id(), "Ca sáng", LocalTime.of(8, 0), LocalTime.of(12, 0));
        EmployeeDetailDto emp = createEmployee(shopAOwner.getId(), shopA.id(), "NV-W1", "Đỗ Linh");

        LocalDate monday = LocalDate.of(2026, 12, 7).with(DayOfWeek.MONDAY);
        ShiftAssignmentDto monShift = shiftService.assignShift(shopAOwner.getId(), shopA.id(), buildForm(morning.id(), emp.id(), monday));
        shiftService.assignShift(shopAOwner.getId(), shopA.id(), buildForm(morning.id(), emp.id(), monday.plusDays(2)));
        // Next week shift (should NOT appear in current week)
        shiftService.assignShift(shopAOwner.getId(), shopA.id(), buildForm(morning.id(), emp.id(), monday.plusWeeks(1)));

        // Start & Complete shift lifecycle
        ShiftAssignmentDto working = shiftService.startShift(shopAOwner.getId(), shopA.id(), monShift.id());
        assertThat(working.status()).isEqualTo(ShiftAssignmentStatus.WORKING);
        ShiftAssignmentDto completed = shiftService.completeShift(shopAOwner.getId(), shopA.id(), monShift.id());
        assertThat(completed.status()).isEqualTo(ShiftAssignmentStatus.COMPLETED);

        // Weekly schedule returns exactly 2 shifts for that week
        List<ShiftAssignmentDto> weekly = shiftService.getWeeklySchedule(shopAOwner.getId(), shopA.id(), monday.plusDays(3), null);
        assertThat(weekly).hasSize(2);

        // Controller renders weekly schedule & templates cleanly
        mockMvc.perform(get("/shop/shifts")
                        .param("view", "week")
                        .param("date", monday.toString())
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(shopAOwner))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đỗ Linh")))
                .andExpect(content().string(containsString("Ca sáng")));

        mockMvc.perform(get("/shop/shifts/templates")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(shopAOwner))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ca sáng")));
    }

    private ShiftAssignmentForm buildForm(Long shiftId, Long employeeId, LocalDate date) {
        ShiftAssignmentForm f = new ShiftAssignmentForm();
        f.setShiftId(shiftId);
        f.setEmployeeId(employeeId);
        f.setWorkDate(date);
        return f;
    }

    private WorkShiftDto createShift(Long userId, Long orgId, String name, LocalTime start, LocalTime end) {
        WorkShiftForm f = new WorkShiftForm();
        f.setName(name);
        f.setStartTime(start);
        f.setEndTime(end);
        return shiftService.createShiftTemplate(userId, orgId, f);
    }

    private EmployeeDetailDto createEmployee(Long userId, Long orgId, String code, String name) {
        EmployeeForm f = new EmployeeForm();
        f.setEmployeeCode(code);
        f.setFullName(name);
        f.setJobTitle("Nhân viên");
        return employeeService.createEmployee(userId, orgId, f);
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.save(u);
    }
}
