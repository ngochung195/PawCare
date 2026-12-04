package com.pawcare.employee;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.employee.dto.EmployeeDetailDto;
import com.pawcare.employee.dto.EmployeeForm;
import com.pawcare.employee.dto.EmployeeSummaryDto;
import com.pawcare.employee.entity.EmploymentStatus;
import com.pawcare.employee.service.EmployeeService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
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

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class EmployeeManagementIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private OrganizationMemberRepository organizationMemberRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User shopAOwner;
    private User shopBOwner;
    private User staffUser;
    private User lockedUser;

    @BeforeEach
    void setUp() {
        shopAOwner = createUser("emp-owner-a@test.local", "Chủ Shop A", UserStatus.ACTIVE);
        shopBOwner = createUser("emp-owner-b@test.local", "Chủ Shop B", UserStatus.ACTIVE);
        staffUser = createUser("emp-staff@test.local", "Nhân Viên Đa Shop", UserStatus.ACTIVE);
        lockedUser = createUser("emp-locked@test.local", "Tài Khoản Bị Khóa", UserStatus.LOCKED);
    }

    @Test
    void supportsStandaloneEmployeeLinkingUserMultiShopAndUniqueEmployeeCode() {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Emp A");
        OrganizationSummaryDto shopB = createShop(shopBOwner.getId(), "Shop Emp B");
        organizationMemberService.addMember(shopA.id(), staffUser.getId(), OrganizationMemberRole.STAFF);

        // 1. Create employee WITHOUT User account
        EmployeeForm f1 = new EmployeeForm();
        f1.setEmployeeCode("nv-001");
        f1.setFullName("Lê Thảo Vy");
        f1.setPhone("0908111222");
        f1.setJobTitle("Chuyên viên Grooming");
        f1.setHiredAt(LocalDate.of(2026, 1, 10));
        EmployeeDetailDto standalone = employeeService.createEmployee(shopAOwner.getId(), shopA.id(), f1);

        assertThat(standalone.employeeCode()).isEqualTo("NV-001");
        assertThat(standalone.hasLinkedUser()).isFalse();
        assertThat(standalone.organizationMemberId()).isNull();
        assertThat(standalone.employmentStatus()).isEqualTo(EmploymentStatus.ACTIVE);

        // 2. Duplicate employeeCode in SAME Shop A -> rejected
        EmployeeForm fDup = new EmployeeForm();
        fDup.setEmployeeCode("NV-001");
        fDup.setFullName("Nhân Viên Trùng Mã");
        assertThatThrownBy(() -> employeeService.createEmployee(shopAOwner.getId(), shopA.id(), fDup))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đã tồn tại");

        // 3. Invalid/locked User link -> rejected
        assertThatThrownBy(() -> employeeService.linkUser(shopAOwner.getId(), shopA.id(), standalone.id(), lockedUser.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("không tồn tại hoặc đang bị khóa");

        // 4. Link valid active User (auto-attaches OrganizationMember in Shop A)
        EmployeeDetailDto linkedA = employeeService.linkUser(shopAOwner.getId(), shopA.id(), standalone.id(), staffUser.getId());
        assertThat(linkedA.hasLinkedUser()).isTrue();
        assertThat(linkedA.userId()).isEqualTo(staffUser.getId());
        assertThat(linkedA.organizationMemberId()).isNotNull();

        // 5. Same User can have another EmployeeProfile in DIFFERENT Shop B (even with same employeeCode!)
        EmployeeForm fShopB = new EmployeeForm();
        fShopB.setEmployeeCode("NV-001");
        fShopB.setFullName("Lê Thảo Vy (Chi nhánh B)");
        fShopB.setJobTitle("Cộng tác viên Spa");
        EmployeeDetailDto empB = employeeService.createEmployee(shopBOwner.getId(), shopB.id(), fShopB);
        EmployeeDetailDto linkedB = employeeService.linkUser(shopBOwner.getId(), shopB.id(), empB.id(), staffUser.getId());

        assertThat(linkedB.userId()).isEqualTo(staffUser.getId());
        assertThat(employeeService.listProfilesForUser(staffUser.getId())).hasSize(2);

        // Search & status change (ACTIVE -> ON_LEAVE -> ACTIVE)
        EmployeeDetailDto onLeave = employeeService.changeStatus(
                shopAOwner.getId(), shopA.id(), linkedA.id(), EmploymentStatus.ON_LEAVE
        );
        assertThat(onLeave.employmentStatus()).isEqualTo(EmploymentStatus.ON_LEAVE);
        assertThatThrownBy(() -> employeeService.requireEligibleForNewWork(shopA.id(), linkedA.id()))
                .isInstanceOf(BusinessRuleException.class);

        List<EmployeeSummaryDto> found = employeeService.searchEmployees(
                shopAOwner.getId(), shopA.id(), EmploymentStatus.ON_LEAVE, "Thảo Vy"
        );
        assertThat(found).hasSize(1);
    }

    @Test
    void resignationRevokesMembershipBlocksNewWorkAndPreservesHistory() {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Resign");
        organizationMemberService.addMember(shopA.id(), staffUser.getId(), OrganizationMemberRole.STAFF);

        EmployeeForm form = new EmployeeForm();
        form.setEmployeeCode("NV-010");
        form.setFullName("Trần Quốc Huy");
        form.setJobTitle("Nhân viên chăm sóc");
        EmployeeDetailDto emp = employeeService.createEmployee(shopAOwner.getId(), shopA.id(), form);
        employeeService.linkUser(shopAOwner.getId(), shopA.id(), emp.id(), staffUser.getId());

        // Mark resigned
        LocalDate resignDate = LocalDate.now();
        EmployeeDetailDto resigned = employeeService.markResigned(shopAOwner.getId(), shopA.id(), emp.id(), resignDate);
        assertThat(resigned.employmentStatus()).isEqualTo(EmploymentStatus.RESIGNED);
        assertThat(resigned.resignedAt()).isEqualTo(resignDate);
        assertThat(resigned.canAcceptNewWork()).isFalse();

        // Linked OrganizationMember is transitioned to LEFT (access revoked, record preserved)
        OrganizationMember member = organizationMemberRepository
                .findByOrganizationIdAndUserId(shopA.id(), staffUser.getId())
                .orElseThrow();
        assertThat(member.getStatus()).isEqualTo(MembershipStatus.LEFT);
        assertThat(member.getLeftAt()).isNotNull();

        // Resigned employee CANNOT receive new work and CANNOT be edited
        assertThatThrownBy(() -> employeeService.requireEligibleForNewWork(shopA.id(), emp.id()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đã nghỉ việc");
        assertThatThrownBy(() -> employeeService.updateEmployee(shopAOwner.getId(), shopA.id(), emp.id(), form))
                .isInstanceOf(BusinessRuleException.class);

        // Historical profile remains intact and searchable
        EmployeeDetailDto persisted = employeeService.getEmployeeDetail(shopAOwner.getId(), shopA.id(), emp.id());
        assertThat(persisted.employeeCode()).isEqualTo("NV-010");
    }

    @Test
    void enforcesCrossOrganizationIsolationAndControllerPermissions() throws Exception {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Emp Isol A");
        OrganizationSummaryDto shopB = createShop(shopBOwner.getId(), "Shop Emp Isol B");
        organizationMemberService.addMember(shopA.id(), staffUser.getId(), OrganizationMemberRole.STAFF);

        EmployeeForm form = new EmployeeForm();
        form.setEmployeeCode("NV-A1");
        form.setFullName("Nhân Sự Riêng Shop A");
        EmployeeDetailDto empA = employeeService.createEmployee(shopAOwner.getId(), shopA.id(), form);

        // Shop B owner CANNOT view or modify Shop A's employee
        assertThatThrownBy(() -> employeeService.getEmployeeDetail(shopBOwner.getId(), shopB.id(), empA.id()))
                .isInstanceOf(ResourceNotFoundException.class);
        mockMvc.perform(get("/shop/employees/" + empA.id())
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopB.id())
                        .with(user(new CustomUserDetails(shopBOwner))))
                .andExpect(status().isNotFound());

        // SHOP_STAFF (without EMPLOYEE_VIEW / EMPLOYEE_MANAGE) receives 403
        mockMvc.perform(get("/shop/employees")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(staffUser))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/shop/employees")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(staffUser)))
                        .param("employeeCode", "NV-HACK")
                        .param("fullName", "Hack"))
                .andExpect(status().isForbidden());

        // Shop A owner renders list & detail pages cleanly
        mockMvc.perform(get("/shop/employees")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(shopAOwner))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nhân Sự Riêng Shop A")));

        mockMvc.perform(get("/shop/employees/" + empA.id())
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(shopAOwner))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("NV-A1")));

        // Shop B owner CANNOT delete Shop A's employee; SHOP_STAFF gets 403; Shop A owner can delete cleanly
        assertThatThrownBy(() -> employeeService.deleteEmployee(shopBOwner.getId(), shopB.id(), empA.id()))
                .isInstanceOf(ResourceNotFoundException.class);
        mockMvc.perform(post("/shop/employees/" + empA.id() + "/delete")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(staffUser))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/shop/employees/" + empA.id() + "/delete")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(shopAOwner))))
                .andExpect(status().is3xxRedirection());
        assertThatThrownBy(() -> employeeService.getEmployeeDetail(shopAOwner.getId(), shopA.id(), empA.id()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }

    private User createUser(String email, String fullName, UserStatus status) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(SystemRole.USER);
        u.setStatus(status);
        return userRepository.save(u);
    }
}
