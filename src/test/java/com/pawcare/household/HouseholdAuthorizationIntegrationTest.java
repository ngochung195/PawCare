package com.pawcare.household;

import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdInvitation;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.InvitationStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdInvitationRepository;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class HouseholdAuthorizationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository memberRepository;
    @Autowired
    private HouseholdInvitationRepository invitationRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerUser;
    private User memberUser;
    private User outsiderUser;
    private User adminOutsider;
    private Household household;
    private HouseholdMember ownerMembership;
    private HouseholdMember memberMembership;

    @BeforeEach
    void setUp() {
        ownerUser = createUser("owner@hh.test", "Chủ Hộ", SystemRole.USER);
        memberUser = createUser("member@hh.test", "Thành Viên", SystemRole.USER);
        outsiderUser = createUser("outsider@hh.test", "Người Ngoài", SystemRole.USER);
        adminOutsider = createUser("admin@hh.test", "Quản Trị", SystemRole.ADMIN);

        household = new Household();
        household.setName("Gia đình Milo");
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setCreatedBy(ownerUser);
        household = householdRepository.saveAndFlush(household);

        ownerMembership = new HouseholdMember();
        ownerMembership.setHousehold(household);
        ownerMembership.setUser(ownerUser);
        ownerMembership.setRole(HouseholdRole.OWNER);
        ownerMembership.setStatus(MemberStatus.ACTIVE);
        ownerMembership = memberRepository.saveAndFlush(ownerMembership);

        memberMembership = new HouseholdMember();
        memberMembership.setHousehold(household);
        memberMembership.setUser(memberUser);
        memberMembership.setRole(HouseholdRole.MEMBER);
        memberMembership.setStatus(MemberStatus.ACTIVE);
        memberMembership = memberRepository.saveAndFlush(memberMembership);
    }

    @Test
    void memberCanRenderHouseholdListWithoutTemplateError() throws Exception {
        mockMvc.perform(get("/households")
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("household/list"));
    }

    @Test
    void nonMemberCannotAccessHouseholdDetail() throws Exception {
        mockMvc.perform(get("/households/" + household.getId())
                        .with(user(new CustomUserDetails(outsiderUser))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminOutsideHouseholdCannotBypassHouseholdGuard() throws Exception {
        mockMvc.perform(get("/households/" + household.getId())
                        .with(user(new CustomUserDetails(adminOutsider))))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberCannotRemoveOwnerOrTransferOwnership() throws Exception {
        mockMvc.perform(post("/households/" + household.getId() + "/members/" + ownerMembership.getId() + "/remove")
                        .with(user(new CustomUserDetails(memberUser)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/households/" + household.getId() + "/members/" + memberMembership.getId() + "/transfer-ownership")
                        .with(user(new CustomUserDetails(memberUser)))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void userCannotAcceptAnotherUsersInvitation() throws Exception {
        HouseholdInvitation inv = createInvitation("outsider@hh.test", Instant.now().plus(5, ChronoUnit.DAYS));

        mockMvc.perform(post("/invitations/" + inv.getId() + "/accept")
                        .with(user(new CustomUserDetails(adminOutsider)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        HouseholdInvitation unchanged = invitationRepository.findById(inv.getId()).orElseThrow();
        assertThat(unchanged.getStatus()).isEqualTo(InvitationStatus.PENDING);
    }

    @Test
    void expiredInvitationCannotBeAccepted() throws Exception {
        HouseholdInvitation expired = createInvitation("outsider@hh.test", Instant.now().minus(1, ChronoUnit.HOURS));

        mockMvc.perform(post("/invitations/" + expired.getId() + "/accept")
                        .with(user(new CustomUserDetails(outsiderUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/invitations"));

        HouseholdInvitation reloaded = invitationRepository.findById(expired.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(InvitationStatus.EXPIRED);
        assertThat(memberRepository.findByHouseholdIdAndUserId(household.getId(), outsiderUser.getId())).isEmpty();
    }

    @Test
    void fullInvitationAcceptLeaveAndRejoinFlowWithoutDuplicateMembers() throws Exception {
        // Owner invites outsider
        mockMvc.perform(post("/households/" + household.getId() + "/invitations")
                        .with(user(new CustomUserDetails(ownerUser)))
                        .with(csrf())
                        .param("email", outsiderUser.getEmail()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/households/" + household.getId()));

        HouseholdInvitation pending = invitationRepository
                .findByHouseholdIdAndInvitedEmailIgnoreCaseAndStatus(
                        household.getId(), outsiderUser.getEmail(), InvitationStatus.PENDING)
                .get(0);

        // Outsider accepts invitation
        mockMvc.perform(post("/invitations/" + pending.getId() + "/accept")
                        .with(user(new CustomUserDetails(outsiderUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/households/" + household.getId()));

        // Outsider can now view household
        mockMvc.perform(get("/households/" + household.getId())
                        .with(user(new CustomUserDetails(outsiderUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("household/detail"));

        // Outsider leaves household
        mockMvc.perform(post("/households/" + household.getId() + "/leave")
                        .with(user(new CustomUserDetails(outsiderUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/households"));

        // Former member can no longer access household
        mockMvc.perform(get("/households/" + household.getId())
                        .with(user(new CustomUserDetails(outsiderUser))))
                .andExpect(status().isForbidden());

        // Re-invite and rejoin -> reactivates existing membership row without duplicate
        HouseholdInvitation secondInv = createInvitation(outsiderUser.getEmail(), Instant.now().plus(3, ChronoUnit.DAYS));
        mockMvc.perform(post("/invitations/" + secondInv.getId() + "/accept")
                        .with(user(new CustomUserDetails(outsiderUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/households/" + household.getId()));

        assertThat(memberRepository.countByHouseholdIdAndStatus(household.getId(), MemberStatus.ACTIVE)).isEqualTo(3L);
    }

    @Test
    void ownerCanLockUnlockAndDeleteHousehold() throws Exception {
        // Lock household -> stays visible in /households and detail page, but blocks edit
        mockMvc.perform(post("/households/" + household.getId() + "/lock")
                        .with(user(new CustomUserDetails(ownerUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/households/" + household.getId()));

        Household locked = householdRepository.findById(household.getId()).orElseThrow();
        assertThat(locked.getStatus()).isEqualTo(HouseholdStatus.LOCKED);

        mockMvc.perform(get("/households/" + household.getId())
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("household/detail"));

        // Member cannot lock or delete household
        mockMvc.perform(post("/households/" + household.getId() + "/delete")
                        .with(user(new CustomUserDetails(memberUser)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Owner unlocks household
        mockMvc.perform(post("/households/" + household.getId() + "/unlock")
                        .with(user(new CustomUserDetails(ownerUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/households/" + household.getId()));

        assertThat(householdRepository.findById(household.getId()).orElseThrow().getStatus())
                .isEqualTo(HouseholdStatus.ACTIVE);

        // Owner deletes household -> disappears & returns 403 on access
        mockMvc.perform(post("/households/" + household.getId() + "/delete")
                        .with(user(new CustomUserDetails(ownerUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/households"));

        assertThat(householdRepository.findById(household.getId()).orElseThrow().getStatus())
                .isEqualTo(HouseholdStatus.DELETED);

        mockMvc.perform(get("/households/" + household.getId())
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isForbidden());
    }

    private User createUser(String email, String fullName, SystemRole role) {
        User u = new User();
        u.setEmail(email);
        u.setFullName(fullName);
        u.setPasswordHash(passwordEncoder.encode("Password123"));
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.saveAndFlush(u);
    }

    private HouseholdInvitation createInvitation(String email, Instant expiresAt) {
        HouseholdInvitation inv = new HouseholdInvitation();
        inv.setHousehold(household);
        inv.setInvitedEmail(email);
        inv.setInvitedRole(HouseholdRole.MEMBER);
        inv.setToken("tok-" + System.nanoTime());
        inv.setStatus(InvitationStatus.PENDING);
        inv.setInvitedBy(ownerUser);
        inv.setExpiresAt(expiresAt);
        return invitationRepository.saveAndFlush(inv);
    }
}
