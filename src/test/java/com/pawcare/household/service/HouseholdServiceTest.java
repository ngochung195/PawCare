package com.pawcare.household.service;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.dto.HouseholdForm;
import com.pawcare.household.dto.HouseholdSummaryDto;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdInvitationRepository;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HouseholdServiceTest {

    @Mock
    private HouseholdRepository householdRepository;
    @Mock
    private HouseholdMemberRepository memberRepository;
    @Mock
    private HouseholdInvitationRepository invitationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private HouseholdAccessGuard accessGuard;

    private HouseholdService householdService;

    @BeforeEach
    void setUp() {
        householdService = new HouseholdService(
                householdRepository, memberRepository, invitationRepository, userRepository, accessGuard
        );
    }

    @Test
    void createHouseholdShouldAssignCreatorAsOwner() {
        User creator = new User();
        creator.setId(1L);
        creator.setFullName("Minh");

        HouseholdForm form = new HouseholdForm();
        form.setName("Nhà Minh");
        form.setDescription("Chăm sóc Milo");

        when(userRepository.findById(1L)).thenReturn(Optional.of(creator));
        when(householdRepository.save(any(Household.class))).thenAnswer(inv -> {
            Household h = inv.getArgument(0);
            h.setId(10L);
            return h;
        });

        HouseholdSummaryDto created = householdService.createHousehold(1L, form);

        assertThat(created.id()).isEqualTo(10L);
        assertThat(created.myRole()).isEqualTo(HouseholdRole.OWNER);
        verify(memberRepository).save(any(HouseholdMember.class));
    }

    @Test
    void transferOwnershipShouldSwapRolesAtomically() {
        Household h = new Household();
        h.setId(10L);
        h.setStatus(HouseholdStatus.ACTIVE);

        HouseholdMember owner = new HouseholdMember();
        owner.setId(100L);
        owner.setHousehold(h);
        owner.setRole(HouseholdRole.OWNER);
        owner.setStatus(MemberStatus.ACTIVE);

        HouseholdMember member = new HouseholdMember();
        member.setId(200L);
        member.setHousehold(h);
        member.setRole(HouseholdRole.MEMBER);
        member.setStatus(MemberStatus.ACTIVE);

        when(accessGuard.requireOwner(1L, 10L)).thenReturn(owner);
        when(memberRepository.findById(200L)).thenReturn(Optional.of(member));

        householdService.transferOwnership(1L, 10L, 200L);

        assertThat(owner.getRole()).isEqualTo(HouseholdRole.MEMBER);
        assertThat(member.getRole()).isEqualTo(HouseholdRole.OWNER);
    }

    @Test
    void ownerCannotLeaveHouseholdWithoutTransferringOwnership() {
        Household h = new Household();
        h.setId(10L);
        HouseholdMember owner = new HouseholdMember();
        owner.setId(100L);
        owner.setHousehold(h);
        owner.setRole(HouseholdRole.OWNER);
        owner.setStatus(MemberStatus.ACTIVE);

        when(accessGuard.requireMemberAllowLocked(1L, 10L)).thenReturn(owner);

        assertThatThrownBy(() -> householdService.leaveHousehold(1L, 10L))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void memberCanLeaveHousehold() {
        Household h = new Household();
        h.setId(10L);
        HouseholdMember member = new HouseholdMember();
        member.setId(200L);
        member.setHousehold(h);
        member.setRole(HouseholdRole.MEMBER);
        member.setStatus(MemberStatus.ACTIVE);

        when(accessGuard.requireMemberAllowLocked(2L, 10L)).thenReturn(member);

        householdService.leaveHousehold(2L, 10L);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.LEFT);
        assertThat(member.getLeftAt()).isNotNull();
        verify(memberRepository).save(member);
    }

    @Test
    void lockUnlockAndDeleteHouseholdShouldFollowLifecycle() {
        Household h = new Household();
        h.setId(10L);
        h.setStatus(HouseholdStatus.ACTIVE);

        HouseholdMember owner = new HouseholdMember();
        owner.setHousehold(h);
        owner.setRole(HouseholdRole.OWNER);

        when(accessGuard.requireOwner(1L, 10L)).thenReturn(owner);
        when(accessGuard.requireOwnerAllowLocked(1L, 10L)).thenReturn(owner);
        when(invitationRepository.findByHouseholdIdAndStatusOrderByCreatedAtDesc(any(), any())).thenReturn(List.of());

        householdService.lockHousehold(1L, 10L);
        assertThat(h.getStatus()).isEqualTo(HouseholdStatus.LOCKED);
        assertThat(h.getArchivedAt()).isNotNull();

        householdService.unlockHousehold(1L, 10L);
        assertThat(h.getStatus()).isEqualTo(HouseholdStatus.ACTIVE);
        assertThat(h.getArchivedAt()).isNull();

        householdService.deleteHousehold(1L, 10L);
        assertThat(h.getStatus()).isEqualTo(HouseholdStatus.DELETED);
        assertThat(h.getArchivedAt()).isNotNull();
    }
}
