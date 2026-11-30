package com.pawcare.household.service;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.dto.InviteMemberForm;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdInvitation;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.InvitationStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdInvitationRepository;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvitationServiceTest {

    @Mock
    private HouseholdInvitationRepository invitationRepository;
    @Mock
    private HouseholdMemberRepository memberRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private HouseholdAccessGuard accessGuard;

    private InvitationService invitationService;

    @BeforeEach
    void setUp() {
        invitationService = new InvitationService(
                invitationRepository, memberRepository, userRepository, accessGuard
        );
    }

    @Test
    void shouldRejectInvitingExistingActiveMember() {
        Household h = new Household();
        h.setId(10L);
        User ownerUser = new User();
        ownerUser.setId(1L);
        HouseholdMember owner = new HouseholdMember();
        owner.setHousehold(h);
        owner.setUser(ownerUser);
        owner.setRole(HouseholdRole.OWNER);

        InviteMemberForm form = new InviteMemberForm();
        form.setEmail("member@example.com");

        when(accessGuard.requireOwner(1L, 10L)).thenReturn(owner);
        when(memberRepository.existsByHouseholdIdAndUserEmailIgnoreCaseAndStatus(10L, "member@example.com", MemberStatus.ACTIVE))
                .thenReturn(true);

        assertThatThrownBy(() -> invitationService.sendInvitation(1L, 10L, form))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void shouldRejectDuplicateActivePendingInvitation() {
        Household h = new Household();
        h.setId(10L);
        User ownerUser = new User();
        ownerUser.setId(1L);
        HouseholdMember owner = new HouseholdMember();
        owner.setHousehold(h);
        owner.setUser(ownerUser);
        owner.setRole(HouseholdRole.OWNER);

        HouseholdInvitation existing = new HouseholdInvitation();
        existing.setStatus(InvitationStatus.PENDING);
        existing.setExpiresAt(Instant.now().plus(3, ChronoUnit.DAYS));

        InviteMemberForm form = new InviteMemberForm();
        form.setEmail("guest@example.com");

        when(accessGuard.requireOwner(1L, 10L)).thenReturn(owner);
        when(memberRepository.existsByHouseholdIdAndUserEmailIgnoreCaseAndStatus(10L, "guest@example.com", MemberStatus.ACTIVE))
                .thenReturn(false);
        when(invitationRepository.findByHouseholdIdAndInvitedEmailIgnoreCaseAndStatus(10L, "guest@example.com", InvitationStatus.PENDING))
                .thenReturn(List.of(existing));

        assertThatThrownBy(() -> invitationService.sendInvitation(1L, 10L, form))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void shouldRejectExpiredInvitationOnAcceptAndMarkExpired() {
        Household h = new Household();
        h.setId(10L);
        h.setStatus(HouseholdStatus.ACTIVE);

        HouseholdInvitation expired = new HouseholdInvitation();
        expired.setId(5L);
        expired.setHousehold(h);
        expired.setInvitedEmail("guest@example.com");
        expired.setStatus(InvitationStatus.PENDING);
        expired.setExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));

        when(invitationRepository.findWithDetailsById(5L)).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> invitationService.acceptInvitation(2L, "guest@example.com", 5L))
                .isInstanceOf(BusinessRuleException.class);

        assertThat(expired.getStatus()).isEqualTo(InvitationStatus.EXPIRED);
        verify(invitationRepository).save(expired);
    }

    @Test
    void shouldRejectAcceptingAnotherUsersInvitation() {
        HouseholdInvitation invitation = new HouseholdInvitation();
        invitation.setId(5L);
        invitation.setInvitedEmail("alice@example.com");
        invitation.setStatus(InvitationStatus.PENDING);
        invitation.setExpiresAt(Instant.now().plus(2, ChronoUnit.DAYS));

        when(invitationRepository.findWithDetailsById(5L)).thenReturn(Optional.of(invitation));

        assertThatThrownBy(() -> invitationService.acceptInvitation(3L, "bob@example.com", 5L))
                .isInstanceOf(AccessDeniedHouseholdException.class);
    }
}
