package com.pawcare.health;

import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.entity.HealthSourceType;
import com.pawcare.health.entity.Vaccination;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.health.repository.VaccinationRepository;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class HealthAuthorizationIntegrationTest {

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
    private HealthRecordRepository healthRecordRepository;
    @Autowired
    private VaccinationRepository vaccinationRepository;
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
    private HealthRecord recordInA;
    private Vaccination vaccinationInA;

    @BeforeEach
    void setUp() {
        ownerA = createUser("ownerA@health.test", "Chủ Hộ A", SystemRole.USER);
        memberA = createUser("memberA@health.test", "Thành Viên A", SystemRole.USER);
        ownerB = createUser("ownerB@health.test", "Chủ Hộ B", SystemRole.USER);
        adminOutsider = createUser("admin@health.test", "Quản Trị", SystemRole.ADMIN);

        hhA = createHousehold("Nhà A", ownerA);
        hhB = createHousehold("Nhà B", ownerB);

        addMember(hhA, ownerA, HouseholdRole.OWNER);
        addMember(hhA, memberA, HouseholdRole.MEMBER);
        addMember(hhB, ownerB, HouseholdRole.OWNER);

        petInA = createPet(hhA, "Milo A", PetSpecies.DOG, ownerA);
        petInB = createPet(hhB, "Luna B", PetSpecies.CAT, ownerB);

        recordInA = new HealthRecord();
        recordInA.setHousehold(hhA);
        recordInA.setPet(petInA);
        recordInA.setRecordType(HealthRecordType.VET_VISIT);
        recordInA.setTitle("Khám tổng quát đầu năm");
        recordInA.setDescription("Sức khỏe ổn định, cân nặng tốt");
        recordInA.setSourceType(HealthSourceType.VET_CLINIC);
        recordInA.setSourceName("Phòng khám PetCare");
        recordInA.setVisitDate(LocalDate.now().minusDays(10));
        recordInA.setRecordedAt(Instant.parse("2026-01-10T08:00:00Z"));
        recordInA.setStatus(HealthRecordStatus.ACTIVE);
        recordInA.setCreatedBy(ownerA);
        recordInA = healthRecordRepository.save(recordInA);

        vaccinationInA = new Vaccination();
        vaccinationInA.setHousehold(hhA);
        vaccinationInA.setPet(petInA);
        vaccinationInA.setVaccineName("Vắc-xin 7 bệnh");
        vaccinationInA.setVaccinatedDate(LocalDate.now().minusDays(20));
        vaccinationInA.setNextDueDate(LocalDate.now().plusDays(10));
        vaccinationInA.setClinicName("PetHealth Clinic");
        vaccinationInA.setSourceType(HealthSourceType.VET_CLINIC);
        vaccinationInA.setStatus(HealthRecordStatus.ACTIVE);
        vaccinationInA.setCreatedBy(ownerA);
        vaccinationInA = vaccinationRepository.save(vaccinationInA);
    }

    @Test
    void householdMemberCanRenderAllHealthViewsWithoutTemplateError() throws Exception {
        mockMvc.perform(get("/pets/" + petInA.getId() + "/health")
                        .with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("health/overview"));

        mockMvc.perform(get("/pets/" + petInA.getId() + "/health/records")
                        .with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("health/records"));

        mockMvc.perform(get("/pets/" + petInA.getId() + "/health/records/new")
                        .with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("health/record-form"));

        mockMvc.perform(get("/pets/" + petInA.getId() + "/health/records/" + recordInA.getId())
                        .with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("health/record-detail"));

        mockMvc.perform(get("/pets/" + petInA.getId() + "/health/vaccinations")
                        .with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("health/vaccinations"));

        mockMvc.perform(get("/pets/" + petInA.getId() + "/health/vaccinations/new")
                        .with(user(new CustomUserDetails(memberA))))
                .andExpect(status().isOk())
                .andExpect(view().name("health/vaccination-form"));
    }

    @Test
    void outsiderAndAdminOutsideHouseholdCannotAccessPetHealth() throws Exception {
        // Owner B cannot view or mutate Pet A's health
        mockMvc.perform(get("/pets/" + petInA.getId() + "/health")
                        .with(user(new CustomUserDetails(ownerB))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/pets/" + petInA.getId() + "/health/records/" + recordInA.getId())
                        .with(user(new CustomUserDetails(ownerB))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/pets/" + petInA.getId() + "/health/records")
                        .with(user(new CustomUserDetails(ownerB)))
                        .with(csrf())
                        .param("recordType", "VET_VISIT")
                        .param("title", "Truy cập trái phép")
                        .param("description", "Không hợp lệ")
                        .param("sourceType", "OWNER")
                        .param("visitDate", LocalDate.now().toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/pets/" + petInA.getId() + "/health/vaccinations/" + vaccinationInA.getId() + "/archive")
                        .with(user(new CustomUserDetails(ownerB)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Admin outside Household A cannot bypass household access guard
        mockMvc.perform(get("/pets/" + petInA.getId() + "/health")
                        .with(user(new CustomUserDetails(adminOutsider))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/pets/" + petInA.getId() + "/health/vaccinations")
                        .with(user(new CustomUserDetails(adminOutsider))))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidDatesAndBlankFieldsAreRejectedByValidation() throws Exception {
        // Future visitDate
        mockMvc.perform(post("/pets/" + petInA.getId() + "/health/records")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("recordType", "VET_VISIT")
                        .param("title", "Khám tương lai")
                        .param("description", "Không hợp lệ")
                        .param("sourceType", "OWNER")
                        .param("visitDate", LocalDate.now().plusDays(3).toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("health/record-form"))
                .andExpect(model().attributeHasFieldErrors("recordForm", "visitDate"));

        // followUpDate before visitDate
        mockMvc.perform(post("/pets/" + petInA.getId() + "/health/records")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("recordType", "VET_VISIT")
                        .param("title", "Ngày tái khám ngược")
                        .param("description", "Không hợp lệ")
                        .param("sourceType", "OWNER")
                        .param("visitDate", LocalDate.now().minusDays(2).toString())
                        .param("followUpDate", LocalDate.now().minusDays(5).toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("health/record-form"))
                .andExpect(model().attributeHasFieldErrors("recordForm", "followUpDate"));

        // Vaccination with nextDueDate before vaccinatedDate
        mockMvc.perform(post("/pets/" + petInA.getId() + "/health/vaccinations")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("vaccineName", "Vắc-xin dại")
                        .param("vaccinatedDate", LocalDate.now().minusDays(1).toString())
                        .param("nextDueDate", LocalDate.now().minusDays(10).toString())
                        .param("sourceType", "VET_CLINIC"))
                .andExpect(status().isOk())
                .andExpect(view().name("health/vaccination-form"))
                .andExpect(model().attributeHasFieldErrors("vaccinationForm", "nextDueDate"));
    }

    @Test
    void memberCanCreateUpdateArchiveRestoreRecordWithoutLosingAuditHistory() throws Exception {
        Instant originalRecordedAt = recordInA.getRecordedAt();
        Long originalCreatorId = recordInA.getCreatedBy().getId();

        // Update existing record as memberA
        mockMvc.perform(post("/pets/" + petInA.getId() + "/health/records/" + recordInA.getId() + "/edit")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("recordType", "VET_VISIT")
                        .param("title", "Khám tổng quát đầu năm (đã bổ sung)")
                        .param("description", "Bổ sung kết quả xét nghiệm máu bình thường")
                        .param("sourceType", "VET_CLINIC")
                        .param("sourceName", "Phòng khám PetCare")
                        .param("visitDate", recordInA.getVisitDate().toString()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pets/" + petInA.getId() + "/health/records/" + recordInA.getId()));

        HealthRecord reloaded = healthRecordRepository.findById(recordInA.getId()).orElseThrow();
        assertThat(reloaded.getTitle()).isEqualTo("Khám tổng quát đầu năm (đã bổ sung)");
        assertThat(reloaded.getRecordedAt()).isEqualTo(originalRecordedAt);
        assertThat(reloaded.getCreatedBy().getId()).isEqualTo(originalCreatorId);

        // Archive and restore
        mockMvc.perform(post("/pets/" + petInA.getId() + "/health/records/" + recordInA.getId() + "/archive")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(healthRecordRepository.findById(recordInA.getId()).orElseThrow().getStatus())
                .isEqualTo(HealthRecordStatus.ARCHIVED);

        mockMvc.perform(post("/pets/" + petInA.getId() + "/health/records/" + recordInA.getId() + "/restore")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(healthRecordRepository.findById(recordInA.getId()).orElseThrow().getStatus())
                .isEqualTo(HealthRecordStatus.ACTIVE);

        // Create a new vaccination
        mockMvc.perform(post("/pets/" + petInA.getId() + "/health/vaccinations")
                        .with(user(new CustomUserDetails(memberA)))
                        .with(csrf())
                        .param("vaccineName", "Vắc-xin dại Rabisin")
                        .param("vaccinatedDate", LocalDate.now().minusDays(1).toString())
                        .param("nextDueDate", LocalDate.now().plusMonths(12).toString())
                        .param("clinicName", "PetPro")
                        .param("sourceType", "VET_CLINIC"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/pets/*/health/vaccinations"));

        assertThat(vaccinationRepository.findByPetIdAndStatusWithCreator(petInA.getId(), HealthRecordStatus.ACTIVE))
                .hasSize(2);
    }

    private User createUser(String email, String fullName, SystemRole role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.save(u);
    }

    private Household createHousehold(String name, User creator) {
        Household hh = new Household();
        hh.setName(name);
        hh.setStatus(HouseholdStatus.ACTIVE);
        hh.setCreatedBy(creator);
        return householdRepository.save(hh);
    }

    private void addMember(Household hh, User u, HouseholdRole role) {
        HouseholdMember m = new HouseholdMember();
        m.setHousehold(hh);
        m.setUser(u);
        m.setRole(role);
        m.setStatus(MemberStatus.ACTIVE);
        m.setJoinedAt(Instant.now());
        memberRepository.save(m);
    }

    private Pet createPet(Household hh, String name, PetSpecies species, User creator) {
        Pet p = new Pet();
        p.setHousehold(hh);
        p.setName(name);
        p.setSpecies(species);
        p.setGender(PetGender.MALE);
        p.setStatus(PetStatus.ACTIVE);
        return petRepository.save(p);
    }
}
