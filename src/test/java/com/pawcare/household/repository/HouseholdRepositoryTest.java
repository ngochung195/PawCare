package com.pawcare.household.repository;

import com.pawcare.config.JpaAuditingConfig;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdInvitation;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.InvitationStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(JpaAuditingConfig.class)
@ActiveProfiles("test")
class HouseholdRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private HouseholdRepository householdRepository;

    @Autowired
    private HouseholdMemberRepository memberRepository;

    @Autowired
    private HouseholdInvitationRepository invitationRepository;

    @Test
    void shouldPreventDuplicateMemberInSameHousehold() {
        User owner = saveUser("owner@repo.test", "Owner");
        Household household = saveHousehold("Gia đình A", owner);

        HouseholdMember m1 = new HouseholdMember();
        m1.setHousehold(household);
        m1.setUser(owner);
        m1.setRole(HouseholdRole.OWNER);
        m1.setStatus(MemberStatus.ACTIVE);
        memberRepository.saveAndFlush(m1);

        HouseholdMember duplicate = new HouseholdMember();
        duplicate.setHousehold(household);
        duplicate.setUser(owner);
        duplicate.setRole(HouseholdRole.MEMBER);
        duplicate.setStatus(MemberStatus.ACTIVE);

        assertThatThrownBy(() -> memberRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldFindUserHouseholdsAndPendingInvitations() {
        User owner = saveUser("owner2@repo.test", "Owner 2");
        Household h1 = saveHousehold("Nhà 1", owner);
        Household h2 = saveHousehold("Nhà 2", owner);

        HouseholdMember m1 = new HouseholdMember();
        m1.setHousehold(h1);
        m1.setUser(owner);
        m1.setRole(HouseholdRole.OWNER);
        m1.setStatus(MemberStatus.ACTIVE);
        memberRepository.saveAndFlush(m1);

        HouseholdMember m2 = new HouseholdMember();
        m2.setHousehold(h2);
        m2.setUser(owner);
        m2.setRole(HouseholdRole.MEMBER);
        m2.setStatus(MemberStatus.ACTIVE);
        memberRepository.saveAndFlush(m2);

        List<HouseholdMember> memberships = memberRepository.findUserHouseholds(
                owner.getId(), MemberStatus.ACTIVE, HouseholdStatus.ACTIVE
        );
        assertThat(memberships).hasSize(2);

        HouseholdInvitation inv = new HouseholdInvitation();
        inv.setHousehold(h1);
        inv.setInvitedEmail("guest@repo.test");
        inv.setInvitedRole(HouseholdRole.MEMBER);
        inv.setToken("tok-123456");
        inv.setStatus(InvitationStatus.PENDING);
        inv.setInvitedBy(owner);
        inv.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
        invitationRepository.saveAndFlush(inv);

        assertThat(invitationRepository.findByInvitedEmailIgnoreCaseAndStatusWithDetails(
                "GUEST@repo.test", InvitationStatus.PENDING)).hasSize(1);
    }

    private User saveUser(String email, String name) {
        User u = new User();
        u.setEmail(email);
        u.setFullName(name);
        u.setPasswordHash("hashed");
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.saveAndFlush(u);
    }

    private Household saveHousehold(String name, User creator) {
        Household h = new Household();
        h.setName(name);
        h.setStatus(HouseholdStatus.ACTIVE);
        h.setCreatedBy(creator);
        return householdRepository.saveAndFlush(h);
    }
}
