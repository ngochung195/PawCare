package com.pawcare.security;

import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
public class ActiveHouseholdResolver {

    public static final String SESSION_KEY = "PAWCARE_ACTIVE_HOUSEHOLD_ID";

    private final HouseholdMemberRepository memberRepository;

    public ActiveHouseholdResolver(HouseholdMemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    public Optional<Long> resolveActiveHouseholdId(Long userId, HttpSession session) {
        if (userId == null || session == null) {
            return Optional.empty();
        }

        Object raw = session.getAttribute(SESSION_KEY);
        if (raw instanceof Long sessionHouseholdId) {
            Optional<HouseholdMember> valid = memberRepository.findActiveMembership(
                    sessionHouseholdId, userId, MemberStatus.ACTIVE
            );
            if (valid.isPresent() && valid.get().getHousehold().getStatus() == HouseholdStatus.ACTIVE) {
                syncOrganizationSession(valid.get(), session);
                return Optional.of(sessionHouseholdId);
            }
            session.removeAttribute(SESSION_KEY);
        }

        List<HouseholdMember> memberships = memberRepository.findUserHouseholds(
                userId, MemberStatus.ACTIVE, HouseholdStatus.ACTIVE
        );
        if (memberships.isEmpty()) {
            return Optional.empty();
        }
        HouseholdMember fallbackMember = memberships.get(0);
        Long fallbackId = fallbackMember.getHousehold().getId();
        session.setAttribute(SESSION_KEY, fallbackId);
        syncOrganizationSession(fallbackMember, session);
        return Optional.of(fallbackId);
    }

    public void setActiveHouseholdId(Long userId, Long householdId, HttpSession session) {
        if (session == null) {
            return;
        }
        if (householdId == null) {
            session.removeAttribute(SESSION_KEY);
            session.removeAttribute(ActiveOrganizationResolver.SESSION_KEY);
            return;
        }
        Optional<HouseholdMember> valid = memberRepository.findActiveMembership(
                householdId, userId, MemberStatus.ACTIVE
        );
        if (valid.isPresent() && valid.get().getHousehold().getStatus() == HouseholdStatus.ACTIVE) {
            session.setAttribute(SESSION_KEY, householdId);
            syncOrganizationSession(valid.get(), session);
        }
    }

    public void clearIfMatches(Long householdId, HttpSession session) {
        if (session == null || householdId == null) {
            return;
        }
        Object raw = session.getAttribute(SESSION_KEY);
        if (householdId.equals(raw)) {
            session.removeAttribute(SESSION_KEY);
            session.removeAttribute(ActiveOrganizationResolver.SESSION_KEY);
        }
    }

    private void syncOrganizationSession(HouseholdMember member, HttpSession session) {
        if (member.getHousehold() != null && member.getHousehold().getOrganization() != null) {
            Long orgId = member.getHousehold().getOrganization().getId();
            if (orgId != null) {
                session.setAttribute(ActiveOrganizationResolver.SESSION_KEY, orgId);
            }
        }
    }
}
