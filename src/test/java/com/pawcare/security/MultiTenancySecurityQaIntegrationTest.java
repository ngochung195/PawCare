package com.pawcare.security;

import com.pawcare.appointment.dto.AppointmentForm;
import com.pawcare.appointment.service.AppointmentService;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.employee.dto.EmployeeForm;
import com.pawcare.employee.service.EmployeeService;
import com.pawcare.expense.service.ExpenseService;
import com.pawcare.health.service.HealthRecordService;
import com.pawcare.household.dto.HouseholdForm;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.pet.dto.PetForm;
import com.pawcare.pet.entity.OrganizationPetRelationType;
import com.pawcare.pet.entity.PetAccessScope;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.service.OrganizationPetLinkService;
import com.pawcare.pet.service.PetService;
import com.pawcare.rbac.entity.Permission;
import com.pawcare.rbac.entity.PermissionModuleGroup;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.repository.PermissionRepository;
import com.pawcare.rbac.service.PermissionCheckService;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.rbac.service.RbacRoleService;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Prompt 25 – Consolidated Multi-Tenancy Security & Concurrency QA Suite.
 * Verifies all 10 required multi-tenancy security scenarios explicitly.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MultiTenancySecurityQaIntegrationTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private OrganizationAccessGuard organizationAccessGuard;
    @Autowired
    private ActiveOrganizationResolver activeOrganizationResolver;
    @Autowired
    private PermissionCheckService permissionCheckService;
    @Autowired
    private PermissionRepository permissionRepository;
    @Autowired
    private RbacRoleService rbacRoleService;
    @Autowired
    private CustomerService customerService;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private AppointmentService appointmentService;
    @Autowired
    private CareTaskCatalogRepository catalogRepository;
    @Autowired
    private HouseholdService householdService;
    @Autowired
    private PetService petService;
    @Autowired
    private OrganizationPetLinkService organizationPetLinkService;
    @Autowired
    private HealthRecordService healthRecordService;
    @Autowired
    private ExpenseService expenseService;

    private User ownerA;
    private User staffA;
    private User ownerB;
    private User hhMember;
    private OrganizationSummaryDto shopA;
    private OrganizationSummaryDto shopB;

    @BeforeEach
    void setUp() {
        ownerA = createUser("qa25-owner-a@test.local", "Owner A");
        staffA = createUser("qa25-staff-a@test.local", "Staff A");
        ownerB = createUser("qa25-owner-b@test.local", "Owner B");
        hhMember = createUser("qa25-hh-member@test.local", "HH Member");

        shopA = createShop(ownerA, "QA25 Pet Shop A");
        organizationMemberService.addMember(shopA.id(), staffA.getId(), OrganizationMemberRole.STAFF);

        shopB = createShop(ownerB, "QA25 Pet Shop B");
    }

    // Scenario 1: User A truy cập Organization B
    @Test
    void scenario01_userACannotAccessOrganizationB() {
        assertThatThrownBy(() -> organizationAccessGuard.requireMembership(ownerA.getId(), shopB.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);
        assertThat(permissionCheckService.hasPermission(ownerA.getId(), shopB.id(), PermissionMatrix.ORG_VIEW))
                .isFalse();
    }

    // Scenario 2: Nhân viên Shop A xem Customer Shop B
    @Test
    void scenario02_staffShopACannotViewCustomerOfShopB() {
        CustomerForm formB = new CustomerForm();
        formB.setFullName("Khách Shop B");
        formB.setPhone("0912000111");
        var customerB = customerService.createCustomer(ownerB.getId(), shopB.id(), formB);

        // Staff A attempting to query Shop B directly -> denied
        assertThatThrownBy(() -> customerService.getCustomerDetail(staffA.getId(), shopB.id(), customerB.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);
        // Staff A guessing customerB.id inside Shop A context -> not found (IDOR prevented)
        assertThatThrownBy(() -> customerService.getCustomerDetail(staffA.getId(), shopA.id(), customerB.id()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // Scenario 3: Staff xem Appointment không được phân công
    @Test
    void scenario03_unassignedStaffCannotViewOrOperateUnassignedAppointment() {
        CareTaskCatalog serviceItem = createSystemCatalog("QA25-BATH", "Tắm QA25", 45);
        CustomerForm cf = new CustomerForm();
        cf.setFullName("Khách QA3");
        cf.setPhone("0912000222");
        var cust = customerService.createCustomer(ownerA.getId(), shopA.id(), cf);

        com.pawcare.customer.dto.CustomerPetForm pf = new com.pawcare.customer.dto.CustomerPetForm();
        pf.setName("Cún QA3");
        pf.setSpecies(PetSpecies.DOG);
        pf.setGender(PetGender.MALE);
        var pet = customerService.addPetForCustomer(ownerA.getId(), shopA.id(), cust.id(), pf);

        AppointmentForm af = new AppointmentForm();
        af.setCustomerId(cust.id());
        af.setPetId(pet.id());
        af.setStartAt(LocalDateTime.now().plusDays(2).withHour(10).withMinute(0).withSecond(0).withNano(0));
        af.setCatalogIds(List.of(serviceItem.getId()));
        var appt = appointmentService.createAppointment(ownerA.getId(), shopA.id(), af);

        // Staff A is NOT assigned -> cannot see it in searchAppointments and cannot open detail
        assertThat(appointmentService.searchAppointments(staffA.getId(), shopA.id(), null, null, null))
                .noneMatch(a -> a.id().equals(appt.id()));
        assertThatThrownBy(() -> appointmentService.getAppointmentDetail(staffA.getId(), shopA.id(), appt.id()))
                .isInstanceOf(BusinessRuleException.class);
    }

    // Scenario 4: Household Member thực hiện quyền Owner
    @Test
    void scenario04_householdMemberCannotPerformOwnerOnlyActions() {
        CreateOrganizationRequest hhReq = new CreateOrganizationRequest();
        hhReq.setName("QA25 Household");
        hhReq.setType(OrganizationType.HOUSEHOLD);
        var hhOrg = organizationService.createOrganization(ownerA.getId(), hhReq);
        organizationMemberService.addMember(hhOrg.id(), hhMember.getId(), OrganizationMemberRole.MEMBER);

        // Member cannot rename/update household (Owner-only)
        HouseholdForm updateForm = new HouseholdForm();
        updateForm.setName("Hacked Name");
        assertThatThrownBy(() -> householdService.updateHousehold(hhMember.getId(), hhOrg.householdId(), updateForm))
                .isInstanceOf(AccessDeniedHouseholdException.class);
    }

    // Scenario 5: Organization Owner tự cấp SYSTEM_ADMIN / SYSTEM permission
    @Test
    void scenario05_organizationOwnerCannotGrantSystemPermissionsOrRoles() {
        permissionRepository.findByCodeIgnoreCase(PermissionMatrix.SYSTEM_ROLE_MANAGE).orElseGet(() -> {
            Permission p = new Permission();
            p.setCode(PermissionMatrix.SYSTEM_ROLE_MANAGE);
            p.setName("Quản lý vai trò hệ thống");
            p.setModuleGroup(PermissionModuleGroup.ROLE);
            p.setScope(RoleScope.SYSTEM);
            return permissionRepository.saveAndFlush(p);
        });

        assertThatThrownBy(() -> rbacRoleService.createOrganizationCustomRole(
                shopA.id(), "FAKE_SYSADMIN", "Fake Admin", "Escalation attempt",
                List.of(PermissionMatrix.SYSTEM_ROLE_MANAGE)))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(permissionCheckService.hasPermission(ownerA.getId(), shopA.id(), PermissionMatrix.SYSTEM_ROLE_MANAGE))
                .isFalse();
        assertThat(permissionCheckService.hasPermission(ownerA.getId(), shopA.id(), "SYSTEM_ADMIN"))
                .isFalse();
    }

    // Scenario 6: Employee RESIGNED vẫn truy cập Shop
    @Test
    void scenario06_resignedEmployeeLosesWorkspaceAccessImmediately() {
        EmployeeForm ef = new EmployeeForm();
        ef.setEmployeeCode("NV-QA25-RESIGN");
        ef.setFullName("Nhân Viên Sắp Nghỉ");
        ef.setJobTitle("Nhân viên chăm sóc");
        ef.setHiredAt(LocalDate.now().minusMonths(2));
        var emp = employeeService.createEmployee(ownerA.getId(), shopA.id(), ef);
        employeeService.linkUser(ownerA.getId(), shopA.id(), emp.id(), staffA.getId());

        // Before resigning: Staff A has CUSTOMER_VIEW
        assertThat(permissionCheckService.hasPermission(staffA.getId(), shopA.id(), PermissionMatrix.CUSTOMER_VIEW))
                .isTrue();

        // Mark RESIGNED -> immediately revokes workspace membership & permissions
        employeeService.markResigned(ownerA.getId(), shopA.id(), emp.id(), LocalDate.now());

        assertThat(permissionCheckService.hasPermission(staffA.getId(), shopA.id(), PermissionMatrix.CUSTOMER_VIEW))
                .isFalse();
        assertThatThrownBy(() -> customerService.searchCustomers(staffA.getId(), shopA.id(), null, null))
                .isInstanceOf(AccessDeniedOrganizationException.class);
    }

    // Scenario 7: Customer không có User
    @Test
    void scenario07_customerWithoutUserWorksWithoutUnauthorizedAutoLinking() {
        // Even if email matches an existing User (ownerB), Customer must NOT auto-link user_id
        CustomerForm cf = new CustomerForm();
        cf.setFullName("Khách Vãng Lai");
        cf.setPhone("0912000777");
        cf.setEmail(ownerB.getEmail());
        var created = customerService.createCustomer(ownerA.getId(), shopA.id(), cf);

        assertThat(created.linkedUserId()).isNull();
        assertThat(customerService.getCustomerDetail(ownerA.getId(), shopA.id(), created.id()).fullName())
                .isEqualTo("Khách Vãng Lai");
    }

    // Scenario 8: Chuyển Workspace không bị rò rỉ Context
    @Test
    void scenario08_tamperedWorkspaceSessionDoesNotLeakCrossOrganizationContext() {
        MockHttpSession session = new MockHttpSession();
        // Owner A legitimately in Shop A
        session.setAttribute(ActiveOrganizationResolver.SESSION_KEY, shopA.id());
        Optional<OrganizationContext> ctxA = activeOrganizationResolver.resolve(ownerA.getId(), session);
        assertThat(ctxA).isPresent();
        assertThat(ctxA.get().organizationId()).isEqualTo(shopA.id());

        // Tamper session hint to Shop B (which Owner A does NOT belong to)
        session.setAttribute(ActiveOrganizationResolver.SESSION_KEY, shopB.id());
        Optional<OrganizationContext> resolvedAfterTamper = activeOrganizationResolver.resolve(ownerA.getId(), session);
        // Must NEVER resolve to Shop B
        assertThat(resolvedAfterTamper).isPresent();
        assertThat(resolvedAfterTamper.get().organizationId()).isNotEqualTo(shopB.id());
    }

    // Scenario 9: Pet Household dùng dịch vụ Shop nhưng Shop không xem được dữ liệu riêng tư Household
    @Test
    void scenario09_shopServicingHouseholdPetCannotAccessPrivateHouseholdRecords() {
        CreateOrganizationRequest hhReq = new CreateOrganizationRequest();
        hhReq.setName("QA25 Private Home");
        hhReq.setType(OrganizationType.HOUSEHOLD);
        var hhOrg = organizationService.createOrganization(ownerB.getId(), hhReq);

        PetForm petForm = new PetForm();
        petForm.setName("Mèo Riêng Tư");
        petForm.setSpecies(PetSpecies.CAT);
        petForm.setGender(PetGender.FEMALE);
        var hhPet = petService.createPet(ownerB.getId(), hhOrg.householdId(), petForm);

        // Link Household Pet to Shop A for grooming service (SERVICE_BASIC)
        var basicProfile = organizationPetLinkService.linkExistingPetToShop(
                ownerA.getId(), shopA.id(), hhPet.id(), null, "Chỉ tắm sấy"
        );
        assertThat(basicProfile.name()).isEqualTo("Mèo Riêng Tư");

        // Shop A Owner can see basic grooming profile, but CANNOT access Household's private Pet detail or Expenses!
        assertThatThrownBy(() -> petService.getPetDetail(ownerA.getId(), hhPet.id()))
                .isInstanceOf(AccessDeniedHouseholdException.class);
        assertThatThrownBy(() -> expenseService.getMonthlyStatistics(ownerA.getId(), hhOrg.householdId(), 2026, 12))
                .isInstanceOf(AccessDeniedHouseholdException.class);
    }

    // Scenario 10: Đặt trùng lịch hẹn cùng Pet cùng khung giờ bị chặn an toàn
    @Test
    void scenario10_overlappingAppointmentBookingForSamePetIsRejected() {
        CareTaskCatalog serviceItem = createSystemCatalog("QA25-GROOM", "Cắt tỉa QA25", 60);
        CustomerForm cf = new CustomerForm();
        cf.setFullName("Khách QA10");
        cf.setPhone("0912000999");
        var cust = customerService.createCustomer(ownerA.getId(), shopA.id(), cf);

        com.pawcare.customer.dto.CustomerPetForm pf = new com.pawcare.customer.dto.CustomerPetForm();
        pf.setName("Cún QA10");
        pf.setSpecies(PetSpecies.DOG);
        pf.setGender(PetGender.FEMALE);
        var pet = customerService.addPetForCustomer(ownerA.getId(), shopA.id(), cust.id(), pf);

        LocalDateTime slotStart = LocalDateTime.now().plusDays(3).withHour(14).withMinute(0).withSecond(0).withNano(0);
        AppointmentForm af1 = new AppointmentForm();
        af1.setCustomerId(cust.id());
        af1.setPetId(pet.id());
        af1.setStartAt(slotStart);
        af1.setCatalogIds(List.of(serviceItem.getId()));
        appointmentService.createAppointment(ownerA.getId(), shopA.id(), af1);

        // Second overlapping booking (14:30 - 15:30 overlaps 14:00 - 15:00) must fail
        AppointmentForm af2 = new AppointmentForm();
        af2.setCustomerId(cust.id());
        af2.setPetId(pet.id());
        af2.setStartAt(slotStart.plusMinutes(30));
        af2.setCatalogIds(List.of(serviceItem.getId()));
        assertThatThrownBy(() -> appointmentService.createAppointment(ownerA.getId(), shopA.id(), af2))
                .isInstanceOf(BusinessRuleException.class);
    }

    private OrganizationSummaryDto createShop(User owner, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(owner.getId(), req);
    }

    private CareTaskCatalog createSystemCatalog(String code, String name, int durationMinutes) {
        CareTaskCatalog c = new CareTaskCatalog();
        c.setOrganization(null);
        c.setCode(code);
        c.setName(name);
        c.setDefaultDurationMinutes(durationMinutes);
        c.setBasePrice(new BigDecimal("150000"));
        c.setAudienceScope(CatalogAudienceScope.PET_SHOP);
        c.setStatus(CatalogItemStatus.ACTIVE);
        return catalogRepository.saveAndFlush(c);
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.saveAndFlush(u);
    }
}
