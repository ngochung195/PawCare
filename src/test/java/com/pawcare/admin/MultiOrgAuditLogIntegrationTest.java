package com.pawcare.admin;

import com.pawcare.admin.dto.AdminAuditLogDto;
import com.pawcare.admin.entity.AdminAuditLog;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.repository.AdminAuditLogRepository;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.employee.dto.EmployeeForm;
import com.pawcare.employee.service.EmployeeService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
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
import org.springframework.data.domain.Page;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MultiOrgAuditLogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminAuditLogRepository auditLogRepository;
    @Autowired
    private AdminAuditLogService auditLogService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private CustomerService customerService;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User systemAdmin;
    private User ownerA;
    private User managerA;
    private User staffA;
    private User ownerB;
    private OrganizationSummaryDto shopA;
    private OrganizationSummaryDto shopB;

    @BeforeEach
    void setUp() {
        systemAdmin = createUser("sysadmin-p23@test.local", "System Admin P23", SystemRole.ADMIN);
        ownerA = createUser("owner-a-p23@test.local", "Owner Shop A", SystemRole.USER);
        managerA = createUser("manager-a-p23@test.local", "Manager Shop A", SystemRole.USER);
        staffA = createUser("staff-a-p23@test.local", "Staff Shop A", SystemRole.USER);
        ownerB = createUser("owner-b-p23@test.local", "Owner Shop B", SystemRole.USER);

        CreateOrganizationRequest reqA = new CreateOrganizationRequest();
        reqA.setName("Audit Pet Shop A");
        reqA.setType(OrganizationType.PET_SHOP);
        shopA = organizationService.createOrganization(ownerA.getId(), reqA);
        organizationMemberService.addMember(shopA.id(), managerA.getId(), OrganizationMemberRole.MANAGER);
        organizationMemberService.addMember(shopA.id(), staffA.getId(), OrganizationMemberRole.STAFF);

        CreateOrganizationRequest reqB = new CreateOrganizationRequest();
        reqB.setName("Audit Pet Shop B");
        reqB.setType(OrganizationType.PET_SHOP);
        shopB = organizationService.createOrganization(ownerB.getId(), reqB);
    }

    @Test
    void multiOrgDomainActionsRecordLogsWithActorOrgAndSnapshots() {
        // 1. Organization updated & locked
        organizationService.updateOrganization(shopA.id(), ownerA.getId(), "Audit Pet Shop A Updated", "0909111222", null, null, null);
        organizationService.updateOrganizationStatus(shopA.id(), systemAdmin.getId(), OrganizationStatus.LOCKED, "Kiểm tra khóa");
        organizationService.updateOrganizationStatus(shopA.id(), systemAdmin.getId(), OrganizationStatus.ACTIVE, "Mở khóa lại");

        // 2. Customer created & updated
        CustomerForm cForm = new CustomerForm();
        cForm.setFullName("Nguyễn Văn Khách");
        cForm.setPhone("0908123456");
        var createdCustomer = customerService.createCustomer(ownerA.getId(), shopA.id(), cForm);
        cForm.setFullName("Nguyễn Văn Khách Updated");
        customerService.updateCustomer(managerA.getId(), shopA.id(), createdCustomer.id(), cForm);

        // 3. Employee created
        EmployeeForm eForm = new EmployeeForm();
        eForm.setEmployeeCode("NV-AUDIT-01");
        eForm.setFullName("Trần Nhân Viên");
        eForm.setJobTitle("Chuyên viên tắm sấy");
        eForm.setHiredAt(LocalDate.now());
        employeeService.createEmployee(ownerA.getId(), shopA.id(), eForm);

        Page<AdminAuditLogDto> logsA = auditLogService.searchOrganizationLogs(
                ownerA.getId(), shopA.id(), null, null, null, null, null, null, 0, 50
        );
        List<AuditAction> actions = logsA.getContent().stream().map(AdminAuditLogDto::action).toList();
        assertThat(actions).contains(
                AuditAction.ORGANIZATION_CREATED,
                AuditAction.ORGANIZATION_UPDATED,
                AuditAction.ORGANIZATION_LOCKED,
                AuditAction.CUSTOMER_CREATED,
                AuditAction.CUSTOMER_UPDATED,
                AuditAction.EMPLOYEE_CHANGED
        );

        AdminAuditLogDto customerUpdatedLog = logsA.getContent().stream()
                .filter(l -> l.action() == AuditAction.CUSTOMER_UPDATED)
                .findFirst()
                .orElseThrow();
        assertThat(customerUpdatedLog.organizationId()).isEqualTo(shopA.id());
        assertThat(customerUpdatedLog.actorId()).isEqualTo(managerA.getId());
        assertThat(customerUpdatedLog.actorEmail()).isEqualTo("manager-a-p23@test.local");
        assertThat(customerUpdatedLog.beforeSnapshot()).contains("Nguyễn Văn Khách");
        assertThat(customerUpdatedLog.afterSnapshot()).contains("Nguyễn Văn Khách Updated");
    }

    @Test
    void auditSanitizerNeverPersistsPasswordsTokensOrSecrets() {
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("name", "Safe Name");
        before.put("password", "PlainSecret123!");
        before.put("passwordHash", "$2a$10$abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGHIJKLMNOPQ");
        before.put("accessToken", "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9");
        before.put("apiSecret", "top-secret-key");

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("name", "Updated Name");
        after.put("note", "Bearer my.jwt.token.value");

        AdminAuditLog saved = auditLogService.recordEvent(
                shopA.id(),
                ownerA.getId(),
                AuditAction.ORGANIZATION_UPDATED,
                "ORGANIZATION",
                shopA.id(),
                AuditResult.SUCCESS,
                "Cập nhật cấu hình với token=abc12345 và $2a$10$abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGHIJKLMNOPQ",
                before,
                after
        );

        assertThat(saved.getDescription()).doesNotContain("abc12345");
        assertThat(saved.getDescription()).doesNotContain("$2a$10$");
        assertThat(saved.getBeforeSnapshot()).contains("Safe Name");
        assertThat(saved.getBeforeSnapshot()).doesNotContain("PlainSecret123!");
        assertThat(saved.getBeforeSnapshot()).doesNotContain("passwordHash");
        assertThat(saved.getBeforeSnapshot()).doesNotContain("accessToken");
        assertThat(saved.getBeforeSnapshot()).doesNotContain("top-secret-key");
        assertThat(saved.getAfterSnapshot()).doesNotContain("my.jwt.token.value");
        assertThat(saved.getAfterSnapshot()).contains("[REDACTED]");
    }

    @Test
    void crossOrganizationAndRoleAccessControlAreStrictlyEnforced() throws Exception {
        AdminAuditLog systemLog = auditLogService.record(
                systemAdmin.getId(), AuditAction.USER_LOCK, "USER", staffA.getId(),
                AuditResult.SUCCESS, "System-level lock event"
        );
        AdminAuditLog shopALog = auditLogService.recordEvent(
                shopA.id(), ownerA.getId(), AuditAction.APPOINTMENT_CREATED, "APPOINTMENT", 101L,
                AuditResult.SUCCESS, "Shop A appointment created", null, Map.of("status", "PENDING")
        );
        AdminAuditLog shopBLog = auditLogService.recordEvent(
                shopB.id(), ownerB.getId(), AuditAction.APPOINTMENT_CREATED, "APPOINTMENT", 202L,
                AuditResult.SUCCESS, "Shop B private appointment", null, Map.of("status", "PENDING")
        );

        // 1. Owner A can view Shop A logs, NEVER sees Shop B or System logs
        MockHttpSession ownerASession = sessionWithOrg(shopA.id());
        mockMvc.perform(get("/shop/audit-logs")
                        .session(ownerASession)
                        .with(user(new CustomUserDetails(ownerA))))
                .andExpect(status().isOk())
                .andExpect(view().name("shop/audit-logs"))
                .andExpect(content().string(containsString("Shop A appointment created")))
                .andExpect(content().string(not(containsString("Shop B private appointment"))))
                .andExpect(content().string(not(containsString("System-level lock event"))));

        // 2. Owner A cannot view Shop B log detail or System log detail by guessing ID
        assertThatThrownBy(() -> auditLogService.getOrganizationLogDetail(ownerA.getId(), shopA.id(), shopBLog.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> auditLogService.getOrganizationLogDetail(ownerA.getId(), shopA.id(), systemLog.getId()))
                .isInstanceOf(ResourceNotFoundException.class);

        // 3. Manager A (holds AUDIT_VIEW) can view Shop A log detail
        MockHttpSession managerASession = sessionWithOrg(shopA.id());
        mockMvc.perform(get("/shop/audit-logs/{id}", shopALog.getId())
                        .session(managerASession)
                        .with(user(new CustomUserDetails(managerA))))
                .andExpect(status().isOk())
                .andExpect(view().name("shop/audit-log-detail"))
                .andExpect(content().string(containsString("Shop A appointment created")));

        // 4. Staff A (does NOT hold AUDIT_VIEW) is denied
        assertThatThrownBy(() -> auditLogService.searchOrganizationLogs(
                staffA.getId(), shopA.id(), null, null, null, null, null, null, 0, 15))
                .isInstanceOf(AccessDeniedOrganizationException.class);

        MockHttpSession staffASession = sessionWithOrg(shopA.id());
        mockMvc.perform(get("/shop/audit-logs")
                        .session(staffASession)
                        .with(user(new CustomUserDetails(staffA))))
                .andExpect(status().isForbidden());

        // 5. System Admin can filter across all organizations and view both Shop A and Shop B
        mockMvc.perform(get("/admin/audit-logs")
                        .param("organizationId", String.valueOf(shopB.id()))
                        .with(user(new CustomUserDetails(systemAdmin))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/audit-logs"))
                .andExpect(content().string(containsString("Shop B private appointment")))
                .andExpect(content().string(not(containsString("Shop A appointment created"))));

        // 6. Immutability: no POST / PUT / DELETE allowed on audit logs
        mockMvc.perform(post("/shop/audit-logs/{id}", shopALog.getId())
                        .session(ownerASession)
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf()))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/shop/audit-logs/{id}", shopALog.getId())
                        .session(ownerASession)
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf()))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(put("/admin/audit-logs/{id}", shopALog.getId())
                        .with(user(new CustomUserDetails(systemAdmin)))
                        .with(csrf()))
                .andExpect(status().isMethodNotAllowed());
    }

    private MockHttpSession sessionWithOrg(Long orgId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(ActiveOrganizationResolver.SESSION_KEY, orgId);
        return session;
    }

    private User createUser(String email, String fullName, SystemRole role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.saveAndFlush(u);
    }
}
