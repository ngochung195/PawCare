package com.pawcare.admin;

import com.pawcare.admin.service.AdminUserService;
import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.entity.HealthSourceType;
import com.pawcare.health.repository.HealthRecordRepository;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminModuleSecurityAndIntegrationTest {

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
    private HealthRecordRepository healthRecordRepository;
    @Autowired
    private AdminUserService adminUserService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User adminUser;
    private User userA;
    private User userB;
    private Household householdA;
    private Household householdB;
    private Pet petA;
    private Pet petB;

    @BeforeEach
    void setUp() {
        adminUser = createUser("admin-sec@test.local", "Quản Trị Tổng", SystemRole.ADMIN, UserStatus.ACTIVE);
        userA = createUser("usera-sec@test.local", "Người Dùng A", SystemRole.USER, UserStatus.ACTIVE);
        userB = createUser("userb-sec@test.local", "Người Dùng B", SystemRole.USER, UserStatus.ACTIVE);

        householdA = createHousehold("Nhà A Bảo Mật", userA);
        addMember(householdA, userA, HouseholdRole.OWNER);
        petA = createPet(householdA, "Cún A", "SECRET_NOTE_A");

        householdB = createHousehold("Nhà B Riêng Tư", userB);
        addMember(householdB, userB, HouseholdRole.OWNER);
        petB = createPet(householdB, "Mèo B", "SECRET_NOTE_B");

        HealthRecord hrB = new HealthRecord();
        hrB.setHousehold(householdB);
        hrB.setPet(petB);
        hrB.setRecordType(HealthRecordType.ALLERGY);
        hrB.setTitle("SECRET_MEDICAL_B");
        hrB.setDescription("SECRET_MEDICAL_DESC_B");
        hrB.setSourceType(HealthSourceType.OWNER);
        hrB.setVisitDate(LocalDate.now());
        hrB.setRecordedAt(Instant.now());
        hrB.setStatus(HealthRecordStatus.ACTIVE);
        hrB.setCreatedBy(userB);
        healthRecordRepository.save(hrB);
    }

    @Test
    void checkpoint1_unauthenticatedUsersAreRedirectedToLoginForAllAdminEndpoints() throws Exception {
        List<String> adminUrls = List.of(
                "/admin",
                "/admin/users",
                "/admin/users/" + userA.getId(),
                "/admin/households",
                "/admin/households/" + householdA.getId(),
                "/admin/pets",
                "/admin/pets/" + petA.getId(),
                "/admin/audit-logs",
                "/admin/monitoring",
                "/admin/monitoring/health"
        );

        for (String url : adminUrls) {
            mockMvc.perform(get(url))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }
    }

    @Test
    void checkpoint2And5And8_regularUserIsForbiddenOnAllAdminEndpointsAndServiceLayer() throws Exception {
        List<String> adminGetUrls = List.of(
                "/admin",
                "/admin/users",
                "/admin/users/" + userA.getId(),
                "/admin/households",
                "/admin/households/" + householdA.getId(),
                "/admin/pets",
                "/admin/pets/" + petA.getId(),
                "/admin/audit-logs",
                "/admin/monitoring",
                "/admin/monitoring/health"
        );

        for (String url : adminGetUrls) {
            mockMvc.perform(get(url).with(user(new CustomUserDetails(userA))))
                    .andExpect(status().isForbidden());
        }

        // Direct POST calls by regular user (including self-promotion attempt) are forbidden
        mockMvc.perform(post("/admin/users/{id}/role", userA.getId())
                        .param("role", "ADMIN")
                        .with(user(new CustomUserDetails(userA)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/admin/users/{id}/lock", adminUser.getId())
                        .with(user(new CustomUserDetails(userA)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Service-level @PreAuthorize blocks non-admin invocation directly
        CustomUserDetails userDetails = new CustomUserDetails(userA);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities())
        );
        try {
            assertThatThrownBy(() -> adminUserService.updateUserRole(userA.getId(), userA.getId(), SystemRole.ADMIN))
                    .isInstanceOf(AccessDeniedException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void checkpoint3And10_adminAccessesAllScreensCleanlyWithoutLeakingPrivateData() throws Exception {
        mockMvc.perform(get("/admin").with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("SECRET_MEDICAL_DESC_B"))));

        mockMvc.perform(get("/admin/users").with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/users/{id}", userB.getId()).with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(userB.getPasswordHash()))));

        mockMvc.perform(get("/admin/households/{id}", householdB.getId()).with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("SECRET_MEDICAL_B"))))
                .andExpect(content().string(not(containsString("SECRET_MEDICAL_DESC_B"))));

        mockMvc.perform(get("/admin/pets/{id}", petB.getId()).with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("SECRET_NOTE_B"))))
                .andExpect(content().string(not(containsString("SECRET_MEDICAL_B"))));

        mockMvc.perform(get("/admin/audit-logs").with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/monitoring").with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("jdbc:"))));
    }

    @Test
    void checkpoint4_urlIdTamperingReturnsNotFoundCleanly() throws Exception {
        for (String badUrl : List.of(
                "/admin/users/0",
                "/admin/users/-5",
                "/admin/users/999999",
                "/admin/households/0",
                "/admin/households/999999",
                "/admin/pets/0",
                "/admin/pets/999999",
                "/admin/audit-logs/999999"
        )) {
            mockMvc.perform(get(badUrl).with(user(new CustomUserDetails(adminUser))))
                    .andExpect(status().isNotFound());
        }
    }

    @Test
    void checkpoint6And7_lockedSessionInvalidatedAndLastAdminProtected() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/login")
                        .param("email", userA.getEmail())
                        .param("password", "Password123!")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        MockHttpSession sessionA = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(sessionA).isNotNull();

        // Admin locks userA
        mockMvc.perform(post("/admin/users/{id}/lock", userA.getId())
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        // Active session is immediately revoked
        mockMvc.perform(get("/dashboard").session(sessionA))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?locked=true"));
        assertThat(sessionA.isInvalid()).isTrue();

        // Last active admin cannot be locked or demoted
        mockMvc.perform(post("/admin/users/{id}/lock", adminUser.getId())
                        .with(user(new CustomUserDetails(adminUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(userRepository.findById(adminUser.getId()).orElseThrow().getStatus())
                .isEqualTo(UserStatus.ACTIVE);
    }

    @Test
    void checkpoint9_crossHouseholdIsolationAndUserDashboardRemainIntact() throws Exception {
        // User A cannot view User B's pet
        mockMvc.perform(get("/pets/{id}", petB.getId())
                        .with(user(new CustomUserDetails(userA))))
                .andExpect(status().isForbidden());

        // User A's own dashboard works normally and does not leak Household B
        mockMvc.perform(get("/dashboard")
                        .with(user(new CustomUserDetails(userA))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nhà A Bảo Mật")))
                .andExpect(content().string(not(containsString("Nhà B Riêng Tư"))));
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

    private Household createHousehold(String name, User creator) {
        Household h = new Household();
        h.setName(name);
        h.setStatus(HouseholdStatus.ACTIVE);
        h.setCreatedBy(creator);
        return householdRepository.save(h);
    }

    private void addMember(Household household, User user, HouseholdRole role) {
        HouseholdMember hm = new HouseholdMember();
        hm.setHousehold(household);
        hm.setUser(user);
        hm.setRole(role);
        householdMemberRepository.save(hm);
    }

    private Pet createPet(Household household, String name, String privateNotes) {
        Pet p = new Pet();
        p.setHousehold(household);
        p.setName(name);
        p.setSpecies(PetSpecies.DOG);
        p.setGender(PetGender.MALE);
        p.setNotes(privateNotes);
        p.setStatus(PetStatus.ACTIVE);
        return petRepository.save(p);
    }
}
