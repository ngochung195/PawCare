package com.pawcare.organization;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.dto.InviteMemberForm;
import com.pawcare.household.dto.InvitationViewDto;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.InvitationStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdInvitationRepository;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.household.service.InvitationService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationMemberDto;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.dto.UserOrganizationMembershipDto;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OrganizationMemberIntegrationTest {

    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private OrganizationMemberRepository organizationMemberRepository;
    @Autowired
    private HouseholdService householdService;
    @Autowired
    private InvitationService invitationService;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository householdMemberRepository;
    @Autowired
    private HouseholdInvitationRepository householdInvitationRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerUser;
    private User staffUser;
    private User memberUser;

    @BeforeEach
    void setUp() {
        ownerUser = createUser("om-owner@test.local", "Chủ Tổ Chức");
        staffUser = createUser("om-staff@test.local", "Nhân Viên A");
        memberUser = createUser("om-member@test.local", "Thành Viên B");
    }

    @Test
    void singleUserCanJoinMultipleOrganizationsWithDifferentRolesAndOneOrgHasMultipleUsers() {
        OrganizationSummaryDto householdOrg = createOrg(ownerUser.getId(), "Gia Đình An", OrganizationType.HOUSEHOLD);
        OrganizationSummaryDto shopOne = createOrg(ownerUser.getId(), "Spa Quận 1", OrganizationType.PET_SHOP);
        OrganizationSummaryDto shopTwo = createOrg(staffUser.getId(), "Spa Quận 7", OrganizationType.PET_SHOP);

        // Explicit OWNER membership created automatically for every org
        assertThat(organizationMemberService.findMember(householdOrg.id(), ownerUser.getId()))
                .isPresent()
                .get()
                .extracting(OrganizationMemberDto::memberRole, OrganizationMemberDto::status)
                .containsExactly(OrganizationMemberRole.OWNER, MembershipStatus.ACTIVE);
        assertThat(organizationMemberService.findMember(shopOne.id(), ownerUser.getId()))
                .isPresent()
                .get()
                .extracting(OrganizationMemberDto::memberRole)
                .isEqualTo(OrganizationMemberRole.OWNER);

        // Add multiple users to shopOne
        organizationMemberService.addMember(shopOne.id(), staffUser.getId(), OrganizationMemberRole.STAFF);
        organizationMemberService.addMember(shopOne.id(), memberUser.getId(), OrganizationMemberRole.MANAGER);

        // Add ownerUser as STAFF in shopTwo
        organizationMemberService.addMember(shopTwo.id(), ownerUser.getId(), OrganizationMemberRole.STAFF);

        assertThat(organizationMemberService.listActiveMembers(shopOne.id())).hasSize(3);

        // ownerUser belongs to 3 organizations with different roles
        List<UserOrganizationMembershipDto> ownerOrgs = organizationMemberService.listUserOrganizations(ownerUser.getId());
        assertThat(ownerOrgs).hasSize(3);
        assertThat(ownerOrgs)
                .extracting(UserOrganizationMembershipDto::organizationName, UserOrganizationMembershipDto::memberRole)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("Gia Đình An", OrganizationMemberRole.OWNER),
                        org.assertj.core.groups.Tuple.tuple("Spa Quận 1", OrganizationMemberRole.OWNER),
                        org.assertj.core.groups.Tuple.tuple("Spa Quận 7", OrganizationMemberRole.STAFF)
                );
    }

    @Test
    void preventsDuplicateActiveMembershipAndReactivatesPreviousRowOnRejoin() {
        OrganizationSummaryDto shop = createOrg(ownerUser.getId(), "Paw Spa", OrganizationType.PET_SHOP);

        OrganizationMemberDto added = organizationMemberService.addMember(
                shop.id(), staffUser.getId(), OrganizationMemberRole.STAFF
        );

        // Duplicate active membership rejected
        assertThatThrownBy(() -> organizationMemberService.addMember(
                shop.id(), staffUser.getId(), OrganizationMemberRole.MANAGER))
                .isInstanceOf(BusinessRuleException.class);

        // Leave organization
        organizationMemberService.leaveOrganization(shop.id(), staffUser.getId());
        assertThat(organizationMemberService.isActiveMember(shop.id(), staffUser.getId())).isFalse();
        assertThat(organizationMemberService.findMember(shop.id(), staffUser.getId()).orElseThrow().status())
                .isEqualTo(MembershipStatus.LEFT);

        // Sole owner cannot leave
        assertThatThrownBy(() -> organizationMemberService.leaveOrganization(shop.id(), ownerUser.getId()))
                .isInstanceOf(BusinessRuleException.class);

        // Re-adding reactivates the SAME row ID (no duplicate row)
        OrganizationMemberDto rejoined = organizationMemberService.addMember(
                shop.id(), staffUser.getId(), OrganizationMemberRole.MANAGER
        );
        assertThat(rejoined.id()).isEqualTo(added.id());
        assertThat(rejoined.status()).isEqualTo(MembershipStatus.ACTIVE);
        assertThat(rejoined.memberRole()).isEqualTo(OrganizationMemberRole.MANAGER);
        assertThat(rejoined.leftAt()).isNull();

        // Remove member -> REMOVED, cannot remove owner
        organizationMemberService.removeMember(shop.id(), staffUser.getId(), ownerUser.getId());
        assertThat(organizationMemberService.findMember(shop.id(), staffUser.getId()).orElseThrow().status())
                .isEqualTo(MembershipStatus.REMOVED);
        assertThatThrownBy(() -> organizationMemberService.removeMember(shop.id(), ownerUser.getId(), staffUser.getId()))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void dualSyncKeepsHouseholdMembersAndOrganizationMembersConsistentAndClearsPendingInvitations() {
        OrganizationSummaryDto hhOrg = createOrg(ownerUser.getId(), "Nhà Đồng Bộ", OrganizationType.HOUSEHOLD);
        Household hh = householdRepository.findById(hhOrg.householdId()).orElseThrow();

        // Invite memberUser via legacy InvitationService & accept
        InviteMemberForm inviteForm = new InviteMemberForm();
        inviteForm.setEmail(memberUser.getEmail());
        InvitationViewDto inv = invitationService.sendInvitation(ownerUser.getId(), hh.getId(), inviteForm);
        invitationService.acceptInvitation(memberUser.getId(), memberUser.getEmail(), inv.id());

        // OrganizationMember automatically synced as ACTIVE MEMBER
        assertThat(organizationMemberService.findMember(hhOrg.id(), memberUser.getId()))
                .isPresent()
                .get()
                .extracting(OrganizationMemberDto::memberRole, OrganizationMemberDto::status)
                .containsExactly(OrganizationMemberRole.MEMBER, MembershipStatus.ACTIVE);

        // Leave via legacy HouseholdService -> synced to LEFT in OrganizationMember
        householdService.leaveHousehold(memberUser.getId(), hh.getId());
        assertThat(organizationMemberService.findMember(hhOrg.id(), memberUser.getId()).orElseThrow().status())
                .isEqualTo(MembershipStatus.LEFT);

        // Send a new pending invitation, then reactivate directly via OrganizationMemberService -> pending invite cancelled
        InvitationViewDto pendingInvite = invitationService.sendInvitation(ownerUser.getId(), hh.getId(), inviteForm);
        organizationMemberService.addMember(hhOrg.id(), memberUser.getId(), OrganizationMemberRole.MEMBER);

        assertThat(householdInvitationRepository.findById(pendingInvite.id()).orElseThrow().getStatus())
                .isEqualTo(InvitationStatus.CANCELLED);
        HouseholdMember syncedHm = householdMemberRepository
                .findByHouseholdIdAndUserId(hh.getId(), memberUser.getId()).orElseThrow();
        assertThat(syncedHm.getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    void v11MigrationBackfillsHouseholdMembersAndOrganizationOwnersWithoutDataLoss() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:pawcare_v11_backfill_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "sa",
                ""
        );
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        jdbc.execute("CREATE TABLE users (id BIGINT AUTO_INCREMENT PRIMARY KEY, email VARCHAR(190) NOT NULL UNIQUE)");
        jdbc.execute("""
                CREATE TABLE organizations (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    code VARCHAR(50) NOT NULL UNIQUE,
                    name VARCHAR(150) NOT NULL,
                    type VARCHAR(30) NOT NULL,
                    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
                    owner_user_id BIGINT NOT NULL,
                    archived_at TIMESTAMP NULL,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbc.execute("""
                CREATE TABLE households (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    organization_id BIGINT NOT NULL UNIQUE,
                    name VARCHAR(120) NOT NULL
                )
                """);
        jdbc.execute("""
                CREATE TABLE household_members (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    household_id BIGINT NOT NULL,
                    user_id BIGINT NOT NULL,
                    role VARCHAR(20) NOT NULL,
                    status VARCHAR(20) NOT NULL,
                    joined_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    left_at TIMESTAMP NULL,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbc.update("INSERT INTO users (id, email) VALUES (1, 'o@test.local'), (2, 'm@test.local'), (3, 's@test.local')");
        jdbc.update("INSERT INTO organizations (id, code, name, type, status, owner_user_id) VALUES (100, 'HH-000001', 'Cozy', 'HOUSEHOLD', 'ACTIVE', 1)");
        jdbc.update("INSERT INTO organizations (id, code, name, type, status, owner_user_id) VALUES (200, 'PS-000001', 'PetSpa', 'PET_SHOP', 'ACTIVE', 3)");
        jdbc.update("INSERT INTO households (id, organization_id, name) VALUES (1, 100, 'Cozy')");
        jdbc.update("INSERT INTO household_members (id, household_id, user_id, role, status) VALUES (10, 1, 1, 'OWNER', 'ACTIVE')");
        jdbc.update("INSERT INTO household_members (id, household_id, user_id, role, status) VALUES (11, 1, 2, 'MEMBER', 'LEFT')");

        String v11Sql = new ClassPathResource("db/migration/V11__create_organization_members_and_backfill.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (String stmt : v11Sql.split(";")) {
            String trimmed = stmt.trim();
            if (!trimmed.isEmpty()) {
                jdbc.execute(trimmed);
            }
        }

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT organization_id, user_id, member_role, status
                FROM organization_members
                ORDER BY organization_id ASC, user_id ASC
                """);

        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).get("MEMBER_ROLE")).isEqualTo("OWNER");
        assertThat(rows.get(0).get("STATUS")).isEqualTo("ACTIVE");
        assertThat(rows.get(1).get("MEMBER_ROLE")).isEqualTo("MEMBER");
        assertThat(rows.get(1).get("STATUS")).isEqualTo("LEFT");
        assertThat(((Number) rows.get(2).get("ORGANIZATION_ID")).longValue()).isEqualTo(200L);
        assertThat(rows.get(2).get("MEMBER_ROLE")).isEqualTo("OWNER");
        assertThat(rows.get(2).get("STATUS")).isEqualTo("ACTIVE");

        // Legacy household_members table untouched
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM household_members", Long.class)).isEqualTo(2L);
    }

    private OrganizationSummaryDto createOrg(Long ownerId, String name, OrganizationType type) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(type);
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
