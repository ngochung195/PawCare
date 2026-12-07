package com.pawcare.care.service;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.dto.CareTaskItemDto;
import com.pawcare.care.dto.CareTaskPhotoDto;
import com.pawcare.care.dto.CareTaskStepDto;
import com.pawcare.care.dto.HouseholdJournalDetailDto;
import com.pawcare.care.dto.HouseholdJournalEntryDto;
import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskPhoto;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskStep;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskItemRepository;
import com.pawcare.care.repository.CareTaskPhotoRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.care.repository.CareTaskStepRepository;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.HouseholdAccessGuard;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class CareLogService {

    private final CareLogRepository careLogRepository;
    private final CareTaskRepository careTaskRepository;
    private final CareTaskItemRepository careTaskItemRepository;
    private final CareTaskStepRepository careTaskStepRepository;
    private final CareTaskPhotoRepository careTaskPhotoRepository;
    private final PetRepository petRepository;
    private final HouseholdAccessGuard accessGuard;

    public CareLogService(
            CareLogRepository careLogRepository,
            CareTaskRepository careTaskRepository,
            CareTaskItemRepository careTaskItemRepository,
            CareTaskStepRepository careTaskStepRepository,
            CareTaskPhotoRepository careTaskPhotoRepository,
            PetRepository petRepository,
            HouseholdAccessGuard accessGuard
    ) {
        this.careLogRepository = careLogRepository;
        this.careTaskRepository = careTaskRepository;
        this.careTaskItemRepository = careTaskItemRepository;
        this.careTaskStepRepository = careTaskStepRepository;
        this.careTaskPhotoRepository = careTaskPhotoRepository;
        this.petRepository = petRepository;
        this.accessGuard = accessGuard;
    }

    public List<CareLogDto> listLogsForTask(Long userId, Long taskId) {
        CareTask task = careTaskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch chăm sóc."));
        accessGuard.requireMemberAllowLocked(userId, task.getHousehold().getId());

        return toEnrichedDtos(careLogRepository.findByCareTaskIdWithDetails(taskId));
    }

    public List<CareLogDto> searchHouseholdLogs(
            Long userId,
            Long householdId,
            Long petId,
            CareTaskStatus status,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        accessGuard.requireMemberAllowLocked(userId, householdId);
        return toEnrichedDtos(careLogRepository.searchLogs(householdId, petId, status, fromDate, toDate));
    }

    /**
     * Lightweight Care Journal list query (3 total queries: logs + step counts + photo counts; zero N+1).
     * Does not load full checklist rows or photo payloads on list views.
     */
    public List<HouseholdJournalEntryDto> searchJournalEntries(
            Long userId,
            Long householdId,
            Long petId,
            CareTaskStatus status,
            Long performedById,
            LocalDate fromDate,
            LocalDate toDate,
            String keyword,
            boolean onlyWithPhotos
    ) {
        accessGuard.requireMemberAllowLocked(userId, householdId);
        if (petId != null) {
            validatePetInHousehold(petId, householdId);
        }

        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        List<CareLog> logs = careLogRepository.searchJournalLogs(
                householdId, petId, status, performedById, fromDate, toDate, normalizedKeyword, onlyWithPhotos
        );
        if (logs.isEmpty()) {
            return List.of();
        }

        return toSummaryEntries(logs);
    }

    public Page<HouseholdJournalEntryDto> searchJournalEntriesPage(
            Long userId,
            Long householdId,
            Long petId,
            CareTaskStatus status,
            CareTaskType taskType,
            Long performedById,
            LocalDate fromDate,
            LocalDate toDate,
            String keyword,
            boolean onlyWithPhotos,
            int page,
            int size
    ) {
        accessGuard.requireMemberAllowLocked(userId, householdId);
        if (petId != null) {
            validatePetInHousehold(petId, householdId);
        }

        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        Page<CareLog> logPage = careLogRepository.searchJournalLogsPage(
                householdId,
                petId,
                status,
                taskType,
                performedById,
                fromDate,
                toDate,
                normalizedKeyword,
                onlyWithPhotos,
                PageRequest.of(safePage, safeSize)
        );
        List<HouseholdJournalEntryDto> content = toSummaryEntries(logPage.getContent());
        return new PageImpl<>(content, logPage.getPageable(), logPage.getTotalElements());
    }

    public long countHouseholdLogs(Long userId, Long householdId) {
        accessGuard.requireMemberAllowLocked(userId, householdId);
        return careLogRepository.countByHouseholdId(householdId);
    }

    private List<HouseholdJournalEntryDto> toSummaryEntries(List<CareLog> logs) {
        if (logs == null || logs.isEmpty()) {
            return List.of();
        }

        List<Long> logIds = logs.stream().map(CareLog::getId).toList();
        Map<Long, CareTaskStepRepository.CareLogStepCountProjection> stepStatsByLogId = new HashMap<>();
        for (CareTaskStepRepository.CareLogStepCountProjection row : careTaskStepRepository.countStepStatsByCareLogIds(logIds)) {
            stepStatsByLogId.put(row.getCareLogId(), row);
        }

        Map<Long, CareTaskPhotoRepository.CareLogPhotoCountProjection> photoStatsByLogId = new HashMap<>();
        for (CareTaskPhotoRepository.CareLogPhotoCountProjection row : careTaskPhotoRepository.countPhotoStatsByCareLogIds(logIds)) {
            photoStatsByLogId.put(row.getCareLogId(), row);
        }

        return logs.stream()
                .map(log -> {
                    var st = stepStatsByLogId.get(log.getId());
                    var ph = photoStatsByLogId.get(log.getId());
                    return HouseholdJournalEntryDto.from(
                            log,
                            st != null ? st.getTotalCount() : 0L,
                            st != null ? st.getCompletedCount() : 0L,
                            st != null ? st.getSkippedCount() : 0L,
                            ph != null ? ph.getTotalCount() : 0L,
                            ph != null ? ph.getBeforeCount() : 0L,
                            ph != null ? ph.getAfterCount() : 0L,
                            ph != null ? ph.getCoverPhotoId() : null
                    );
                })
                .toList();
    }

    public List<HouseholdJournalEntryDto> listJournalEntriesForPet(Long userId, Long householdId, Long petId) {
        accessGuard.requireMemberAllowLocked(userId, householdId);
        validatePetInHousehold(petId, householdId);
        return searchJournalEntries(userId, householdId, petId, null, null, null, null, null, false);
    }

    /**
     * Loads complete Care Journal detail for a single CareLog within the active Household.
     * Uses snapshot fields exclusively (never replaces historical names with live Catalog values)
     * and handles legacy CareLog records without items, steps, or photos gracefully.
     */
    public HouseholdJournalDetailDto getJournalDetail(Long userId, Long householdId, Long logId) {
        accessGuard.requireMemberAllowLocked(userId, householdId);
        CareLog log = careLogRepository.findByIdAndHouseholdIdWithDetails(logId, householdId)
                .orElseThrow(() -> new AccessDeniedHouseholdException(
                        "Không tìm thấy bản ghi nhật ký chăm sóc thuộc hộ gia đình hiện tại."
                ));

        List<CareTaskItemDto> items = List.of();
        if (log.getCareTask() != null && log.getCareTask().getId() != null) {
            items = careTaskItemRepository.findByCareTaskIdOrderBySortOrder(log.getCareTask().getId())
                    .stream()
                    .map(CareTaskItemDto::from)
                    .toList();
        }

        List<CareTaskStepDto> steps = careTaskStepRepository.findByCareLogIdIn(List.of(log.getId()))
                .stream()
                .map(s -> CareTaskStepDto.from(s, true))
                .toList();

        List<CareTaskPhotoDto> photos = careTaskPhotoRepository.findByCareLogIdIn(List.of(log.getId()))
                .stream()
                .map(p -> CareTaskPhotoDto.from(p, false))
                .toList();

        return HouseholdJournalDetailDto.from(log, items, steps, photos);
    }

    private void validatePetInHousehold(Long petId, Long householdId) {
        Pet pet = petRepository.findByIdWithHousehold(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng."));
        if (!pet.getHousehold().getId().equals(householdId)) {
            throw new AccessDeniedHouseholdException("Thú cưng không thuộc hộ gia đình hiện tại.");
        }
    }

    private List<CareLogDto> toEnrichedDtos(List<CareLog> logs) {
        if (logs == null || logs.isEmpty()) {
            return List.of();
        }
        List<Long> logIds = logs.stream().map(CareLog::getId).toList();

        Map<Long, List<CareTaskStepDto>> stepsByLogId = new HashMap<>();
        for (CareTaskStep step : careTaskStepRepository.findByCareLogIdIn(logIds)) {
            if (step.getCareLog() != null) {
                stepsByLogId
                        .computeIfAbsent(step.getCareLog().getId(), k -> new ArrayList<>())
                        .add(CareTaskStepDto.from(step, true));
            }
        }

        Map<Long, List<CareTaskPhotoDto>> photosByLogId = new HashMap<>();
        for (CareTaskPhoto photo : careTaskPhotoRepository.findByCareLogIdIn(logIds)) {
            if (photo.getCareLog() != null) {
                photosByLogId
                        .computeIfAbsent(photo.getCareLog().getId(), k -> new ArrayList<>())
                        .add(CareTaskPhotoDto.from(photo, false));
            }
        }

        return logs.stream()
                .map(log -> CareLogDto.from(
                        log,
                        stepsByLogId.getOrDefault(log.getId(), List.of()),
                        photosByLogId.getOrDefault(log.getId(), List.of())
                ))
                .toList();
    }
}
