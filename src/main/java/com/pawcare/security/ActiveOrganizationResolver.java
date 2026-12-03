package com.pawcare.security;

import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Resolves and verifies the active Organization context for the authenticated user.
 * ACTIVE_ORG_ID in HttpSession is treated strictly as a hint and re-verified against the database on every call.
 */
@Component
public class ActiveOrganizationResolver {

    public static final String SESSION_KEY = "ACTIVE_ORG_ID";

    private final OrganizationMemberRepository memberRepository;
    private final OrganizationAccessGuard accessGuard;

    public ActiveOrganizationResolver(
            OrganizationMemberRepository memberRepository,
            OrganizationAccessGuard accessGuard
    ) {
        this.memberRepository = memberRepository;
        this.accessGuard = accessGuard;
    }

    public Optional<OrganizationContext> resolveCurrent(HttpSession session) {
        Long currentUserId = extractCurrentUserId();
        if (currentUserId == null) {
            return Optional.empty();
        }
        return resolve(currentUserId, session);
    }

    public Optional<OrganizationContext> resolve(Long userId, HttpSession session) {
        if (userId == null || session == null) {
            return Optional.empty();
        }

        Object raw = safeGetAttribute(session, SESSION_KEY);
        if (raw instanceof Long sessionOrgId) {
            Optional<OrganizationMember> valid = memberRepository
                    .findWithDetailsByOrganizationIdAndUserId(sessionOrgId, userId);
            if (valid.isPresent()
                    && valid.get().getStatus() == MembershipStatus.ACTIVE
                    && valid.get().getOrganization().getStatus() == OrganizationStatus.ACTIVE) {
                OrganizationContext ctx = accessGuard.buildContext(valid.get());
                syncHouseholdSessionHint(ctx, session);
                return Optional.of(ctx);
            }
            // Invalid, locked, archived, removed, or tampered session org -> clear immediately
            safeRemoveAttribute(session, SESSION_KEY);
            safeRemoveAttribute(session, ActiveHouseholdResolver.SESSION_KEY);
        } else if (raw != null) {
            // Non-Long tampered attribute -> clear immediately
            safeRemoveAttribute(session, SESSION_KEY);
        }

        List<OrganizationMember> activeMemberships =
                memberRepository.findActiveMembershipsInActiveOrganizations(userId);
        if (activeMemberships.isEmpty()) {
            return Optional.empty();
        }

        OrganizationContext fallback = accessGuard.buildContext(activeMemberships.get(0));
        safeSetAttribute(session, SESSION_KEY, fallback.organizationId());
        syncHouseholdSessionHint(fallback, session);
        return Optional.of(fallback);
    }

    public OrganizationContext setActiveOrganization(Long userId, Long organizationId, HttpSession session) {
        if (session == null) {
            throw new AccessDeniedOrganizationException("Phiên làm việc đã hết hạn. Vui lòng đăng nhập lại.");
        }
        OrganizationContext verified = accessGuard.requireMembership(userId, organizationId);
        safeSetAttribute(session, SESSION_KEY, verified.organizationId());
        syncHouseholdSessionHint(verified, session);
        return verified;
    }

    public void clear(HttpSession session) {
        if (session == null) {
            return;
        }
        safeRemoveAttribute(session, SESSION_KEY);
        safeRemoveAttribute(session, ActiveHouseholdResolver.SESSION_KEY);
    }

    public void clearIfMatches(Long organizationId, HttpSession session) {
        if (session == null || organizationId == null) {
            return;
        }
        Object raw = safeGetAttribute(session, SESSION_KEY);
        if (organizationId.equals(raw)) {
            safeRemoveAttribute(session, SESSION_KEY);
        }
    }

    private void syncHouseholdSessionHint(OrganizationContext context, HttpSession session) {
        if (context.isHousehold() && context.householdId() != null) {
            safeSetAttribute(session, ActiveHouseholdResolver.SESSION_KEY, context.householdId());
        } else {
            safeRemoveAttribute(session, ActiveHouseholdResolver.SESSION_KEY);
        }
    }

    private Long extractCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return null;
        }
        Object principal = auth.getPrincipal();
        if (principal instanceof CustomUserDetails customUserDetails) {
            return customUserDetails.getUserId();
        }
        return null;
    }

    private Object safeGetAttribute(HttpSession session, String key) {
        try {
            return session.getAttribute(key);
        } catch (IllegalStateException ex) {
            return null;
        }
    }

    private void safeSetAttribute(HttpSession session, String key, Object value) {
        try {
            session.setAttribute(key, value);
        } catch (IllegalStateException ignored) {
            // Session already invalidated
        }
    }

    private void safeRemoveAttribute(HttpSession session, String key) {
        try {
            session.removeAttribute(key);
        } catch (IllegalStateException ignored) {
            // Session already invalidated
        }
    }
}
