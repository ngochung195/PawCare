package com.pawcare.health.repository;

import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.entity.HealthSourceType;
import com.pawcare.health.entity.Vaccination;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class HealthRepositoryTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private HealthRecordRepository healthRecordRepository;
    @Autowired
    private VaccinationRepository vaccinationRepository;

    private User owner;
    private Household household;
    private Pet pet;

    @BeforeEach
    void setUp() {
        owner = new User();
        owner.setEmail("health-repo@test.local");
        owner.setPasswordHash("encoded");
        owner.setFullName("Chủ Nuôi Test");
        owner.setRole(SystemRole.USER);
        owner.setStatus(UserStatus.ACTIVE);
        owner = userRepository.save(owner);

        household = new Household();
        household.setName("Gia đình Test");
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setCreatedBy(owner);
        household = householdRepository.save(household);

        pet = new Pet();
        pet.setHousehold(household);
        pet.setName("Milo");
        pet.setSpecies(PetSpecies.DOG);
        pet.setGender(PetGender.MALE);
        pet.setStatus(PetStatus.ACTIVE);
        pet = petRepository.save(pet);
    }

    @Test
    void searchRecordsFiltersByTypeDateRangeKeywordAndStatus() {
        createRecord(HealthRecordType.VET_VISIT, "Khám tổng quát định kỳ", "Kiểm tra răng miệng",
                "Phòng khám PetPro", LocalDate.of(2026, 2, 10), HealthRecordStatus.ACTIVE);
        createRecord(HealthRecordType.ALLERGY, "Dị ứng thịt gà", "Nổi mẩn nhẹ sau khi ăn",
                null, LocalDate.of(2026, 3, 15), HealthRecordStatus.ACTIVE);
        createRecord(HealthRecordType.VET_VISIT, "Hồ sơ cũ đã lưu trữ", "Đã đóng",
                "PetCare Clinic", LocalDate.of(2026, 1, 5), HealthRecordStatus.ARCHIVED);

        List<HealthRecord> activeAll = healthRecordRepository.searchRecords(
                pet.getId(), HealthRecordStatus.ACTIVE, null, null, null, null
        );
        assertThat(activeAll).hasSize(2);
        assertThat(activeAll.get(0).getTitle()).isEqualTo("Dị ứng thịt gà");

        List<HealthRecord> onlyAllergy = healthRecordRepository.searchRecords(
                pet.getId(), HealthRecordStatus.ACTIVE, HealthRecordType.ALLERGY, null, null, null
        );
        assertThat(onlyAllergy).hasSize(1);
        assertThat(onlyAllergy.get(0).getRecordType()).isEqualTo(HealthRecordType.ALLERGY);

        List<HealthRecord> dateFiltered = healthRecordRepository.searchRecords(
                pet.getId(), HealthRecordStatus.ACTIVE, null,
                LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28), null
        );
        assertThat(dateFiltered).hasSize(1);
        assertThat(dateFiltered.get(0).getTitle()).isEqualTo("Khám tổng quát định kỳ");

        List<HealthRecord> keywordFiltered = healthRecordRepository.searchRecords(
                pet.getId(), HealthRecordStatus.ACTIVE, null, null, null, "petpro"
        );
        assertThat(keywordFiltered).hasSize(1);
        assertThat(keywordFiltered.get(0).getSourceName()).isEqualTo("Phòng khám PetPro");

        List<HealthRecord> archivedOnly = healthRecordRepository.searchRecords(
                pet.getId(), HealthRecordStatus.ARCHIVED, null, null, null, null
        );
        assertThat(archivedOnly).hasSize(1);
        assertThat(archivedOnly.get(0).getTitle()).isEqualTo("Hồ sơ cũ đã lưu trữ");
    }

    @Test
    void findVaccinationsReturnsNewestVaccinatedDateFirst() {
        createVaccination("Vắc-xin 7 bệnh mũi 1", LocalDate.of(2026, 1, 10), HealthRecordStatus.ACTIVE);
        createVaccination("Vắc-xin phòng dại Rabisin", LocalDate.of(2026, 4, 20), HealthRecordStatus.ACTIVE);
        createVaccination("Mũi tiêm lưu trữ", LocalDate.of(2025, 12, 1), HealthRecordStatus.ARCHIVED);

        List<Vaccination> active = vaccinationRepository.findByPetIdAndStatusWithCreator(
                pet.getId(), HealthRecordStatus.ACTIVE
        );
        assertThat(active).hasSize(2);
        assertThat(active.get(0).getVaccineName()).isEqualTo("Vắc-xin phòng dại Rabisin");
        assertThat(active.get(1).getVaccineName()).isEqualTo("Vắc-xin 7 bệnh mũi 1");
    }

    private void createRecord(
            HealthRecordType type,
            String title,
            String desc,
            String sourceName,
            LocalDate visitDate,
            HealthRecordStatus status
    ) {
        HealthRecord hr = new HealthRecord();
        hr.setHousehold(household);
        hr.setPet(pet);
        hr.setRecordType(type);
        hr.setTitle(title);
        hr.setDescription(desc);
        hr.setSourceType(HealthSourceType.VET_CLINIC);
        hr.setSourceName(sourceName);
        hr.setVisitDate(visitDate);
        hr.setRecordedAt(Instant.now());
        hr.setStatus(status);
        hr.setCreatedBy(owner);
        healthRecordRepository.save(hr);
    }

    private void createVaccination(String vaccineName, LocalDate vaccinatedDate, HealthRecordStatus status) {
        Vaccination v = new Vaccination();
        v.setHousehold(household);
        v.setPet(pet);
        v.setVaccineName(vaccineName);
        v.setVaccinatedDate(vaccinatedDate);
        v.setSourceType(HealthSourceType.VET_CLINIC);
        v.setStatus(status);
        v.setCreatedBy(owner);
        vaccinationRepository.save(v);
    }
}
