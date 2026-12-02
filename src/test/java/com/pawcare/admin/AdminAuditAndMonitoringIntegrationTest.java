package com.pawcare.admin;

import com.pawcare.admin.dto.AdminAuditLogDto;
import com.pawcare.admin.entity.AdminAuditLog;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.repository.AdminAuditLogRepository;
import com.pawcare.admin.service.AdminAuditLogService;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminAuditAndMonitoringIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminAuditLogRepository auditLogRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User adminUser;
    private User normalUser;

    @BeforeEach
    void setUp() {
        adminUser = createUser("admin-audit@test.local", "Quản Trị Kiểm Toán", SystemRole.ADMIN, UserStatus.ACTIVE);
        normalUser = createUser("user-audit@test.local", "Người Dùng Kiểm Toán", SystemRole.USER, UserStatus.ACTIVE);
    }

    @Test
    @SuppressWarnings("unchecked")
    void adminActionsRecordAuditLogsAndSupportFilteringPaginationAndDetail() throws Exception {
        // 1. Lock user -> USER_LOCK SUCCESS
        mockMvc.perform(post("/admin/users/{id}/lock", normalUser.getId())
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        // 2. Unlock user -> USER_UNLOCK SUCCESS
        mockMvc.perform(post("/admin/users/{id}/unlock", normalUser.getId())
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        // 3. Promote user -> USER_ROLE_CHANGE SUCCESS
        mockMvc.perform(post("/admin/users/{id}/role", normalUser.getId())
                        .param("role", "ADMIN")
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        // 4. Self-lock attempt -> USER_LOCK FAILURE
        mockMvc.perform(post("/admin/users/{id}/lock", adminUser.getId())
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        List<AdminAuditLog> allLogs = auditLogRepository.findAll();
        assertThat(allLogs).hasSize(4);

        // Verify Actor & Target on recorded logs
        assertThat(allLogs).allSatisfy(log -> {
            assertThat(log.getActorId()).isEqualTo(adminUser.getId());
            assertThat(log.getActorEmail()).isEqualTo(adminUser.getEmail());
            assertThat(log.getTargetType()).isEqualTo("USER");
            assertThat(log.getCreatedAt()).isNotNull();
            assertThat(log.getDescription()).doesNotContain(normalUser.getPasswordHash());
        });

        // Filter by actor, action, result, and date range + pagination
        String today = LocalDate.now().toString();
        MvcResult filterResult = mockMvc.perform(get("/admin/audit-logs")
                        .param("actor", "admin-audit")
                        .param("action", "USER_LOCK")
                        .param("result", "FAILURE")
                        .param("fromDate", today)
                        .param("toDate", today)
                        .param("page", "0")
                        .param("size", "10")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/audit-logs"))
                .andReturn();

        Page<AdminAuditLogDto> filteredPage =
                (Page<AdminAuditLogDto>) filterResult.getModelAndView().getModel().get("logsPage");
        assertThat(filteredPage.getTotalElements()).isEqualTo(1L);
        assertThat(filteredPage.getContent().get(0).action()).isEqualTo(AuditAction.USER_LOCK);
        assertThat(filteredPage.getContent().get(0).result()).isEqualTo(AuditResult.FAILURE);
        assertThat(filteredPage.getContent().get(0).targetId()).isEqualTo(adminUser.getId());

        // Pagination (size=2 across 4 logs -> 2 pages)
        MvcResult pageResult = mockMvc.perform(get("/admin/audit-logs")
                        .param("page", "0")
                        .param("size", "2")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andReturn();

        Page<AdminAuditLogDto> paged =
                (Page<AdminAuditLogDto>) pageResult.getModelAndView().getModel().get("logsPage");
        assertThat(paged.getTotalElements()).isEqualTo(4L);
        assertThat(paged.getTotalPages()).isEqualTo(2);
        assertThat(paged.getContent()).hasSize(2);

        // Detail page works & nonexistent returns 404
        Long firstLogId = allLogs.get(0).getId();
        mockMvc.perform(get("/admin/audit-logs/{id}", firstLogId)
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/audit-log-detail"))
                .andExpect(content().string(containsString("admin-audit@test.local")));

        mockMvc.perform(get("/admin/audit-logs/{id}", 999999L)
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isNotFound());
    }

    @Test
    void sanitizeDescriptionRedactsSensitiveSecrets() {
        String raw = "Updated user passwordHash=$2a$10$7EqJtq98hPqEX7fNZaFWoOHi6M1yU2bA7pG8z9qR2vH5mN6cK1eW2 "
                + "JSESSIONID=ABC123XYZ api_key=secret-key jdbc:mysql://localhost:3306/pawcare_db Bearer eyJhbGciOiJIUzI1NiJ9.abc.def";
        String sanitized = AdminAuditLogService.sanitizeDescription(raw);

        assertThat(sanitized).doesNotContain("ABC123XYZ");
        assertThat(sanitized).doesNotContain("secret-key");
        assertThat(sanitized).doesNotContain("jdbc:mysql");
        assertThat(sanitized).doesNotContain("eyJhbGciOiJIUzI1NiJ9");
        assertThat(sanitized).doesNotContain("$2a$10$");
        assertThat(sanitized).contains("[REDACTED]");
    }

    @Test
    void adminCanAccessSystemMonitoringHtmlAndJsonWithoutLeakingCredentials() throws Exception {
        mockMvc.perform(get("/admin/monitoring")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/monitoring"))
                .andExpect(content().string(containsString("HOẠT ĐỘNG ỔN ĐỊNH (UP)")))
                .andExpect(content().string(containsString("ĐÃ KẾT NỐI")))
                .andExpect(content().string(not(containsString("jdbc:"))));

        mockMvc.perform(get("/admin/monitoring/health")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationStatus").value("UP"))
                .andExpect(jsonPath("$.databaseUp").value(true))
                .andExpect(jsonPath("$.applicationName").value("PawCare"))
                .andExpect(content().string(not(containsString("jdbc:"))));
    }

    @Test
    void normalUserCannotAccessAuditLogsOrMonitoringEndpoints() throws Exception {
        mockMvc.perform(get("/admin/audit-logs")
                        .with(user(new CustomUserDetails(normalUser))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/monitoring")
                        .with(user(new CustomUserDetails(normalUser))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/monitoring/health")
                        .with(user(new CustomUserDetails(normalUser))))
                .andExpect(status().isForbidden());
    }

    private User createUser(String email, String fullName, SystemRole role, UserStatus status) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(role);
        u.setStatus(status);
        return userRepository.save(u);
    }
}
