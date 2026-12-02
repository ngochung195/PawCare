package com.pawcare.admin;

import com.pawcare.admin.dto.AdminPetDetailDto;
import com.pawcare.admin.dto.AdminPetListItemDto;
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
import org.springframework.data.domain.Page;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminPetManagementIntegrationTest {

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
    private PasswordEncoder passwordEncoder;

    private User adminUser;
    private User ownerUser;
    private Household householdOne;
    private Household householdTwo;
    private Pet petDog;
    private Pet petCat;
    private Pet petHamster;

    @BeforeEach
    void setUp() {
        adminUser = createUser("admin-pet@test.local", "Quản Trị Thú Cưng", SystemRole.ADMIN, UserStatus.ACTIVE);
        ownerUser = createUser("owner-pet@test.local", "Chủ Thú Cưng", SystemRole.USER, UserStatus.ACTIVE);

        householdOne = createHousehold("Nhà Cún Kẹo", ownerUser);
        addMember(householdOne, ownerUser, HouseholdRole.OWNER);

        householdTwo = createHousehold("Nhà Hamster Bông", ownerUser);
        addMember(householdTwo, ownerUser, HouseholdRole.OWNER);

        petDog = new Pet();
        petDog.setHousehold(householdOne);
        petDog.setName("Kẹo");
        petDog.setAvatarUrl("/images/pets/Pomeranian.jpg");
        petDog.setSpecies(PetSpecies.DOG);
        petDog.setBreed("Pomeranian");
        petDog.setGender(PetGender.MALE);
        petDog.setBirthDate(LocalDate.now().minusYears(2));
        petDog.setWeightKg(new BigDecimal("3.40"));
        petDog.setCoatColor("Vàng kem");
        petDog.setDescription("Năng động và thân thiện");
        petDog.setNotes("PRIVATE_CARETAKER_NOTE_DO_NOT_SHOW");
        petDog.setStatus(PetStatus.ACTIVE);
        petDog = petRepository.save(petDog);

        HealthRecord hr = new HealthRecord();
        hr.setHousehold(householdOne);
        hr.setPet(petDog);
        hr.setRecordType(HealthRecordType.ALLERGY);
        hr.setTitle("PRIVATE_PET_HEALTH_RECORD_TITLE");
        hr.setDescription("PRIVATE_PET_HEALTH_RECORD_DETAIL");
        hr.setSourceType(HealthSourceType.OWNER);
        hr.setVisitDate(LocalDate.now());
        hr.setRecordedAt(Instant.now());
        hr.setStatus(HealthRecordStatus.ACTIVE);
        hr.setCreatedBy(ownerUser);
        healthRecordRepository.save(hr);

        petCat = new Pet();
        petCat.setHousehold(householdOne);
        petCat.setName("Mimi");
        petCat.setSpecies(PetSpecies.CAT);
        petCat.setBreed("Anh lông ngắn");
        petCat.setGender(PetGender.FEMALE);
        petCat.setStatus(PetStatus.ACTIVE);
        petCat = petRepository.save(petCat);

        petHamster = new Pet();
        petHamster.setHousehold(householdTwo);
        petHamster.setName("Bông");
        petHamster.setSpecies(PetSpecies.HAMSTER);
        petHamster.setBreed("Winter White");
        petHamster.setGender(PetGender.FEMALE);
        petHamster.setStatus(PetStatus.ACTIVE);
        petHamster = petRepository.save(petHamster);
    }

    @Test
    @SuppressWarnings("unchecked")
    void adminCanListSearchFilterSortAndPaginatePets() throws Exception {
        // Paginated list (size=2 across 3 pets -> 2 pages)
        MvcResult page0Result = mockMvc.perform(get("/admin/pets")
                        .param("sort", "id_asc")
                        .param("page", "0")
                        .param("size", "2")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/pets"))
                .andReturn();

        Page<AdminPetListItemDto> page0 =
                (Page<AdminPetListItemDto>) page0Result.getModelAndView().getModel().get("petsPage");
        assertThat(page0.getTotalElements()).isEqualTo(3L);
        assertThat(page0.getTotalPages()).isEqualTo(2);
        assertThat(page0.getContent()).hasSize(2);

        // Search by name
        MvcResult searchResult = mockMvc.perform(get("/admin/pets")
                        .param("q", "Mimi")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andReturn();

        Page<AdminPetListItemDto> searchPage =
                (Page<AdminPetListItemDto>) searchResult.getModelAndView().getModel().get("petsPage");
        assertThat(searchPage.getTotalElements()).isEqualTo(1L);
        assertThat(searchPage.getContent().get(0).id()).isEqualTo(petCat.getId());

        // Filter by species + household
        MvcResult filterResult = mockMvc.perform(get("/admin/pets")
                        .param("species", "HAMSTER")
                        .param("householdId", String.valueOf(householdTwo.getId()))
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andReturn();

        Page<AdminPetListItemDto> filterPage =
                (Page<AdminPetListItemDto>) filterResult.getModelAndView().getModel().get("petsPage");
        assertThat(filterPage.getTotalElements()).isEqualTo(1L);
        assertThat(filterPage.getContent().get(0).id()).isEqualTo(petHamster.getId());
    }

    @Test
    void adminCanViewPetDetailWithoutLeakingPrivateNotesOrHealthRecords() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin/pets/{id}", petDog.getId())
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/pet-detail"))
                .andExpect(content().string(containsString("Kẹo")))
                .andExpect(content().string(containsString("Pomeranian")))
                .andExpect(content().string(containsString("Nhà Cún Kẹo")))
                .andExpect(content().string(containsString("3.4 kg")))
                .andExpect(content().string(not(containsString("PRIVATE_CARETAKER_NOTE_DO_NOT_SHOW"))))
                .andExpect(content().string(not(containsString("PRIVATE_PET_HEALTH_RECORD_TITLE"))))
                .andExpect(content().string(not(containsString("PRIVATE_PET_HEALTH_RECORD_DETAIL"))))
                .andReturn();

        AdminPetDetailDto detail = (AdminPetDetailDto) result.getModelAndView().getModel().get("pet");
        assertThat(detail.id()).isEqualTo(petDog.getId());
        assertThat(detail.householdId()).isEqualTo(householdOne.getId());
        assertThat(detail.ageLabel()).contains("2 tuổi");
    }

    @Test
    void nonexistentPetReturnsNotFound() throws Exception {
        mockMvc.perform(get("/admin/pets/{id}", 999999L)
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isNotFound());
    }

    @Test
    void normalUserCannotAccessAdminPetsAndUserPetModuleRemainsUnaffected() throws Exception {
        mockMvc.perform(get("/admin/pets")
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/pets/{id}", petDog.getId())
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isForbidden());

        // User pet list & detail continue working normally
        mockMvc.perform(get("/pets")
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/pets/{id}", petDog.getId())
                        .with(user(new CustomUserDetails(ownerUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Kẹo")));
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
}
