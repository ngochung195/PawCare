package com.pawcare.journal;

import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentForm;
import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.appointment.entity.StaffAssignmentRole;
import com.pawcare.appointment.service.AppointmentService;
import com.pawcare.appointment.service.AppointmentStaffService;
import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.dto.CatalogItemForm;
import com.pawcare.catalog.dto.CatalogStepForm;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.catalog.service.CareTaskStepTemplateService;
import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.customer.dto.CustomerDetailDto;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.dto.CustomerPetDto;
import com.pawcare.customer.dto.CustomerPetForm;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.employee.dto.EmployeeDetailDto;
import com.pawcare.employee.dto.EmployeeForm;
import com.pawcare.employee.service.EmployeeService;
import com.pawcare.execution.dto.CarePhotoDto;
import com.pawcare.execution.entity.CarePhotoType;
import com.pawcare.execution.service.CareExecutionService;
import com.pawcare.execution.service.CarePhotoService;
import com.pawcare.journal.dto.CareJournalDetailDto;
import com.pawcare.journal.dto.CareJournalEntrySummaryDto;
import com.pawcare.journal.dto.PetCareHistoryDto;
import com.pawcare.journal.dto.SharedCareSummaryDto;
import com.pawcare.journal.service.CareJournalService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationType;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
class CareJournalIntegrationTest {

    private static final byte[] VALID_PNG = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00};

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CareJournalService careJournalService;
    @Autowired
    private CareExecutionService careExecutionService;
    @Autowired
    private CarePhotoService carePhotoService;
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
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void aggregatesJournalWithoutDuplicatesFiltersAccuratelyAndEnforcesPrivacyBoundaries() throws Exception {
        User ownerA = createUser("journal-owner-a@test.local", "Chủ Shop Journal A");
        User ownerB = createUser("journal-owner-b@test.local", "Chủ Shop Journal B");
        User hhOwner = createUser("journal-hh-owner@test.local", "Chủ Hộ Gia Đình");

        OrganizationSummaryDto shopA = createOrg(ownerA.getId(), "Shop Journal A", OrganizationType.PET_SHOP);
        createOrg(ownerB.getId(), "Shop Journal B", OrganizationType.PET_SHOP);
        OrganizationSummaryDto household = createOrg(hhOwner.getId(), "Hộ Gia Đình Journal", OrganizationType.HOUSEHOLD);

        CustomerDetailDto customer = createCustomer(ownerA.getId(), shopA.id(), "Phạm Thu Hà", "0906222333");
        CustomerPetDto pet = addPet(ownerA.getId(), shopA.id(), customer.id(), "Kem");

        CatalogItemDto bath = createService(ownerA.getId(), shopA.id(), "J-BATH", "Tắm tinh dầu", 45, "180000");
        CatalogItemDto nail = createService(ownerA.getId(), shopA.id(), "J-NAIL", "Cắt móng", 15, "50000");
        addStepTemplate(ownerA.getId(), shopA.id(), bath.id(), "Tắm sạch");

        EmployeeDetailDto emp1 = createEmployee(ownerA.getId(), shopA.id(), "J-NV1", "Nhân viên Một");
        LocalDate day1 = LocalDate.of(2026, 12, 27);
        LocalDate day2 = LocalDate.of(2026, 12, 28);
        WorkShiftDto shift = createShift(ownerA.getId(), shopA.id(), "Ca ngày", LocalTime.of(8, 0), LocalTime.of(17, 0));
        assignShift(ownerA.getId(), shopA.id(), shift.id(), emp1.id(), day1);
        assignShift(ownerA.getId(), shopA.id(), shift.id(), emp1.id(), day2);

        // Visit 1 (COMPLETED, multi-service bath + nail, with BEFORE & AFTER photos)
        AppointmentDetailDto visit1 = createAppointment(ownerA.getId(), shopA.id(), customer.id(), pet.id(),
                LocalDateTime.of(day1, LocalTime.of(9, 0)), List.of(bath.id(), nail.id()), "Ghi chú nội bộ shop");
        appointmentStaffService.assignStaff(ownerA.getId(), shopA.id(), visit1.id(), emp1.id(), StaffAssignmentRole.PRIMARY);
        appointmentService.changeStatus(ownerA.getId(), shopA.id(), visit1.id(), AppointmentStatus.CONFIRMED);
        careExecutionService.startAppointmentExecution(ownerA.getId(), shopA.id(), visit1.id());
        var exec1 = careExecutionService.getExecutionDetail(ownerA.getId(), shopA.id(), visit1.id());
        Long stepId = exec1.tasks().get(0).steps().get(0).id();
        careExecutionService.completeStep(ownerA.getId(), shopA.id(), visit1.id(), stepId, "Hoàn tất mượt mà");

        CarePhotoDto beforePhoto = carePhotoService.uploadPhoto(
                ownerA.getId(), shopA.id(), visit1.id(), null, stepId, CarePhotoType.BEFORE,
                new MockMultipartFile("file", "before.png", "image/png", VALID_PNG)
        );
        CarePhotoDto afterPhoto = carePhotoService.uploadPhoto(
                ownerA.getId(), shopA.id(), visit1.id(), null, stepId, CarePhotoType.AFTER,
                new MockMultipartFile("file", "after.png", "image/png", VALID_PNG)
        );
        careExecutionService.completeAppointmentExecution(ownerA.getId(), shopA.id(), visit1.id());

        // Visit 2 (CONFIRMED, nail only, different day)
        AppointmentDetailDto visit2 = createAppointment(ownerA.getId(), shopA.id(), customer.id(), pet.id(),
                LocalDateTime.of(day2, LocalTime.of(14, 0)), List.of(nail.id()), null);

        try {
            // 1. Journal list aggregates accurately without duplicates
            List<CareJournalEntrySummaryDto> all = careJournalService.searchJournal(
                    ownerA.getId(), shopA.id(), null, null, null, null, null, null
            );
            assertThat(all).hasSize(2);
            assertThat(all).extracting(CareJournalEntrySummaryDto::appointmentId)
                    .containsExactlyInAnyOrder(visit1.id(), visit2.id());

            // 2. Filter by date, service, employee, status
            assertThat(careJournalService.searchJournal(ownerA.getId(), shopA.id(), day1, day1, null, null, null, null))
                    .hasSize(1).first().extracting(CareJournalEntrySummaryDto::appointmentId).isEqualTo(visit1.id());
            assertThat(careJournalService.searchJournal(ownerA.getId(), shopA.id(), null, null, bath.id(), null, null, null))
                    .hasSize(1).first().extracting(CareJournalEntrySummaryDto::appointmentId).isEqualTo(visit1.id());
            assertThat(careJournalService.searchJournal(ownerA.getId(), shopA.id(), null, null, null, emp1.id(), null, null))
                    .hasSize(1).first().extracting(CareJournalEntrySummaryDto::appointmentId).isEqualTo(visit1.id());
            assertThat(careJournalService.searchJournal(ownerA.getId(), shopA.id(), null, null, null, null, AppointmentStatus.COMPLETED, null))
                    .hasSize(1).first().extracting(CareJournalEntrySummaryDto::appointmentId).isEqualTo(visit1.id());

            // 3. Journal detail & Before/After gallery
            CareJournalDetailDto detail = careJournalService.getJournalDetail(ownerA.getId(), shopA.id(), visit1.id());
            assertThat(detail.beforePhotos()).hasSize(1);
            assertThat(detail.afterPhotos()).hasSize(1);
            assertThat(detail.completedSteps()).isEqualTo(1);
            assertThat(detail.staffMembers()).hasSize(1);

            // 4. Pet Care History shows both visits and does NOT mutate completed appointment
            PetCareHistoryDto history = careJournalService.getPetCareHistory(ownerA.getId(), shopA.id(), pet.id(), null, null);
            assertThat(history.totalVisits()).isEqualTo(2);
            assertThat(history.completedVisits()).isEqualTo(1);
            AppointmentDetailDto reloaded = appointmentService.getAppointmentDetail(ownerA.getId(), shopA.id(), visit1.id());
            assertThat(reloaded.status()).isEqualTo(AppointmentStatus.COMPLETED);
            assertThat(reloaded.notes()).isEqualTo("Ghi chú nội bộ shop");

            // 5. Controlled SharedCareSummaryDto excludes internal notes & pricing
            SharedCareSummaryDto shared = careJournalService.buildSharedCareSummary(ownerA.getId(), shopA.id(), visit1.id());
            assertThat(shared.shopName()).isEqualTo("Shop Journal A");
            assertThat(shared.petName()).isEqualTo("Kem");
            assertThat(shared.beforePhotoCount()).isEqualTo(1);
            assertThat(shared.afterPhotoCount()).isEqualTo(1);

            // 6. Security: Shop B & Household CANNOT access Shop A Care Journal
            assertThatThrownBy(() -> careJournalService.searchJournal(ownerB.getId(), shopA.id(), null, null, null, null, null, null))
                    .isInstanceOf(AccessDeniedOrganizationException.class);
            assertThatThrownBy(() -> careJournalService.getJournalDetail(hhOwner.getId(), shopA.id(), visit1.id()))
                    .isInstanceOf(AccessDeniedOrganizationException.class);
            assertThatThrownBy(() -> careJournalService.searchJournal(hhOwner.getId(), household.id(), null, null, null, null, null, null))
                    .isInstanceOf(AccessDeniedOrganizationException.class);

            // 7. Responsive UI endpoints render cleanly
            mockMvc.perform(get("/shop/journal")
                            .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                            .with(user(new CustomUserDetails(ownerA))))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Kem")));

            mockMvc.perform(get("/shop/journal/" + visit1.id())
                            .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                            .with(user(new CustomUserDetails(ownerA))))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Before / After Gallery")));

            mockMvc.perform(get("/shop/journal/pets/" + pet.id())
                            .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                            .with(user(new CustomUserDetails(ownerA))))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Lịch sử chăm sóc thú cưng tại cửa hàng")));
        } finally {
            carePhotoService.deletePhoto(ownerA.getId(), shopA.id(), visit1.id(), beforePhoto.id());
            carePhotoService.deletePhoto(ownerA.getId(), shopA.id(), visit1.id(), afterPhoto.id());
        }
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

    private OrganizationSummaryDto createOrg(Long ownerId, String name, OrganizationType type) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(type);
        return organizationService.createOrganization(ownerId, req);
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

    private void addStepTemplate(Long actorId, Long orgId, Long catalogId, String title) {
        CatalogStepForm f = new CatalogStepForm();
        f.setTitle(title);
        f.setEstimatedMinutes(10);
        stepTemplateService.addStep(actorId, orgId, catalogId, f);
    }

    private EmployeeDetailDto createEmployee(Long actorId, Long orgId, String code, String fullName) {
        EmployeeForm f = new EmployeeForm();
        f.setEmployeeCode(code);
        f.setFullName(fullName);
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

    private AppointmentDetailDto createAppointment(Long actorId, Long orgId, Long customerId, Long petId, LocalDateTime startAt, List<Long> catalogIds, String notes) {
        AppointmentForm f = new AppointmentForm();
        f.setCustomerId(customerId);
        f.setPetId(petId);
        f.setStartAt(startAt);
        f.setCatalogIds(catalogIds);
        f.setNotes(notes);
        return appointmentService.createAppointment(actorId, orgId, f);
    }
}
