package com.pawcare.health.service;

import com.pawcare.health.dto.HealthOverviewDto;
import com.pawcare.health.dto.HealthRecordDto;
import com.pawcare.health.dto.HealthRecordForm;
import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.entity.HealthSourceType;
import com.pawcare.health.entity.Vaccination;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.health.repository.VaccinationRepository;
import com.pawcare.household.entity.Household;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HealthTimelineServiceTest {

    @Mock
    private HealthRecordRepository healthRecordRepository;
    @Mock
    private VaccinationRepository vaccinationRepository;
    @Mock
    private PetRepository petRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private HouseholdAccessGuard accessGuard;

    @InjectMocks
    private HealthTimelineService healthTimelineService;

    @InjectMocks
    private HealthRecordService healthRecordService;

    @Test
    void timelineCombinesRecordsAndVaccinationsSortedDescendingByEventDateAndRecordedAt() {
        User user = new User();
        user.setId(1L);
        user.setFullName("Nguyễn An");

        Household hh = new Household();
        hh.setId(10L);

        Pet pet = new Pet();
        pet.setId(100L);
        pet.setHousehold(hh);
        pet.setStatus(PetStatus.ACTIVE);

        HealthRecord olderRecord = new HealthRecord();
        olderRecord.setId(1L);
        olderRecord.setHousehold(hh);
        olderRecord.setPet(pet);
        olderRecord.setRecordType(HealthRecordType.ALLERGY);
        olderRecord.setTitle("Dị ứng hải sản");
        olderRecord.setDescription("Tránh tôm cá biển");
        olderRecord.setSourceType(HealthSourceType.OWNER);
        olderRecord.setVisitDate(LocalDate.of(2026, 2, 1));
        olderRecord.setRecordedAt(Instant.parse("2026-02-01T08:00:00Z"));
        olderRecord.setStatus(HealthRecordStatus.ACTIVE);
        olderRecord.setCreatedBy(user);

        HealthRecord sameDayLaterRecord = new HealthRecord();
        sameDayLaterRecord.setId(2L);
        sameDayLaterRecord.setHousehold(hh);
        sameDayLaterRecord.setPet(pet);
        sameDayLaterRecord.setRecordType(HealthRecordType.VET_VISIT);
        sameDayLaterRecord.setTitle("Khám da liễu");
        sameDayLaterRecord.setDescription("Da khỏe mạnh");
        sameDayLaterRecord.setSourceType(HealthSourceType.VET_CLINIC);
        sameDayLaterRecord.setSourceName("PetPro");
        sameDayLaterRecord.setVisitDate(LocalDate.of(2026, 5, 10));
        sameDayLaterRecord.setFollowUpDate(LocalDate.now().plusDays(10));
        sameDayLaterRecord.setRecordedAt(Instant.parse("2026-05-10T14:00:00Z"));
        sameDayLaterRecord.setStatus(HealthRecordStatus.ACTIVE);
        sameDayLaterRecord.setCreatedBy(user);

        Vaccination vaccination = new Vaccination();
        vaccination.setId(5L);
        vaccination.setHousehold(hh);
        vaccination.setPet(pet);
        vaccination.setVaccineName("Vắc-xin 7 bệnh");
        vaccination.setVaccinatedDate(LocalDate.of(2026, 5, 10));
        vaccination.setNextDueDate(LocalDate.now().plusDays(30));
        vaccination.setClinicName("PetHealth");
        vaccination.setSourceType(HealthSourceType.VET_CLINIC);
        vaccination.setStatus(HealthRecordStatus.ACTIVE);
        vaccination.setCreatedBy(user);
        ReflectionTestUtils.setField(vaccination, "createdAt", Instant.parse("2026-05-10T09:00:00Z"));

        when(petRepository.findByIdWithHousehold(100L)).thenReturn(Optional.of(pet));
        when(healthRecordRepository.findByPetIdAndStatusWithCreator(100L, HealthRecordStatus.ACTIVE))
                .thenReturn(List.of(olderRecord, sameDayLaterRecord));
        when(vaccinationRepository.findByPetIdAndStatusWithCreator(100L, HealthRecordStatus.ACTIVE))
                .thenReturn(List.of(vaccination));

        HealthOverviewDto overview = healthTimelineService.getHealthOverview(1L, 100L);

        verify(accessGuard).requireMemberAllowLocked(1L, 10L);
        assertThat(overview.totalActiveRecords()).isEqualTo(2);
        assertThat(overview.totalActiveVaccinations()).isEqualTo(1);
        assertThat(overview.upcomingMilestonesCount()).isEqualTo(2);
        assertThat(overview.allergiesAndConditions()).hasSize(1);
        assertThat(overview.timeline()).hasSize(3);
        // Same date 2026-05-10: record at 14:00 comes before vaccination at 09:00, then 2026-02-01 last
        assertThat(overview.timeline().get(0).title()).isEqualTo("Khám da liễu");
        assertThat(overview.timeline().get(1).title()).isEqualTo("Vắc-xin 7 bệnh");
        assertThat(overview.timeline().get(2).title()).isEqualTo("Dị ứng hải sản");
    }

    @Test
    void updateRecordPreservesOriginalRecordedAtAndCreator() {
        User originalCreator = new User();
        originalCreator.setId(1L);
        originalCreator.setFullName("Người Tạo Gốc");

        Household hh = new Household();
        hh.setId(10L);

        Pet pet = new Pet();
        pet.setId(100L);
        pet.setHousehold(hh);
        pet.setStatus(PetStatus.ACTIVE);

        Instant originalRecordedAt = Instant.parse("2026-01-15T07:30:00Z");

        HealthRecord existing = new HealthRecord();
        existing.setId(9L);
        existing.setHousehold(hh);
        existing.setPet(pet);
        existing.setRecordType(HealthRecordType.VET_VISIT);
        existing.setTitle("Tiêu đề cũ");
        existing.setDescription("Mô tả cũ");
        existing.setSourceType(HealthSourceType.OWNER);
        existing.setVisitDate(LocalDate.of(2026, 1, 15));
        existing.setRecordedAt(originalRecordedAt);
        existing.setStatus(HealthRecordStatus.ACTIVE);
        existing.setCreatedBy(originalCreator);

        HealthRecordForm updateForm = new HealthRecordForm();
        updateForm.setRecordType(HealthRecordType.CARE_NOTE);
        updateForm.setTitle("Tiêu đề đã cập nhật");
        updateForm.setDescription("Nội dung bổ sung");
        updateForm.setSourceType(HealthSourceType.VET_CLINIC);
        updateForm.setSourceName("BS. Lan");
        updateForm.setVisitDate(LocalDate.of(2026, 1, 15));

        when(healthRecordRepository.findByIdWithDetails(9L)).thenReturn(Optional.of(existing));
        when(healthRecordRepository.save(any(HealthRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        // Another household member (userId = 2L) updates the record
        HealthRecordDto updated = healthRecordService.updateRecord(2L, 100L, 9L, updateForm);

        verify(accessGuard).requireActiveMember(2L, 10L);
        assertThat(updated.title()).isEqualTo("Tiêu đề đã cập nhật");
        assertThat(updated.recordedAt()).isEqualTo(originalRecordedAt);
        assertThat(updated.recordedByName()).isEqualTo("Người Tạo Gốc");
    }
}
