package com.pawcare.pet;

import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PetAuthorizationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository memberRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerA;
    private User memberA;
    private User ownerB;
    private User adminOutsider;
    private Household hhA;
    private Household hhB;
    private Pet petInA;
    private Pet petInB;

    @BeforeEach
    void setUp() {
        ownerA = createUser("ownerA@pet.test", "Chủ Hộ A", SystemRole.USER);
        memberA = createUser("memberA@pet.test", "Thành Viên A", SystemRole.USER);
        ownerB = createUser("ownerB@pet.test", "Chủ Hộ B", SystemRole.USER);
        adminOutsider = createUser("admin@pet.test", "Quản Trị", SystemRole.ADMIN);

        hhA = createHousehold("Nhà A", ownerA);
        hhB = createHousehold("Nhà B", ownerB);

        addMember(hhA, ownerA, HouseholdRole.OWNER);
        addMember(hhA, memberA, HouseholdRole.MEMBER);
        addMember(hhB, ownerB, HouseholdRole.OWNER);

        petInA = createPet(hhA, "Milo A", PetSpecies.DOG);
        petInB = createPet(hhB, "Luna B", PetSpecies.CAT);
    }

    @Test
    void memberCanRenderPetListWithoutTemplateError() throws Exception {
        mockMvc.perform(get("/pets")
                        .with(user(new CustomUserDetails(ownerA))))
                .andExpect(status().isOk())
                .andExpect(view().name("pet/list"));
    }

    @Test
    void userCanViewPetInOwnHouseholdButCannotViewOrEditPetInOtherHousehold() throws Exception {
        mockMvc.perform(get("/pets/" + petInA.getId())
                        .with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("pet/detail"));

        mockMvc.perform(get("/pets/" + petInB.getId())
                        .with(user(new CustomUserDetails(ownerA))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/pets/" + petInB.getId() + "/edit")
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf())
                        .param("name", "Hacked Pet")
                        .param("species", "CAT"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminOutsideHouseholdCannotAccessPet() throws Exception {
        mockMvc.perform(get("/pets/" + petInA.getId())
                        .with(user(new CustomUserDetails(adminOutsider))))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberCannotCreateEditOrArchivePet() throws Exception {
        mockMvc.perform(get("/pets/new")
                        .with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/pets/" + petInA.getId() + "/edit")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("name", "Member Edit")
                        .param("species", "DOG"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/pets/" + petInA.getId() + "/archive")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerCanCreatePetWithValidImageAndInvalidUploadIsRejected() throws Exception {
        MockMultipartFile validImg = new MockMultipartFile(
                "avatarFile",
                "corgi.png",
                "image/png",
                new byte[]{1, 2, 3, 4}
        );

        mockMvc.perform(multipart("/pets")
                        .file(validImg)
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf())
                        .param("name", "Bông")
                        .param("species", "DOG")
                        .param("breed", "Poodle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/pets/*"));

        assertThat(petRepository.countByHouseholdIdAndStatus(hhA.getId(), PetStatus.ACTIVE)).isEqualTo(2L);

        MockMultipartFile badFile = new MockMultipartFile(
                "avatarFile",
                "exploit.exe",
                "image/png",
                new byte[]{1, 2, 3}
        );

        mockMvc.perform(multipart("/pets")
                        .file(badFile)
                        .with(user(new CustomUserDetails(ownerA)))
                        .with(csrf())
                        .param("name", "Bad Pet")
                        .param("species", "CAT"))
                .andExpect(status().isOk())
                .andExpect(view().name("pet/form"))
                .andExpect(model().attributeHasFieldErrors("petForm", "avatarUrl"));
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

    private Household createHousehold(String name, User creator) {
        Household h = new Household();
        h.setName(name);
        h.setStatus(HouseholdStatus.ACTIVE);
        h.setCreatedBy(creator);
        return householdRepository.saveAndFlush(h);
    }

    private void addMember(Household h, User u, HouseholdRole role) {
        HouseholdMember m = new HouseholdMember();
        m.setHousehold(h);
        m.setUser(u);
        m.setRole(role);
        m.setStatus(MemberStatus.ACTIVE);
        memberRepository.saveAndFlush(m);
    }

    private Pet createPet(Household h, String name, PetSpecies species) {
        Pet p = new Pet();
        p.setHousehold(h);
        p.setName(name);
        p.setSpecies(species);
        p.setGender(PetGender.MALE);
        p.setStatus(PetStatus.ACTIVE);
        return petRepository.saveAndFlush(p);
    }
}
