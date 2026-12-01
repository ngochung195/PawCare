package com.pawcare.care.service;

import com.pawcare.care.dto.CareLogDto;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.repository.CareLogRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.security.HouseholdAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class CareLogService {

    private final CareLogRepository careLogRepository;
    private final CareTaskRepository careTaskRepository;
    private final HouseholdAccessGuard accessGuard;

    public CareLogService(
            CareLogRepository careLogRepository,
            CareTaskRepository careTaskRepository,
            HouseholdAccessGuard accessGuard
    ) {
        this.careLogRepository = careLogRepository;
        this.careTaskRepository = careTaskRepository;
        this.accessGuard = accessGuard;
    }

    public List<CareLogDto> listLogsForTask(Long userId, Long taskId) {
        CareTask task = careTaskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch chăm sóc."));
        accessGuard.requireMemberAllowLocked(userId, task.getHousehold().getId());

        return careLogRepository.findByCareTaskIdWithDetails(taskId)
                .stream()
                .map(CareLogDto::from)
                .toList();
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
        return careLogRepository.searchLogs(householdId, petId, status, fromDate, toDate)
                .stream()
                .map(CareLogDto::from)
                .toList();
    }
}
