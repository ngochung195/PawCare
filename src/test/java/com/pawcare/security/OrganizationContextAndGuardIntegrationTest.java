package com.pawcare.security;

import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OrganizationContextAndGuardIntegrationTest {

    @Autowired
    private ActiveOrganizationResolver activeOrganizationResolver;
    @Autowired
    private OrganizationAccessGuard organizationAccessGuard;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User userA;
    private User userB;
    private User systemAdmin;
    private OrganizationSummaryDto orgA;
    private OrganizationSummaryDto orgB;

    @BeforeEach
    void setUp() {
        userA = createUser("ctx-a@test.local", "Người Dùng A", SystemRole.USER);
        userB = createUser("ctx-b@test.local", "Người Dùng B", SystemRole.USER);
        systemAdmin = createUser("ctx-admin@test.local", "System Admin", SystemRole.ADMIN);

        orgA = createOrg(userA.getId(), "Nhà A", OrganizationType.HOUSEHOLD);
        orgB = createOrg(userB.getId(), "Shop B", OrganizationType.PET_SHOP);
    }

    @Test
    void userInOrgACannotAccessOrgBAndSystemAdminDoesNotBypassGuard() {
        MockHttpSession sessionA = new MockHttpSession();

        // Direct setActiveOrganization to Org B rejected
        assertThatThrownBy(() -> activeOrganizationResolver.setActiveOrganization(userA.getId(), orgB.id(), sessionA))
                .isInstanceOf(AccessDeniedOrganizationException.class);
        assertThat(sessionA.getAttribute(ActiveOrganizationResolver.SESSION_KEY)).isNull();

        // Guard checks
        assertThat(organizationAccessGuard.hasMembership(userA.getId(), orgA.id())).isTrue();
        assertThat(organizationAccessGuard.hasMembership(userA.getId(), orgB.id())).isFalse();
        assertThat(organizationAccessGuard.hasMembership(systemAdmin.getId(), orgB.id())).isFalse();

        assertThatThrownBy(() -> organizationAccessGuard.requireMembership(userA.getId(), orgB.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);
        assertThatThrownBy(() -> organizationAccessGuard.requireMembership(systemAdmin.getId(), orgB.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);

        // Cross-organization resource check blocks IDOR
        assertThatThrownBy(() -> organizationAccessGuard.requireOrganizationResource(userA.getId(), orgA.id(), orgB.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);
        OrganizationContext validCtx = organizationAccessGuard.requireOrganizationResource(userA.getId(), orgA.id(), orgA.id());
        assertThat(validCtx.organizationId()).isEqualTo(orgA.id());
    }

    @Test
    void handlesInvalidOrExpiredSessionSafely() {
        assertThat(activeOrganizationResolver.resolve(userA.getId(), null)).isEmpty();

        MockHttpSession invalidated = new MockHttpSession();
        invalidated.invalidate();
        assertThat(activeOrganizationResolver.resolve(userA.getId(), invalidated)).isPresent();
        // When session is invalidated, safeGetAttribute returns null and fallback still resolves without throwing,
        // while setActiveOrganization with null session fails closed:
        assertThatThrownBy(() -> activeOrganizationResolver.setActiveOrganization(userA.getId(), orgA.id(), null))
                .isInstanceOf(AccessDeniedOrganizationException.class);
    }

    @Test
    void tamperedActiveOrgIdInSessionIsRejectedAndClearedWithoutDataLeakage() {
        MockHttpSession sessionA = new MockHttpSession();
        // Simulate attacker tampering ACTIVE_ORG_ID to Org B
        sessionA.setAttribute(ActiveOrganizationResolver.SESSION_KEY, orgB.id());

        Optional<OrganizationContext> resolved = activeOrganizationResolver.resolve(userA.getId(), sessionA);
        assertThat(resolved).isPresent();
        // Must NEVER return Org B; must clear Org B and fall back to userA's own Org A
        assertThat(resolved.get().organizationId()).isEqualTo(orgA.id());
        assertThat(sessionA.getAttribute(ActiveOrganizationResolver.SESSION_KEY)).isEqualTo(orgA.id());
        assertThat(sessionA.getAttribute(ActiveHouseholdResolver.SESSION_KEY)).isEqualTo(orgA.householdId());
    }

    @Test
    void removedOrInactiveMembershipRevokesContextImmediately() {
        organizationMemberService.addMember(orgB.id(), userA.getId(), OrganizationMemberRole.STAFF);

        MockHttpSession sessionA = new MockHttpSession();
        OrganizationContext switched = activeOrganizationResolver.setActiveOrganization(userA.getId(), orgB.id(), sessionA);
        assertThat(switched.organizationId()).isEqualTo(orgB.id());
        assertThat(switched.isPetShop()).isTrue();
        // Switching to PET_SHOP clears household session hint
        assertThat(sessionA.getAttribute(ActiveHouseholdResolver.SESSION_KEY)).isNull();

        // Remove userA from Org B -> session ACTIVE_ORG_ID pointing to Org B is immediately rejected
        organizationMemberService.removeMember(orgB.id(), userA.getId(), userB.getId());
        assertThat(organizationAccessGuard.hasMembership(userA.getId(), orgB.id())).isFalse();
        assertThatThrownBy(() -> organizationAccessGuard.requireMembership(userA.getId(), orgB.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);

        Optional<OrganizationContext> afterRemoval = activeOrganizationResolver.resolve(userA.getId(), sessionA);
        assertThat(afterRemoval).isPresent();
        assertThat(afterRemoval.get().organizationId()).isEqualTo(orgA.id());

        // Also test INACTIVE membership on a user with no other org
        User lonelyStaff = createUser("lonely-staff@test.local", "Nhân Viên Tạm Ngưng", SystemRole.USER);
        organizationMemberService.addMember(orgB.id(), lonelyStaff.getId(), OrganizationMemberRole.STAFF);
        MockHttpSession staffSession = new MockHttpSession();
        activeOrganizationResolver.setActiveOrganization(lonelyStaff.getId(), orgB.id(), staffSession);

        organizationMemberService.updateMembershipStatus(orgB.id(), lonelyStaff.getId(), MembershipStatus.INACTIVE);
        assertThat(activeOrganizationResolver.resolve(lonelyStaff.getId(), staffSession)).isEmpty();
        assertThat(staffSession.getAttribute(ActiveOrganizationResolver.SESSION_KEY)).isNull();
    }

    @Test
    void lockedOrArchivedOrNonexistentOrganizationIsBlockedCleanly() {
        MockHttpSession sessionB = new MockHttpSession();
        activeOrganizationResolver.setActiveOrganization(userB.getId(), orgB.id(), sessionB);

        Organization entityB = organizationRepository.findById(orgB.id()).orElseThrow();
        entityB.setStatus(OrganizationStatus.LOCKED);
        organizationRepository.save(entityB);

        // LOCKED blocks active resolution and requireActiveOrganization / requireMembership
        assertThat(activeOrganizationResolver.resolve(userB.getId(), sessionB)).isEmpty();
        assertThat(sessionB.getAttribute(ActiveOrganizationResolver.SESSION_KEY)).isNull();
        assertThatThrownBy(() -> organizationAccessGuard.requireActiveOrganization(orgB.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);
        assertThatThrownBy(() -> organizationAccessGuard.requireMembership(userB.getId(), orgB.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);

        // AllowLocked succeeds while LOCKED, then blocks when ARCHIVED
        assertThat(organizationAccessGuard.requireMembershipAllowLocked(userB.getId(), orgB.id()).organizationId())
                .isEqualTo(orgB.id());

        entityB.setStatus(OrganizationStatus.ARCHIVED);
        organizationRepository.save(entityB);
        assertThatThrownBy(() -> organizationAccessGuard.requireMembershipAllowLocked(userB.getId(), orgB.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);

        // Non-existent organization throws ResourceNotFoundException
        assertThatThrownBy(() -> organizationAccessGuard.requireActiveOrganization(999999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void resolveCurrentUsesAuthenticatedSecurityContext() {
        CustomUserDetails principal = new CustomUserDetails(userA);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );
        try {
            MockHttpSession session = new MockHttpSession();
            Optional<OrganizationContext> current = activeOrganizationResolver.resolveCurrent(session);
            assertThat(current).isPresent();
            assertThat(current.get().organizationId()).isEqualTo(orgA.id());
            assertThat(current.get().organizationCode()).isEqualTo(orgA.code());
            assertThat(current.get().organizationName()).isEqualTo("Nhà A");
            assertThat(current.get().currentUserId()).isEqualTo(userA.getId());
            assertThat(current.get().membershipId()).isNotNull();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private OrganizationSummaryDto createOrg(Long ownerId, String name, OrganizationType type) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(type);
        return organizationService.createOrganization(ownerId, req);
    }

    private User createUser(String email, String fullName, SystemRole role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.save(u);
    }
}
