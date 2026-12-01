package com.pawcare.health.service;

import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.health.dto.HealthOverviewDto;
import com.pawcare.health.dto.HealthRecordDto;
import com.pawcare.health.dto.HealthTimelineItemDto;
import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.entity.Vaccination;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.health.repository.VaccinationRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.HouseholdAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class HealthTimelineService {

    private final HealthRecordRepository healthRecordRepository;
    private final VaccinationRepository vaccinationRepository;
    private final PetRepository petRepository;
    private final HouseholdAccessGuard accessGuard;

    public HealthTimelineService(
            HealthRecordRepository healthRecordRepository,
            VaccinationRepository vaccinationRepository,
            PetRepository petRepository,
            HouseholdAccessGuard accessGuard
    ) {
        this.healthRecordRepository = healthRecordRepository;
        this.vaccinationRepository = vaccinationRepository;
        this.petRepository = petRepository;
        this.accessGuard = accessGuard;
    }

    public HealthOverviewDto getHealthOverview(Long userId, Long petId) {
        Pet pet = petRepository.findByIdWithHousehold(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng."));
        accessGuard.requireMemberAllowLocked(userId, pet.getHousehold().getId());

        List<HealthRecord> activeRecords = healthRecordRepository
                .findByPetIdAndStatusWithCreator(petId, HealthRecordStatus.ACTIVE);
        List<Vaccination> activeVaccinations = vaccinationRepository
                .findByPetIdAndStatusWithCreator(petId, HealthRecordStatus.ACTIVE);

        List<HealthRecordDto> allergiesAndConditions = activeRecords.stream()
                .filter(hr -> hr.getRecordType() == HealthRecordType.ALLERGY
                        || hr.getRecordType() == HealthRecordType.CHRONIC_CONDITION)
                .map(HealthRecordDto::from)
                .toList();

        LocalDate today = LocalDate.now();
        int upcomingCount = 0;

        List<HealthTimelineItemDto> timeline = new ArrayList<>();
        for (HealthRecord hr : activeRecords) {
            if (hr.getFollowUpDate() != null && !hr.getFollowUpDate().isBefore(today)) {
                upcomingCount++;
            }
            timeline.add(new HealthTimelineItemDto(
                    "RECORD",
                    hr.getId(),
                    hr.getRecordType().getDisplayName(),
                    resolveBadgeVariant(hr.getRecordType()),
                    hr.getTitle(),
                    hr.getDescription(),
                    buildSourceLabel(hr.getSourceType().getDisplayName(), hr.getSourceName()),
                    hr.getVisitDate(),
                    hr.getFollowUpDate(),
                    hr.getFollowUpDate() != null ? "Tái khám dự kiến" : null,
                    hr.getCreatedBy().getFullName(),
                    hr.getRecordedAt() != null ? hr.getRecordedAt() : hr.getCreatedAt()
            ));
        }

        for (Vaccination v : activeVaccinations) {
            if (v.getNextDueDate() != null && !v.getNextDueDate().isBefore(today)) {
                upcomingCount++;
            }
            timeline.add(new HealthTimelineItemDto(
                    "VACCINATION",
                    v.getId(),
                    "Tiêm phòng",
                    "success",
                    v.getVaccineName(),
                    v.getNotes() != null ? v.getNotes() : "Đã ghi nhận mũi tiêm phòng.",
                    buildSourceLabel(v.getSourceType().getDisplayName(), v.getClinicName()),
                    v.getVaccinatedDate(),
                    v.getNextDueDate(),
                    v.getNextDueDate() != null ? "Tiêm nhắc dự kiến" : null,
                    v.getCreatedBy().getFullName(),
                    v.getCreatedAt() != null ? v.getCreatedAt() : Instant.EPOCH
            ));
        }

        timeline.sort(Comparator
                .comparing(HealthTimelineItemDto::eventDate, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(HealthTimelineItemDto::recordedAt, Comparator.nullsLast(Comparator.reverseOrder()))
        );

        return new HealthOverviewDto(
                activeRecords.size(),
                activeVaccinations.size(),
                upcomingCount,
                allergiesAndConditions,
                timeline
        );
    }

    private String resolveBadgeVariant(HealthRecordType type) {
        return switch (type) {
            case ALLERGY -> "danger";
            case CHRONIC_CONDITION -> "warning";
            case VET_VISIT -> "primary";
            case CARE_NOTE -> "muted";
        };
    }

    private String buildSourceLabel(String sourceTypeName, String sourceName) {
        if (sourceName != null && !sourceName.isBlank()) {
            return sourceTypeName + " (" + sourceName + ")";
        }
        return sourceTypeName;
    }
}
