package com.pawcare.organization;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.repository.AdminAuditLogRepository;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrgInviteCodeViewDto;
import com.pawcare.organization.dto.OrgJoinRequestViewDto;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.InviteCodeStatus;
import com.pawcare.organization.entity.JoinRequestStatus;
import com.pawcare.organization.entity.OrgInviteCode;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrgInviteCodeRepository;
import com.pawcare.organization.repository.OrgJoinRequestRepository;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.organization.service.OrgInviteCodeService;
import com.pawcare.organization.service.OrgJoinRequestService;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import com.pawcare.rbac.repository.OrganizationMemberRoleRepository;
import com.pawcare.rbac.repository.RoleRepository;
import com.pawcare.rbac.service.PermissionCheckService;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrgJoinRequestIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private OrgJoinRequestService joinRequestService;
    @Autowired
    private OrgInviteCodeService inviteCodeService;
    @Autowired
    private OrgInviteCodeRepository inviteCodeRepository;
    @Autowired
    private OrgJoinRequestRepository joinRequestRepository;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private OrganizationMemberRepository organizationMemberRepository;
    @Autowired
    private OrganizationMemberRoleRepository memberRoleRepository;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private PermissionCheckService permissionCheckService;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AdminAuditLogRepository auditLogRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void v14MigrationEnforcesUniquePendingGuardAndAllowsReRequestAfterReject() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:v14_join_req_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa",
                ""
        );
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        jdbc.execute("CREATE TABLE users (id BIGINT AUTO_INCREMENT PRIMARY KEY, email VARCHAR(150) NOT NULL UNIQUE)");
        jdbc.execute("CREATE TABLE organizations (id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(50) NOT NULL UNIQUE)");
        jdbc.execute("CREATE TABLE org_invite_codes (id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(20) NOT NULL UNIQUE)");

        String v14Sql = new ClassPathResource("db/migration/V14__create_org_join_requests.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (String stmt : v14Sql.split(";")) {
            String trimmed = stmt.trim();
            if (!trimmed.isEmpty()) {
                jdbc.execute(trimmed);
            }
        }

        jdbc.update("INSERT INTO users (id, email) VALUES (1, 'applicant@test.local')");
        jdbc.update("INSERT INTO organizations (id, code) VALUES (10, 'PS-000001')");
        jdbc.update("INSERT INTO org_invite_codes (id, code) VALUES (100, 'ABCD2345EF')");

        // First PENDING request succeeds
        jdbc.update("""
                INSERT INTO org_join_requests (organization_id, invite_code_id, user_id, status, message)
                VALUES (10, 100, 1, 'PENDING', 'Xin tham gia')
                """);

        // Second PENDING request for same (org, user) MUST fail UNIQUE constraint
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO org_join_requests (organization_id, invite_code_id, user_id, status, message)
                VALUES (10, 100, 1, 'PENDING', 'Trùng yêu cầu')
                """)).isInstanceOf(Exception.class);

        // After rejecting the first request, user can submit a new PENDING request cleanly
        jdbc.update("UPDATE org_join_requests SET status = 'REJECTED' WHERE organization_id = 10 AND user_id = 1");
        jdbc.update("""
                INSERT INTO org_join_requests (organization_id, invite_code_id, user_id, status, message)
                VALUES (10, 100, 1, 'PENDING', 'Gửi lại sau khi bị từ chối')
                """);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM org_join_requests", Long.class)).isEqualTo(2L);
    }

    @Test
    @Transactional
    void submitJoinRequestValidatesCodeNoAutoMembershipAndBlocksInvalidOrDuplicate() {
        User owner = createUser("jr-owner@test.local", "Chủ Shop");
        User applicant = createUser("jr-app@test.local", "Ứng Viên");
        Role staffRole = ensureTemplateRole(PermissionMatrix.ROLE_SHOP_STAFF, "Nhân viên", OrganizationType.PET_SHOP);
        OrganizationSummaryDto shop = createShop(owner.getId(), "Shop Yêu Cầu");

        OrgInviteCodeViewDto validCode = inviteCodeService.createInviteCode(
                owner.getId(), shop.id(), staffRole.getId(), 2, Instant.now().plus(3, ChronoUnit.DAYS)
        );

        // 1. Valid code creates PENDING request and does NOT auto-add membership
        OrgJoinRequestViewDto req = joinRequestService.submitJoinRequest(
                applicant.getId(),
                "https://pawcare.vn/invitations?code=" + validCode.code(),
                "Em muốn ứng tuyển nhân viên chăm sóc"
        );
        assertThat(req.status()).isEqualTo(JoinRequestStatus.PENDING);
        assertThat(organizationMemberService.isActiveMember(shop.id(), applicant.getId())).isFalse();

        // 2. Duplicate PENDING request by same user for same org is rejected
        assertThatThrownBy(() -> joinRequestService.submitJoinRequest(
                applicant.getId(), validCode.code(), "Gửi trùng"))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đang chờ duyệt");

        // 3. Expired code rejected
        OrgInviteCodeViewDto expCode = inviteCodeService.createInviteCode(
                owner.getId(), shop.id(), staffRole.getId(), 5, Instant.now().plus(1, ChronoUnit.DAYS)
        );
        OrgInviteCode expEntity = inviteCodeRepository.findById(expCode.id()).orElseThrow();
        expEntity.setExpiresAt(Instant.now().minus(10, ChronoUnit.MINUTES));
        inviteCodeRepository.saveAndFlush(expEntity);

        User applicant2 = createUser("jr-app2@test.local", "Ứng Viên 2");
        assertThatThrownBy(() -> joinRequestService.submitJoinRequest(applicant2.getId(), expCode.code(), null))
                .isInstanceOf(BusinessRuleException.class);

        // 4. Exhausted code rejected
        OrgInviteCodeViewDto exhCode = inviteCodeService.createInviteCode(
                owner.getId(), shop.id(), staffRole.getId(), 1, null
        );
        OrgInviteCode exhEntity = inviteCodeRepository.findById(exhCode.id()).orElseThrow();
        exhEntity.setUsedCount(1);
        inviteCodeRepository.saveAndFlush(exhEntity);

        assertThatThrownBy(() -> joinRequestService.submitJoinRequest(applicant2.getId(), exhCode.code(), null))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    @Transactional
    void approveAndRejectFlowCreatesMemberAssignsRoleIncrementsUsedCountAndEnforces403() throws Exception {
        User owner = createUser("jr-ctrl-owner@test.local", "Chủ Shop");
        User staff = createUser("jr-ctrl-staff@test.local", "Nhân Viên");
        User app1 = createUser("jr-ctrl-app1@test.local", "Ứng Viên Duyệt");
        User app2 = createUser("jr-ctrl-app2@test.local", "Ứng Viên Từ Chối");

        Role recepRole = ensureTemplateRole(PermissionMatrix.ROLE_SHOP_RECEPTIONIST, "Lễ tân", OrganizationType.PET_SHOP);
        OrganizationSummaryDto shop = createShop(owner.getId(), "Shop Duyệt Yêu Cầu");
        organizationMemberService.addMember(shop.id(), staff.getId(), OrganizationMemberRole.STAFF);

        OrgInviteCodeViewDto code = inviteCodeService.createInviteCode(
                owner.getId(), shop.id(), recepRole.getId(), 3, null
        );

        OrgJoinRequestViewDto req1 = joinRequestService.submitJoinRequest(app1.getId(), code.code(), "Xin làm lễ tân");
        OrgJoinRequestViewDto req2 = joinRequestService.submitJoinRequest(app2.getId(), code.code(), "Xin thử việc");

        // Staff WITHOUT MEMBER_MANAGE receives 403 on GET / approve / reject
        mockMvc.perform(get("/workspace/join-requests")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(user(new CustomUserDetails(staff))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/workspace/join-requests/" + req1.id() + "/approve")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(staff))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/workspace/join-requests/" + req2.id() + "/reject")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(staff))))
                .andExpect(status().isForbidden());

        // Owner views join requests page
        mockMvc.perform(get("/workspace/join-requests")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(user(new CustomUserDetails(owner))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ứng Viên Duyệt")));

        // Owner approves req1 via POST
        mockMvc.perform(post("/workspace/join-requests/" + req1.id() + "/approve")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(owner))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/workspace/join-requests"));

        // Verify membership created, role assigned, used_count incremented, audit log recorded
        assertThat(organizationMemberService.isActiveMember(shop.id(), app1.getId())).isTrue();
        assertThat(permissionCheckService.getMemberRoles(app1.getId(), shop.id()))
                .contains(PermissionMatrix.ROLE_SHOP_RECEPTIONIST);
        OrgInviteCode afterApprove = inviteCodeRepository.findById(code.id()).orElseThrow();
        assertThat(afterApprove.getUsedCount()).isEqualTo(1);
        assertThat(auditLogRepository.findAll())
                .anyMatch(l -> l.getAction() == AuditAction.JOIN_REQUEST_APPROVE && req1.id().equals(l.getTargetId()));

        // Owner rejects req2 via POST -> no membership, used_count stays 1, audit log recorded
        mockMvc.perform(post("/workspace/join-requests/" + req2.id() + "/reject")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shop.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(owner))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/workspace/join-requests"));

        assertThat(organizationMemberService.isActiveMember(shop.id(), app2.getId())).isFalse();
        assertThat(inviteCodeRepository.findById(code.id()).orElseThrow().getUsedCount()).isEqualTo(1);
        assertThat(auditLogRepository.findAll())
                .anyMatch(l -> l.getAction() == AuditAction.JOIN_REQUEST_REJECT && req2.id().equals(l.getTargetId()));
    }

    @Test
    void concurrentApprovalOfLastInviteSlotAllowsOnlyOneSuccess() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User owner = createUser("race-owner-" + suffix + "@test.local", "Chủ Shop Race");
        User app1 = createUser("race-app1-" + suffix + "@test.local", "Ứng Viên 1");
        User app2 = createUser("race-app2-" + suffix + "@test.local", "Ứng Viên 2");
        OrganizationSummaryDto shop = createShop(owner.getId(), "Shop Race " + suffix);

        Role raceRole = new Role();
        raceRole.setCode("RACE_STAFF_" + suffix.toUpperCase());
        raceRole.setName("Nhân viên Race");
        raceRole.setScope(RoleScope.ORGANIZATION);
        raceRole.setOrgType(OrganizationType.PET_SHOP);
        raceRole.setOrganization(organizationRepository.findById(shop.id()).orElseThrow());
        raceRole.setSystemProtected(false);
        raceRole.setStatus(RoleStatus.ACTIVE);
        raceRole = roleRepository.save(raceRole);

        OrgInviteCodeViewDto oneSlotCode = inviteCodeService.createInviteCode(
                owner.getId(), shop.id(), raceRole.getId(), 1, null
        );
        OrgJoinRequestViewDto req1 = joinRequestService.submitJoinRequest(app1.getId(), oneSlotCode.code(), "App 1");
        OrgJoinRequestViewDto req2 = joinRequestService.submitJoinRequest(app2.getId(), oneSlotCode.code(), "App 2");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger(0);
        AtomicInteger failures = new AtomicInteger(0);

        try {
            Future<?> f1 = pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    joinRequestService.approveRequest(owner.getId(), shop.id(), req1.id());
                    successes.incrementAndGet();
                } catch (Exception ex) {
                    failures.incrementAndGet();
                }
            });
            Future<?> f2 = pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    joinRequestService.approveRequest(owner.getId(), shop.id(), req2.id());
                    successes.incrementAndGet();
                } catch (Exception ex) {
                    failures.incrementAndGet();
                }
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            f1.get(15, TimeUnit.SECONDS);
            f2.get(15, TimeUnit.SECONDS);

            assertThat(successes.get()).isEqualTo(1);
            assertThat(failures.get()).isEqualTo(1);

            OrgInviteCode finalCode = inviteCodeRepository.findById(oneSlotCode.id()).orElseThrow();
            assertThat(finalCode.getUsedCount()).isEqualTo(1);
            assertThat(finalCode.getStatus()).isEqualTo(InviteCodeStatus.EXHAUSTED);

            int activeApplicants = (organizationMemberService.isActiveMember(shop.id(), app1.getId()) ? 1 : 0)
                    + (organizationMemberService.isActiveMember(shop.id(), app2.getId()) ? 1 : 0);
            assertThat(activeApplicants).isEqualTo(1);
        } finally {
            pool.shutdownNow();
            // Clean up non-transactional test records cleanly
            joinRequestRepository.deleteAllById(List.of(req1.id(), req2.id()));
            inviteCodeRepository.deleteById(oneSlotCode.id());
            organizationMemberRepository.findByOrganizationIdAndUserId(shop.id(), app1.getId())
                    .ifPresent(m -> {
                        memberRoleRepository.deleteAll(memberRoleRepository.findByMemberIdWithRole(m.getId()));
                        organizationMemberRepository.delete(m);
                    });
            organizationMemberRepository.findByOrganizationIdAndUserId(shop.id(), app2.getId())
                    .ifPresent(m -> {
                        memberRoleRepository.deleteAll(memberRoleRepository.findByMemberIdWithRole(m.getId()));
                        organizationMemberRepository.delete(m);
                    });
            organizationMemberRepository.findByOrganizationIdAndUserId(shop.id(), owner.getId())
                    .ifPresent(m -> {
                        memberRoleRepository.deleteAll(memberRoleRepository.findByMemberIdWithRole(m.getId()));
                        organizationMemberRepository.delete(m);
                    });
            roleRepository.deleteById(raceRole.getId());
            organizationRepository.deleteById(shop.id());
            userRepository.deleteAllById(List.of(app1.getId(), app2.getId(), owner.getId()));
        }
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }

    private Role ensureTemplateRole(String code, String name, OrganizationType orgType) {
        return roleRepository.findByCodeIgnoreCaseAndOrganizationIsNullAndScope(code, RoleScope.ORGANIZATION)
                .orElseGet(() -> {
                    Role r = new Role();
                    r.setCode(code);
                    r.setName(name);
                    r.setScope(RoleScope.ORGANIZATION);
                    r.setOrgType(orgType);
                    r.setOrganization(null);
                    r.setSystemProtected(true);
                    r.setStatus(RoleStatus.ACTIVE);
                    return roleRepository.save(r);
                });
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
