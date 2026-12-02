package com.pawcare.admin;

import com.pawcare.admin.dto.AdminUserDetailDto;
import com.pawcare.admin.dto.AdminUserListItemDto;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminUserManagementIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository householdMemberRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User adminUser;
    private User memberUser;
    private User lockedUser;
    private Household household;
    private Pet pet;

    @BeforeEach
    void setUp() {
        adminUser = createUser("admin-um@test.local", "Quản Trị Chính", SystemRole.ADMIN, UserStatus.ACTIVE);
        memberUser = createUser("member-um@test.local", "Nguyễn Minh An", SystemRole.USER, UserStatus.ACTIVE);
        lockedUser = createUser("locked-um@test.local", "Trần Tài Khoản Khóa", SystemRole.USER, UserStatus.LOCKED);

        household = new Household();
        household.setName("Nhà Minh An");
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setCreatedBy(memberUser);
        household = householdRepository.save(household);

        HouseholdMember membership = new HouseholdMember();
        membership.setHousehold(household);
        membership.setUser(memberUser);
        membership.setRole(HouseholdRole.OWNER);
        householdMemberRepository.save(membership);

        pet = new Pet();
        pet.setHousehold(household);
        pet.setName("Bông");
        pet.setSpecies(PetSpecies.DOG);
        pet.setGender(PetGender.FEMALE);
        pet.setStatus(PetStatus.ACTIVE);
        pet = petRepository.save(pet);
    }

    @Test
    @SuppressWarnings("unchecked")
    void adminCanSearchFilterSortAndPaginateUsers() throws Exception {
        // Search by keyword
        MvcResult searchResult = mockMvc.perform(get("/admin/users")
                        .param("q", "Minh An")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users"))
                .andReturn();

        Page<AdminUserListItemDto> searchPage =
                (Page<AdminUserListItemDto>) searchResult.getModelAndView().getModel().get("usersPage");
        assertThat(searchPage.getTotalElements()).isEqualTo(1L);
        assertThat(searchPage.getContent().get(0).email()).isEqualTo("member-um@test.local");

        // Filter by role & status
        MvcResult filterResult = mockMvc.perform(get("/admin/users")
                        .param("role", "USER")
                        .param("status", "LOCKED")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andReturn();

        Page<AdminUserListItemDto> filterPage =
                (Page<AdminUserListItemDto>) filterResult.getModelAndView().getModel().get("usersPage");
        assertThat(filterPage.getTotalElements()).isEqualTo(1L);
        assertThat(filterPage.getContent().get(0).email()).isEqualTo("locked-um@test.local");

        // Pagination (size=2 across 3 users -> 2 pages)
        MvcResult page0Result = mockMvc.perform(get("/admin/users")
                        .param("sort", "id_asc")
                        .param("page", "0")
                        .param("size", "2")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andReturn();

        Page<AdminUserListItemDto> page0 =
                (Page<AdminUserListItemDto>) page0Result.getModelAndView().getModel().get("usersPage");
        assertThat(page0.getTotalElements()).isEqualTo(3L);
        assertThat(page0.getTotalPages()).isEqualTo(2);
        assertThat(page0.getContent()).hasSize(2);
        assertThat(page0.getContent().get(0).id()).isLessThan(page0.getContent().get(1).id());
    }

    @Test
    void adminCanViewUserDetailWithHouseholdsAndPetsCountWithoutLeakingPasswordHash() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin/users/{id}", memberUser.getId())
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/user-detail"))
                .andExpect(content().string(containsString("Nhà Minh An")))
                .andExpect(content().string(not(containsString(memberUser.getPasswordHash()))))
                .andReturn();

        AdminUserDetailDto detail = (AdminUserDetailDto) result.getModelAndView().getModel().get("userDetail");
        assertThat(detail.id()).isEqualTo(memberUser.getId());
        assertThat(detail.households()).hasSize(1);
        assertThat(detail.households().get(0).householdRole()).isEqualTo(HouseholdRole.OWNER);
        assertThat(detail.relatedPetsCount()).isEqualTo(1L);
    }

    @Test
    void lockingUserPreservesDataInvalidatesActiveSessionAndUnlockRestoresAccess() throws Exception {
        // 1. User logs in and establishes an active session
        MvcResult loginResult = mockMvc.perform(post("/login")
                        .param("email", memberUser.getEmail())
                        .param("password", "Password123!")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pets"))
                .andReturn();

        MockHttpSession memberSession = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(memberSession).isNotNull();

        // Confirm active session can access /dashboard
        mockMvc.perform(get("/dashboard").session(memberSession))
                .andExpect(status().isOk());

        // 2. Admin locks the user
        mockMvc.perform(post("/admin/users/{id}/lock", memberUser.getId())
                        .param("returnTo", "detail")
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users/" + memberUser.getId()))
                .andExpect(flash().attributeExists("successMessage"));

        User lockedInDb = userRepository.findById(memberUser.getId()).orElseThrow();
        assertThat(lockedInDb.getStatus()).isEqualTo(UserStatus.LOCKED);

        // Related household & pet data remain untouched (no hard delete)
        assertThat(householdRepository.findById(household.getId())).isPresent();
        assertThat(petRepository.findById(pet.getId())).isPresent();

        // 3. Locked user's existing active session is immediately rejected & invalidated
        mockMvc.perform(get("/dashboard").session(memberSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?locked=true"));
        assertThat(memberSession.isInvalid()).isTrue();

        // 4. Admin unlocks the user
        mockMvc.perform(post("/admin/users/{id}/unlock", memberUser.getId())
                        .param("returnTo", "detail")
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users/" + memberUser.getId()))
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(userRepository.findById(memberUser.getId()).orElseThrow().getStatus())
                .isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void cannotLockSelfOrLockOrDemoteLastActiveAdmin() throws Exception {
        // Cannot lock self
        mockMvc.perform(post("/admin/users/{id}/lock", adminUser.getId())
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(userRepository.findById(adminUser.getId()).orElseThrow().getStatus())
                .isEqualTo(UserStatus.ACTIVE);

        // Cannot demote self / last active admin
        mockMvc.perform(post("/admin/users/{id}/role", adminUser.getId())
                        .param("role", "USER")
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(userRepository.findById(adminUser.getId()).orElseThrow().getRole())
                .isEqualTo(SystemRole.ADMIN);

        // Even with a second LOCKED admin, the sole ACTIVE admin cannot be locked or demoted
        User secondLockedAdmin = createUser("admin2-locked@test.local", "Admin Bị Khóa", SystemRole.ADMIN, UserStatus.LOCKED);
        mockMvc.perform(post("/admin/users/{id}/role", adminUser.getId())
                        .param("role", "USER")
                        .with(user(new CustomUserDetails(secondLockedAdmin)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(userRepository.findById(adminUser.getId()).orElseThrow().getRole())
                .isEqualTo(SystemRole.ADMIN);
    }

    @Test
    void adminCanPromoteActiveUserAndDemoteAnotherAdminWhenMultipleActiveAdminsExist() throws Exception {
        // Cannot promote a LOCKED user to ADMIN
        mockMvc.perform(post("/admin/users/{id}/role", lockedUser.getId())
                        .param("role", "ADMIN")
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("errorMessage"));

        assertThat(userRepository.findById(lockedUser.getId()).orElseThrow().getRole())
                .isEqualTo(SystemRole.USER);

        // Promote active memberUser to ADMIN
        mockMvc.perform(post("/admin/users/{id}/role", memberUser.getId())
                        .param("role", "ADMIN")
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(userRepository.findById(memberUser.getId()).orElseThrow().getRole())
                .isEqualTo(SystemRole.ADMIN);

        // Now there are 2 active admins, so adminUser can demote memberUser back to USER
        mockMvc.perform(post("/admin/users/{id}/role", memberUser.getId())
                        .param("role", "USER")
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(userRepository.findById(memberUser.getId()).orElseThrow().getRole())
                .isEqualTo(SystemRole.USER);
    }

    @Test
    void normalUserCannotAccessAdminUserEndpointsOrSelfPromote() throws Exception {
        mockMvc.perform(get("/admin/users")
                        .with(user(new CustomUserDetails(memberUser))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/users/{id}", memberUser.getId())
                        .with(user(new CustomUserDetails(memberUser))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/admin/users/{id}/role", memberUser.getId())
                        .param("role", "ADMIN")
                        .with(user(new CustomUserDetails(memberUser)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/admin/users/{id}/lock", adminUser.getId())
                        .with(user(new CustomUserDetails(memberUser)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        assertThat(userRepository.findById(memberUser.getId()).orElseThrow().getRole())
                .isEqualTo(SystemRole.USER);
        assertThat(userRepository.findById(adminUser.getId()).orElseThrow().getStatus())
                .isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void nonexistentUserIdReturnsNotFound() throws Exception {
        mockMvc.perform(get("/admin/users/{id}", 999999L)
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isNotFound());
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
