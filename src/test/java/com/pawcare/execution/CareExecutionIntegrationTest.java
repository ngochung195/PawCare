package com.pawcare.execution;

import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentForm;
import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.appointment.entity.StaffAssignmentRole;
import com.pawcare.appointment.service.AppointmentService;
import com.pawcare.appointment.service.AppointmentStaffService;
import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.dto.CatalogItemForm;
import com.pawcare.catalog.dto.CatalogStepDto;
import com.pawcare.catalog.dto.CatalogStepForm;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.catalog.service.CareTaskStepTemplateService;
import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.customer.dto.CustomerDetailDto;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.dto.CustomerPetDto;
import com.pawcare.customer.dto.CustomerPetForm;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.employee.dto.EmployeeDetailDto;
import com.pawcare.employee.dto.EmployeeForm;
import com.pawcare.employee.service.EmployeeService;
import com.pawcare.execution.dto.AdHocStepForm;
import com.pawcare.execution.dto.AppointmentExecutionDto;
import com.pawcare.execution.dto.CareStepInstanceDto;
import com.pawcare.execution.entity.CareStepStatus;
import com.pawcare.execution.service.CareExecutionService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.shift.dto.ShiftAssignmentForm;
import com.pawcare.shift.dto.WorkShiftDto;
import com.pawcare.shift.dto.WorkShiftForm;
import com.pawcare.shift.service.ShiftService;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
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
class CareExecutionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CareExecutionService careExecutionService;
    @Autowired
    private AppointmentService appointmentService;
    @Autowired
    private AppointmentStaffService appointmentStaffService;
    @Autowired
    private CareTaskCatalogService catalogService;
    @Autowired
    private CareTaskStepTemplateService stepTemplateService;
    @Autowired
    private CustomerService customerService;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private ShiftService shiftService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private OrganizationMemberRepository memberRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void snapshotsStepsExecutesWorkflowEnforcesRequiredStepsAndBlocksUnauthorizedActors() throws Exception {
        User ownerA = createUser("exec-owner-a@test.local", "Chủ Shop A");
        User staffAssigned = createUser("exec-staff-1@test.local", "Nhân viên Được Giao");
        User staffUnassigned = createUser("exec-staff-2@test.local", "Nhân viên Không Được Giao");
        User ownerB = createUser("exec-owner-b@test.local", "Chủ Shop B");

        OrganizationSummaryDto shopA = createShop(ownerA.getId(), "Shop Exec A");
        createShop(ownerB.getId(), "Shop Exec B");

        addShopStaffMember(shopA.id(), staffAssigned);
        addShopStaffMember(shopA.id(), staffUnassigned);

        EmployeeDetailDto empAssigned = createEmployee(ownerA.getId(), shopA.id(), "EX-01", "Nhân viên Được Giao", staffAssigned.getEmail());
        employeeService.linkUser(ownerA.getId(), shopA.id(), empAssigned.id(), staffAssigned.getId());
        EmployeeDetailDto empUnassigned = createEmployee(ownerA.getId(), shopA.id(), "EX-02", "Nhân viên Không Được Giao", staffUnassigned.getEmail());
        employeeService.linkUser(ownerA.getId(), shopA.id(), empUnassigned.id(), staffUnassigned.getId());

        LocalDate workDate = LocalDate.of(2026, 12, 25);
        WorkShiftDto shift = createShift(ownerA.getId(), shopA.id(), "Ca sáng", LocalTime.of(8, 0), LocalTime.of(12, 0));
        assignShift(ownerA.getId(), shopA.id(), shift.id(), empAssigned.id(), workDate);

        CustomerDetailDto customer = createCustomer(ownerA.getId(), shopA.id(), "Nguyễn Minh Anh", "0908111222");
        CustomerPetDto pet = addPet(ownerA.getId(), shopA.id(), customer.id(), "Bơ");

        CatalogItemDto bath = createService(ownerA.getId(), shopA.id(), "EX-BATH", "Tắm chăm sóc", 45, "180000");
        CatalogStepDto tpl1 = addStepTemplate(ownerA.getId(), shopA.id(), bath.id(), "Kiểm tra da lông", "Kiểm tra kỹ vùng tai", 5, false);
        addStepTemplate(ownerA.getId(), shopA.id(), bath.id(), "Tắm và xả sạch", "Dùng dầu gội dịu nhẹ", 25, true);

        // 1. Create appointment -> automatically snapshots step templates into care_step_instances
        AppointmentForm form = new AppointmentForm();
        form.setCustomerId(customer.id());
        form.setPetId(pet.id());
        form.setStartAt(LocalDateTime.of(workDate, LocalTime.of(9, 0)));
        form.setCatalogIds(List.of(bath.id()));
        AppointmentDetailDto appt = appointmentService.createAppointment(ownerA.getId(), shopA.id(), form);
        appointmentStaffService.assignStaff(ownerA.getId(), shopA.id(), appt.id(), empAssigned.id(), StaffAssignmentRole.PRIMARY);

        // 2. Mutate original step template -> existing snapshot MUST NOT change!
        CatalogStepForm editedTpl = new CatalogStepForm();
        editedTpl.setTitle("Tên template đã bị sửa");
        editedTpl.setInstructions("Hướng dẫn mới");
        editedTpl.setEstimatedMinutes(99);
        editedTpl.setRequirePhoto(true);
        stepTemplateService.updateStep(ownerA.getId(), shopA.id(), bath.id(), tpl1.id(), editedTpl);

        AppointmentExecutionDto exec = careExecutionService.getExecutionDetail(staffAssigned.getId(), shopA.id(), appt.id());
        assertThat(exec.totalSteps()).isEqualTo(2);
        assertThat(exec.tasks().get(0).steps().get(0).titleSnapshot()).isEqualTo("Kiểm tra da lông");
        assertThat(exec.tasks().get(0).steps().get(1).requirePhotoSnapshot()).isTrue();

        Long taskId = exec.tasks().get(0).taskId();
        Long step1Id = exec.tasks().get(0).steps().get(0).id();
        Long step2Id = exec.tasks().get(0).steps().get(1).id();

        // 3. Security: unassigned staff & Shop B owner cannot view or operate
        assertThatThrownBy(() -> careExecutionService.getExecutionDetail(staffUnassigned.getId(), shopA.id(), appt.id()))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> careExecutionService.startAppointmentExecution(ownerB.getId(), shopA.id(), appt.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);

        // 4. Confirm -> Start execution (by assigned staff)
        appointmentService.changeStatus(ownerA.getId(), shopA.id(), appt.id(), AppointmentStatus.CONFIRMED);
        assertThatThrownBy(() -> careExecutionService.startAppointmentExecution(staffUnassigned.getId(), shopA.id(), appt.id()))
                .isInstanceOf(BusinessRuleException.class);

        careExecutionService.startAppointmentExecution(staffAssigned.getId(), shopA.id(), appt.id());

        // 5. Execute step 1 (start -> complete with note)
        CareStepInstanceDto started = careExecutionService.startStep(staffAssigned.getId(), shopA.id(), appt.id(), step1Id);
        assertThat(started.status()).isEqualTo(CareStepStatus.IN_PROGRESS);
        assertThat(started.performedByUserId()).isEqualTo(staffAssigned.getId());
        assertThat(started.performedAt()).isNotNull();

        CareStepInstanceDto completed1 = careExecutionService.completeStep(
                staffAssigned.getId(), shopA.id(), appt.id(), step1Id, "Da khỏe, không ve rận"
        );
        assertThat(completed1.status()).isEqualTo(CareStepStatus.COMPLETED);
        assertThat(completed1.notes()).isEqualTo("Da khỏe, không ve rận");

        // 6. Add ad-hoc step (non-required)
        AdHocStepForm adHocForm = new AdHocStepForm();
        adHocForm.setTitle("Chải gỡ rối phần đuôi");
        adHocForm.setNotes("Phát sinh thêm 5 phút");
        CareStepInstanceDto adHoc = careExecutionService.addAdHocStep(staffAssigned.getId(), shopA.id(), appt.id(), taskId, adHocForm);
        assertThat(adHoc.adHoc()).isTrue();
        assertThat(adHoc.required()).isFalse();
        assertThat(adHoc.stepOrder()).isEqualTo(3);

        // 7. Regular staff CANNOT skip a required step; CANNOT complete appointment while required step 2 is pending
        assertThatThrownBy(() -> careExecutionService.skipStep(
                staffAssigned.getId(), shopA.id(), appt.id(), step2Id, "Muốn bỏ qua"
        )).isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(() -> careExecutionService.completeAppointmentExecution(
                staffAssigned.getId(), shopA.id(), appt.id()
        )).isInstanceOf(BusinessRuleException.class);

        assertThatThrownBy(() -> appointmentService.changeStatus(
                ownerA.getId(), shopA.id(), appt.id(), AppointmentStatus.COMPLETED
        )).isInstanceOf(BusinessRuleException.class);

        // 8. Owner (with APPOINTMENT_MANAGE) CAN skip required step 2 with a reason -> then appointment can be COMPLETED
        CareStepInstanceDto skipped2 = careExecutionService.skipStep(
                ownerA.getId(), shopA.id(), appt.id(), step2Id, "Khách yêu cầu không tắm do bé vừa tiêm phòng"
        );
        assertThat(skipped2.status()).isEqualTo(CareStepStatus.SKIPPED);
        assertThat(skipped2.performedByUserId()).isEqualTo(ownerA.getId());

        AppointmentDetailDto done = careExecutionService.completeAppointmentExecution(staffAssigned.getId(), shopA.id(), appt.id());
        assertThat(done.status()).isEqualTo(AppointmentStatus.COMPLETED);

        // 9. History protection: cannot mutate notes/steps after appointment is COMPLETED
        assertThatThrownBy(() -> careExecutionService.updateStepNotes(
                staffAssigned.getId(), shopA.id(), appt.id(), step1Id, "Cố sửa lịch sử"
        )).isInstanceOf(BusinessRuleException.class);

        // 10. Mobile UI endpoints render cleanly
        mockMvc.perform(get("/shop/execution")
                        .param("date", workDate.toString())
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(staffAssigned))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bơ")));

        mockMvc.perform(get("/shop/execution/" + appt.id())
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(staffAssigned))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Chải gỡ rối phần đuôi")));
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

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }

    private void addShopStaffMember(Long orgId, User user) {
        OrganizationMember m = new OrganizationMember();
        m.setOrganization(organizationRepository.findById(orgId).orElseThrow());
        m.setUser(user);
        m.setMemberRole(OrganizationMemberRole.STAFF);
        m.setStatus(MembershipStatus.ACTIVE);
        m.setJoinedAt(Instant.now());
        memberRepository.saveAndFlush(m);
    }

    private EmployeeDetailDto createEmployee(Long actorId, Long orgId, String code, String fullName, String email) {
        EmployeeForm f = new EmployeeForm();
        f.setEmployeeCode(code);
        f.setFullName(fullName);
        f.setEmail(email);
        f.setJobTitle("Nhân viên");
        return employeeService.createEmployee(actorId, orgId, f);
    }

    private WorkShiftDto createShift(Long actorId, Long orgId, String name, LocalTime start, LocalTime end) {
        WorkShiftForm f = new WorkShiftForm();
        f.setName(name);
        f.setStartTime(start);
        f.setEndTime(end);
        return shiftService.createShiftTemplate(actorId, orgId, f);
    }

    private void assignShift(Long actorId, Long orgId, Long shiftId, Long employeeId, LocalDate workDate) {
        ShiftAssignmentForm f = new ShiftAssignmentForm();
        f.setShiftId(shiftId);
        f.setEmployeeId(employeeId);
        f.setWorkDate(workDate);
        shiftService.assignShift(actorId, orgId, f);
    }

    private CustomerDetailDto createCustomer(Long actorId, Long orgId, String name, String phone) {
        CustomerForm f = new CustomerForm();
        f.setFullName(name);
        f.setPhone(phone);
        return customerService.createCustomer(actorId, orgId, f);
    }

    private CustomerPetDto addPet(Long actorId, Long orgId, Long customerId, String name) {
        CustomerPetForm f = new CustomerPetForm();
        f.setName(name);
        f.setSpecies(PetSpecies.DOG);
        f.setBreed("Poodle");
        return customerService.addPetForCustomer(actorId, orgId, customerId, f);
    }

    private CatalogItemDto createService(Long actorId, Long orgId, String code, String name, int minutes, String price) {
        CatalogItemForm f = new CatalogItemForm();
        f.setCode(code);
        f.setName(name);
        f.setDefaultDurationMinutes(minutes);
        f.setBasePrice(new BigDecimal(price));
        return catalogService.createOrganizationCatalog(actorId, orgId, f);
    }

    private CatalogStepDto addStepTemplate(Long actorId, Long orgId, Long catalogId, String title, String instructions, int mins, boolean requirePhoto) {
        CatalogStepForm f = new CatalogStepForm();
        f.setTitle(title);
        f.setInstructions(instructions);
        f.setEstimatedMinutes(mins);
        f.setRequirePhoto(requirePhoto);
        return stepTemplateService.addStep(actorId, orgId, catalogId, f);
    }
}
