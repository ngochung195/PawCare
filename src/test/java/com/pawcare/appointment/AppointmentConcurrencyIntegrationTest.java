package com.pawcare.appointment;

import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentForm;
import com.pawcare.appointment.dto.AppointmentStaffDto;
import com.pawcare.appointment.dto.EmployeeAvailabilityDto;
import com.pawcare.appointment.entity.AppointmentStaffStatus;
import com.pawcare.appointment.entity.StaffAssignmentRole;
import com.pawcare.appointment.repository.AppointmentRepository;
import com.pawcare.appointment.repository.AppointmentStaffRepository;
import com.pawcare.appointment.service.AppointmentService;
import com.pawcare.appointment.service.AppointmentStaffService;
import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.dto.CatalogItemForm;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.customer.dto.CustomerDetailDto;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.dto.CustomerPetDto;
import com.pawcare.customer.dto.CustomerPetForm;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.employee.dto.EmployeeDetailDto;
import com.pawcare.employee.dto.EmployeeForm;
import com.pawcare.employee.entity.EmploymentStatus;
import com.pawcare.employee.service.EmployeeService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.pet.entity.PetSpecies;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AppointmentConcurrencyIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;
    private final List<Long> createdOrgIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @AfterEach
    void cleanUpCommittedTestData() {
        for (Long orgId : createdOrgIds) {
            jdbcTemplate.update("DELETE FROM appointment_staff WHERE appointment_id IN (SELECT id FROM appointments WHERE organization_id = ?)", orgId);
            jdbcTemplate.update("DELETE FROM appointment_tasks WHERE appointment_id IN (SELECT id FROM appointments WHERE organization_id = ?)", orgId);
            jdbcTemplate.update("DELETE FROM appointments WHERE organization_id = ?", orgId);
            jdbcTemplate.update("DELETE FROM shift_assignments WHERE organization_id = ?", orgId);
            jdbcTemplate.update("DELETE FROM work_shifts WHERE organization_id = ?", orgId);
            jdbcTemplate.update("DELETE FROM employee_profiles WHERE organization_id = ?", orgId);
            jdbcTemplate.update("DELETE FROM care_task_step_templates WHERE catalog_id IN (SELECT id FROM care_task_catalog WHERE organization_id = ?)", orgId);
            jdbcTemplate.update("DELETE FROM care_task_catalog WHERE organization_id = ?", orgId);
            jdbcTemplate.update("DELETE FROM organization_pet_links WHERE organization_id = ?", orgId);
            jdbcTemplate.update("DELETE FROM pet_ownerships WHERE pet_id IN (SELECT id FROM pets WHERE organization_id = ?)", orgId);
            jdbcTemplate.update("DELETE FROM pets WHERE organization_id = ?", orgId);
            jdbcTemplate.update("DELETE FROM customers WHERE organization_id = ?", orgId);
            jdbcTemplate.update("DELETE FROM organization_member_roles WHERE member_id IN (SELECT id FROM organization_members WHERE organization_id = ?)", orgId);
            jdbcTemplate.update("DELETE FROM organization_members WHERE organization_id = ?", orgId);
            jdbcTemplate.update("DELETE FROM organizations WHERE id = ?", orgId);
        }
        for (Long userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        createdOrgIds.clear();
        createdUserIds.clear();
    }

    @Autowired
    private AppointmentService appointmentService;
    @Autowired
    private AppointmentStaffService appointmentStaffService;
    @Autowired
    private AppointmentRepository appointmentRepository;
    @Autowired
    private AppointmentStaffRepository appointmentStaffRepository;
    @Autowired
    private CustomerService customerService;
    @Autowired
    private CareTaskCatalogService catalogService;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private ShiftService shiftService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void concurrentBookingsForSameEmployeeAllowOnlyOneSuccessAndZeroOrphans() throws Exception {
        String tag = uniqueTag();
        User owner = createUser("conc-emp-owner-" + tag + "@test.local", "Chủ Shop Concurrency Emp");
        OrganizationSummaryDto shop = createShop(owner.getId(), "Shop Conc Emp " + tag);

        CustomerDetailDto c1 = createCustomer(owner.getId(), shop.id(), "Khách A", "0911" + tag.substring(0, 6));
        CustomerDetailDto c2 = createCustomer(owner.getId(), shop.id(), "Khách B", "0912" + tag.substring(0, 6));
        CustomerPetDto pet1 = addPet(owner.getId(), shop.id(), c1.id(), "Milo");
        CustomerPetDto pet2 = addPet(owner.getId(), shop.id(), c2.id(), "Luna");

        CatalogItemDto bath = createService(owner.getId(), shop.id(), "C-BATH-" + tag, "Tắm", 60, "150000");
        EmployeeDetailDto emp = createEmployee(owner.getId(), shop.id(), "NV-" + tag, "Nhân viên A", null);

        LocalDate workDate = LocalDate.of(2026, 12, 20);
        WorkShiftDto morningShift = createShift(owner.getId(), shop.id(), "Ca sáng", LocalTime.of(8, 0), LocalTime.of(12, 0));
        assignShift(owner.getId(), shop.id(), morningShift.id(), emp.id(), workDate);

        LocalDateTime slotStart = LocalDateTime.of(workDate, LocalTime.of(9, 0));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger businessRuleCount = new AtomicInteger();
        List<Throwable> unexpectedErrors = new ArrayList<>();

        Callable<Void> task1 = () -> {
            readyLatch.countDown();
            startLatch.await(5, TimeUnit.SECONDS);
            try {
                AppointmentForm form = buildForm(c1.id(), pet1.id(), slotStart, List.of(bath.id()), emp.id());
                appointmentService.createAppointment(owner.getId(), shop.id(), form);
                successCount.incrementAndGet();
            } catch (BusinessRuleException ex) {
                businessRuleCount.incrementAndGet();
            } catch (Throwable t) {
                synchronized (unexpectedErrors) {
                    unexpectedErrors.add(t);
                }
            }
            return null;
        };

        Callable<Void> task2 = () -> {
            readyLatch.countDown();
            startLatch.await(5, TimeUnit.SECONDS);
            try {
                AppointmentForm form = buildForm(c2.id(), pet2.id(), slotStart.plusMinutes(30), List.of(bath.id()), emp.id());
                appointmentService.createAppointment(owner.getId(), shop.id(), form);
                successCount.incrementAndGet();
            } catch (BusinessRuleException ex) {
                businessRuleCount.incrementAndGet();
            } catch (Throwable t) {
                synchronized (unexpectedErrors) {
                    unexpectedErrors.add(t);
                }
            }
            return null;
        };

        try {
            Future<Void> f1 = pool.submit(task1);
            Future<Void> f2 = pool.submit(task2);
            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();
            f1.get(15, TimeUnit.SECONDS);
            f2.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(unexpectedErrors).isEmpty();
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(businessRuleCount.get()).isEqualTo(1);

        // Verify zero duplicate appointments and zero orphan staff assignments
        var shopAppointments = appointmentRepository.searchByOrganization(shop.id(), null, null, null, null);
        assertThat(shopAppointments).hasSize(1);
        var staffRows = appointmentStaffRepository.findAllByAppointmentIdWithDetails(shopAppointments.get(0).getId());
        assertThat(staffRows).hasSize(1);
        assertThat(staffRows.get(0).getEmployee().getId()).isEqualTo(emp.id());
        assertThat(staffRows.get(0).getStatus()).isEqualTo(AppointmentStaffStatus.ACTIVE);
    }

    @Test
    void concurrentBookingsForSamePetAllowOnlyOneSuccess() throws Exception {
        String tag = uniqueTag();
        User owner = createUser("conc-pet-owner-" + tag + "@test.local", "Chủ Shop Concurrency Pet");
        OrganizationSummaryDto shop = createShop(owner.getId(), "Shop Conc Pet " + tag);

        CustomerDetailDto customer = createCustomer(owner.getId(), shop.id(), "Khách Pet", "0913" + tag.substring(0, 6));
        CustomerPetDto pet = addPet(owner.getId(), shop.id(), customer.id(), "Corgi");
        CatalogItemDto bath = createService(owner.getId(), shop.id(), "P-BATH-" + tag, "Tắm", 60, "150000");

        LocalDateTime slotStart = LocalDateTime.of(2026, 12, 21, 10, 0);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch readyLatch = new CountDownLatch(2);
        CountDownLatch startLatch = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger businessRuleCount = new AtomicInteger();
        List<Throwable> unexpectedErrors = new ArrayList<>();

        Callable<Void> bookTask = () -> {
            readyLatch.countDown();
            startLatch.await(5, TimeUnit.SECONDS);
            try {
                AppointmentForm form = buildForm(customer.id(), pet.id(), slotStart, List.of(bath.id()), null);
                appointmentService.createAppointment(owner.getId(), shop.id(), form);
                successCount.incrementAndGet();
            } catch (BusinessRuleException ex) {
                businessRuleCount.incrementAndGet();
            } catch (Throwable t) {
                synchronized (unexpectedErrors) {
                    unexpectedErrors.add(t);
                }
            }
            return null;
        };

        try {
            Future<Void> f1 = pool.submit(bookTask);
            Future<Void> f2 = pool.submit(bookTask);
            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();
            f1.get(15, TimeUnit.SECONDS);
            f2.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(unexpectedErrors).isEmpty();
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(businessRuleCount.get()).isEqualTo(1);
        assertThat(appointmentRepository.searchByOrganization(shop.id(), null, null, null, null)).hasSize(1);
    }

    @Test
    void enforcesStaffValidationHistoryAvailabilityAndWorkAuthorization() {
        String tag = uniqueTag();
        User owner = createUser("staff-rules-owner-" + tag + "@test.local", "Chủ Shop Rules");
        User unassignedUser = createUser("staff-unassigned-" + tag + "@test.local", "Nhân viên chưa phân công");
        OrganizationSummaryDto shop = createShop(owner.getId(), "Shop Rules " + tag);

        CustomerDetailDto customer = createCustomer(owner.getId(), shop.id(), "Khách Rules", "0914" + tag.substring(0, 6));
        CustomerPetDto pet = addPet(owner.getId(), shop.id(), customer.id(), "Bông");
        CatalogItemDto groom = createService(owner.getId(), shop.id(), "R-GROOM-" + tag, "Cắt tỉa", 60, "250000");

        EmployeeDetailDto empReady1 = createEmployee(owner.getId(), shop.id(), "NV1-" + tag, "Nhân viên Sẵn Sàng 1", null);
        EmployeeDetailDto empReady2 = createEmployee(owner.getId(), shop.id(), "NV2-" + tag, "Nhân viên Sẵn Sàng 2", null);
        EmployeeDetailDto empNoShift = createEmployee(owner.getId(), shop.id(), "NV3-" + tag, "Nhân viên Không Ca", null);
        EmployeeDetailDto empOnLeave = createEmployee(owner.getId(), shop.id(), "NV4-" + tag, "Nhân viên Nghỉ Phép", null);
        employeeService.changeStatus(owner.getId(), shop.id(), empOnLeave.id(), EmploymentStatus.ON_LEAVE);
        EmployeeDetailDto empAbsent = createEmployee(owner.getId(), shop.id(), "NV5-" + tag, "Nhân viên Vắng Mặt", null);

        LocalDate workDate = LocalDate.of(2026, 12, 22);
        WorkShiftDto shift = createShift(owner.getId(), shop.id(), "Ca sáng", LocalTime.of(8, 0), LocalTime.of(12, 0));
        assignShift(owner.getId(), shop.id(), shift.id(), empReady1.id(), workDate);
        assignShift(owner.getId(), shop.id(), shift.id(), empReady2.id(), workDate);
        ShiftAssignmentDto absentShift = assignShift(owner.getId(), shop.id(), shift.id(), empAbsent.id(), workDate);
        shiftService.markAbsent(owner.getId(), shop.id(), absentShift.id(), "Vắng mặt test");

        LocalDateTime start = LocalDateTime.of(workDate, LocalTime.of(9, 0));
        AppointmentDetailDto appt = appointmentService.createAppointment(
                owner.getId(), shop.id(),
                buildForm(customer.id(), pet.id(), start, List.of(groom.id()), null)
        );

        // 1. Evaluate availability explains reasons for every unavailable staff
        List<EmployeeAvailabilityDto> avail = appointmentStaffService.evaluateStaffAvailability(
                owner.getId(), shop.id(), appt.startAt(), appt.endAt(), appt.id()
        );
        assertThat(avail).filteredOn(e -> e.employeeId().equals(empReady1.id())).first().satisfies(e -> {
            assertThat(e.available()).isTrue();
            assertThat(e.unavailableReason()).isNull();
        });
        assertThat(avail).filteredOn(e -> e.employeeId().equals(empNoShift.id())).first().satisfies(e -> {
            assertThat(e.available()).isFalse();
            assertThat(e.unavailableReason()).contains("ca làm");
        });
        assertThat(avail).filteredOn(e -> e.employeeId().equals(empOnLeave.id())).first().satisfies(e -> {
            assertThat(e.available()).isFalse();
            assertThat(e.unavailableReason()).contains("tạm nghỉ");
        });
        assertThat(avail).filteredOn(e -> e.employeeId().equals(empAbsent.id())).first().satisfies(e -> {
            assertThat(e.available()).isFalse();
            assertThat(e.unavailableReason()).contains("ca làm");
        });

        // 2. Rejects assigning staff without covering shift / on leave / absent
        assertThatThrownBy(() -> appointmentStaffService.assignStaff(
                owner.getId(), shop.id(), appt.id(), empNoShift.id(), StaffAssignmentRole.PRIMARY
        )).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> appointmentStaffService.assignStaff(
                owner.getId(), shop.id(), appt.id(), empOnLeave.id(), StaffAssignmentRole.PRIMARY
        )).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> appointmentStaffService.assignStaff(
                owner.getId(), shop.id(), appt.id(), empAbsent.id(), StaffAssignmentRole.PRIMARY
        )).isInstanceOf(BusinessRuleException.class);

        // 3. Assign multi-staff (PRIMARY + ASSISTANT)
        AppointmentStaffDto primary = appointmentStaffService.assignStaff(
                owner.getId(), shop.id(), appt.id(), empReady1.id(), StaffAssignmentRole.PRIMARY
        );
        AppointmentStaffDto assistant = appointmentStaffService.assignStaff(
                owner.getId(), shop.id(), appt.id(), empReady2.id(), StaffAssignmentRole.ASSISTANT
        );
        assertThat(primary.assignmentRole()).isEqualTo(StaffAssignmentRole.PRIMARY);
        assertThat(assistant.assignmentRole()).isEqualTo(StaffAssignmentRole.ASSISTANT);

        // 4. Unassign assistant and then reassign primary -> history preserved!
        appointmentStaffService.unassignStaff(owner.getId(), shop.id(), appt.id(), assistant.id());
        AppointmentStaffDto reassigned = appointmentStaffService.reassignStaff(
                owner.getId(), shop.id(), appt.id(), primary.id(), empReady2.id()
        );
        assertThat(reassigned.employeeId()).isEqualTo(empReady2.id());
        assertThat(reassigned.assignmentRole()).isEqualTo(StaffAssignmentRole.PRIMARY);
        assertThat(reassigned.status()).isEqualTo(AppointmentStaffStatus.ACTIVE);

        List<AppointmentStaffDto> allHistory = appointmentStaffService.listStaffAssignments(owner.getId(), shop.id(), appt.id());
        assertThat(allHistory).hasSize(3);
        assertThat(allHistory).filteredOn(AppointmentStaffDto::isActive).hasSize(1);
        assertThat(allHistory).filteredOn(a -> !a.isActive()).hasSize(2)
                .allSatisfy(h -> assertThat(h.unassignedAt()).isNotNull());

        // 5. Unassigned user is blocked from executing work on this appointment
        assertThatThrownBy(() -> appointmentStaffService.requireAssignedActiveEmployee(
                unassignedUser.getId(), shop.id(), appt.id()
        )).isInstanceOf(BusinessRuleException.class);
    }

    private AppointmentForm buildForm(Long customerId, Long petId, LocalDateTime startAt, List<Long> catalogIds, Long primaryEmployeeId) {
        AppointmentForm f = new AppointmentForm();
        f.setCustomerId(customerId);
        f.setPetId(petId);
        f.setStartAt(startAt);
        f.setCatalogIds(catalogIds);
        f.setPrimaryEmployeeId(primaryEmployeeId);
        return f;
    }

    private String uniqueTag() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        User saved = userRepository.save(u);
        createdUserIds.add(saved.getId());
        return saved;
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        OrganizationSummaryDto saved = organizationService.createOrganization(ownerId, req);
        createdOrgIds.add(saved.id());
        return saved;
    }

    private CustomerDetailDto createCustomer(Long userId, Long orgId, String name, String phone) {
        CustomerForm f = new CustomerForm();
        f.setFullName(name);
        f.setPhone(phone);
        return customerService.createCustomer(userId, orgId, f);
    }

    private CustomerPetDto addPet(Long userId, Long orgId, Long customerId, String name) {
        CustomerPetForm f = new CustomerPetForm();
        f.setName(name);
        f.setSpecies(PetSpecies.DOG);
        f.setBreed("Poodle");
        return customerService.addPetForCustomer(userId, orgId, customerId, f);
    }

    private CatalogItemDto createService(Long userId, Long orgId, String code, String name, int minutes, String price) {
        CatalogItemForm f = new CatalogItemForm();
        f.setCode(code);
        f.setName(name);
        f.setDefaultDurationMinutes(minutes);
        f.setBasePrice(new BigDecimal(price));
        return catalogService.createOrganizationCatalog(userId, orgId, f);
    }

    private EmployeeDetailDto createEmployee(Long userId, Long orgId, String code, String fullName, String email) {
        EmployeeForm f = new EmployeeForm();
        f.setEmployeeCode(code);
        f.setFullName(fullName);
        f.setEmail(email);
        f.setJobTitle("Nhân viên");
        return employeeService.createEmployee(userId, orgId, f);
    }

    private WorkShiftDto createShift(Long userId, Long orgId, String name, LocalTime start, LocalTime end) {
        WorkShiftForm f = new WorkShiftForm();
        f.setName(name);
        f.setStartTime(start);
        f.setEndTime(end);
        return shiftService.createShiftTemplate(userId, orgId, f);
    }

    private ShiftAssignmentDto assignShift(Long userId, Long orgId, Long shiftId, Long employeeId, LocalDate workDate) {
        ShiftAssignmentForm f = new ShiftAssignmentForm();
        f.setShiftId(shiftId);
        f.setEmployeeId(employeeId);
        f.setWorkDate(workDate);
        return shiftService.assignShift(userId, orgId, f);
    }
}
