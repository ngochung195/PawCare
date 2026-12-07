package com.pawcare.care.service;

import com.pawcare.care.config.CareScheduleProperties;
import com.pawcare.care.dto.AvailabilityMode;
import com.pawcare.care.dto.BusyIntervalDto;
import com.pawcare.care.dto.CareScheduleAvailabilityResponse;
import com.pawcare.care.dto.MemberAvailabilityDto;
import com.pawcare.care.dto.TimeSlotDto;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskItem;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.repository.CareTaskItemRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.security.HouseholdAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CareScheduleAvailabilityService {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DD_MM_YYYY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_TOTAL_DURATION_MINUTES = 1440;
    private static final int DEFAULT_LEGACY_DURATION_MINUTES = 30;

    private final CareTaskRepository careTaskRepository;
    private final CareTaskItemRepository careTaskItemRepository;
    private final CareTaskCatalogRepository catalogRepository;
    private final HouseholdMemberRepository householdMemberRepository;
    private final HouseholdAccessGuard accessGuard;
    private final RecurrenceCalculator recurrenceCalculator;
    private final CareScheduleProperties scheduleProperties;

    public CareScheduleAvailabilityService(
            CareTaskRepository careTaskRepository,
            CareTaskItemRepository careTaskItemRepository,
            CareTaskCatalogRepository catalogRepository,
            HouseholdMemberRepository householdMemberRepository,
            HouseholdAccessGuard accessGuard,
            RecurrenceCalculator recurrenceCalculator,
            CareScheduleProperties scheduleProperties
    ) {
        this.careTaskRepository = careTaskRepository;
        this.careTaskItemRepository = careTaskItemRepository;
        this.catalogRepository = catalogRepository;
        this.householdMemberRepository = householdMemberRepository;
        this.accessGuard = accessGuard;
        this.recurrenceCalculator = recurrenceCalculator;
        this.scheduleProperties = scheduleProperties;
    }

    public CareScheduleAvailabilityResponse checkAvailability(
            Long actorUserId,
            Long householdId,
            AvailabilityMode mode,
            LocalDate date,
            List<Long> catalogIds,
            Long assignedToUserId,
            LocalTime startTime,
            Long excludeTaskId
    ) {
        HouseholdMember actorMembership = accessGuard.requireMemberAllowLocked(actorUserId, householdId);

        if (mode == null) {
            throw new BusinessRuleException("Vui lòng chọn chế độ kiểm tra lịch trống (ASSIGNEE_FIRST hoặc TIME_FIRST).");
        }
        if (date == null) {
            throw new BusinessRuleException("Vui lòng chọn ngày cần kiểm tra lịch trống.");
        }

        CareTask excludedTask = validateAndLoadExcludedTask(actorMembership, householdId, excludeTaskId);
        int durationMinutes = resolveDurationFromDatabase(catalogIds, excludedTask);

        return switch (mode) {
            case ASSIGNEE_FIRST -> evaluateAssigneeFirst(
                    actorMembership, householdId, date, durationMinutes, assignedToUserId, excludeTaskId
            );
            case TIME_FIRST -> evaluateTimeFirst(
                    actorMembership, householdId, date, durationMinutes, startTime, excludeTaskId
            );
        };
    }

    public boolean isOverlapping(
            LocalDateTime firstStart,
            LocalDateTime firstEnd,
            LocalDateTime secondStart,
            LocalDateTime secondEnd
    ) {
        return firstStart.isBefore(secondEnd) && firstEnd.isAfter(secondStart);
    }

    /**
     * Re-queries PENDING assigned tasks directly from Database inside the caller's locked transaction
     * and rejects any overlapping occurrence (including recurring occurrences and overnight spillovers).
     */
    public void assertNoAssigneeConflict(
            Long householdId,
            Long assignedToUserId,
            LocalDate candidateAnchorDate,
            LocalDate candidateEndDate,
            LocalTime candidateTime,
            int candidateDurationMinutes,
            RecurrenceType candidateRecurrenceType,
            int candidateRecurrenceInterval,
            Long excludeTaskId
    ) {
        if (householdId == null || assignedToUserId == null || candidateAnchorDate == null || candidateTime == null) {
            return;
        }

        int safeDuration = candidateDurationMinutes > 0 ? candidateDurationMinutes : DEFAULT_LEGACY_DURATION_MINUTES;
        RecurrenceType safeRecurrence = candidateRecurrenceType != null ? candidateRecurrenceType : RecurrenceType.NONE;
        int safeInterval = safeRecurrence == RecurrenceType.NONE ? 1 : Math.max(1, candidateRecurrenceInterval);

        List<CareTask> existingTasks = careTaskRepository.findPendingAssignedTasksForConflictCheck(
                householdId, assignedToUserId, excludeTaskId
        );
        if (existingTasks.isEmpty()) {
            return;
        }

        if (!safeRecurrence.isRecurring()) {
            LocalDateTime candStart = LocalDateTime.of(candidateAnchorDate, candidateTime);
            LocalDateTime candEnd = candStart.plusMinutes(safeDuration);
            LocalDate checkStart = candidateAnchorDate.minusDays(1);
            LocalDate checkEnd = candEnd.toLocalDate();

            for (CareTask existing : existingTasks) {
                checkExistingAgainstWindow(existing, checkStart, checkEnd, candStart, candEnd, false);
            }
            return;
        }

        // Candidate is recurring: check against both one-time and recurring existing tasks
        int lookaheadDays = scheduleProperties.getConflictLookaheadDays();
        for (CareTask existing : existingTasks) {
            if (existing.getScheduledTime() == null || existing.getNextOccurrenceDate() == null) {
                continue;
            }
            if (existing.getRecurrenceType() == null || !existing.getRecurrenceType().isRecurring()) {
                LocalDate exDate = existing.getNextOccurrenceDate();
                LocalDateTime exStart = LocalDateTime.of(exDate, existing.getScheduledTime());
                LocalDateTime exEnd = exStart.plusMinutes(effectiveTaskDuration(existing));

                LocalDate scan = exDate.minusDays(1);
                LocalDate scanLimit = exEnd.toLocalDate();
                while (!scan.isAfter(scanLimit)) {
                    if (recurrenceCalculator.occursOnDate(
                            safeRecurrence, safeInterval, candidateAnchorDate, candidateEndDate, scan
                    )) {
                        LocalDateTime candStart = LocalDateTime.of(scan, candidateTime);
                        LocalDateTime candEnd = candStart.plusMinutes(safeDuration);
                        if (isOverlapping(exStart, exEnd, candStart, candEnd)) {
                            throw buildConflictException(existing, exStart, exEnd, true);
                        }
                    }
                    scan = scan.plusDays(1);
                }
            } else {
                LocalDate horizonStart = candidateAnchorDate.isAfter(existing.getNextOccurrenceDate())
                        ? candidateAnchorDate
                        : existing.getNextOccurrenceDate();
                LocalDate horizonEnd = horizonStart.plusDays(lookaheadDays);
                if (candidateEndDate != null && candidateEndDate.isBefore(horizonEnd)) {
                    horizonEnd = candidateEndDate;
                }
                if (existing.getEndDate() != null && existing.getEndDate().isBefore(horizonEnd)) {
                    horizonEnd = existing.getEndDate();
                }
                if (horizonEnd.isBefore(horizonStart)) {
                    continue;
                }

                // Also check day before horizonStart in case an overnight occurrence spills into horizonStart
                LocalDate cursor = horizonStart.minusDays(1);
                while (!cursor.isAfter(horizonEnd)) {
                    if (recurrenceCalculator.occursOnDate(
                            safeRecurrence, safeInterval, candidateAnchorDate, candidateEndDate, cursor
                    )) {
                        LocalDateTime candStart = LocalDateTime.of(cursor, candidateTime);
                        LocalDateTime candEnd = candStart.plusMinutes(safeDuration);
                        checkExistingAgainstWindow(
                                existing, cursor.minusDays(1), candEnd.toLocalDate(), candStart, candEnd, true
                        );
                    }
                    cursor = cursor.plusDays(1);
                }
            }
        }
    }

    private void checkExistingAgainstWindow(
            CareTask existing,
            LocalDate checkStart,
            LocalDate checkEnd,
            LocalDateTime candStart,
            LocalDateTime candEnd,
            boolean recurringContext
    ) {
        if (existing.getScheduledTime() == null) {
            return;
        }
        int exDuration = effectiveTaskDuration(existing);
        LocalDate cursor = checkStart;
        while (!cursor.isAfter(checkEnd)) {
            if (recurrenceCalculator.occursOnDate(existing, cursor)) {
                LocalDateTime exStart = LocalDateTime.of(cursor, existing.getScheduledTime());
                LocalDateTime exEnd = exStart.plusMinutes(exDuration);
                if (isOverlapping(exStart, exEnd, candStart, candEnd)) {
                    throw buildConflictException(existing, exStart, exEnd, recurringContext);
                }
            }
            cursor = cursor.plusDays(1);
        }
    }

    private BusinessRuleException buildConflictException(
            CareTask existing,
            LocalDateTime exStart,
            LocalDateTime exEnd,
            boolean showDate
    ) {
        String petName = existing.getPet() != null ? existing.getPet().getName() : "thú cưng khác";
        String window = exStart.toLocalTime().format(HH_MM)
                + "–"
                + exEnd.toLocalTime().format(HH_MM)
                + (!exStart.toLocalDate().equals(exEnd.toLocalDate()) ? " (+1 ngày)" : "");
        String datePart = showDate ? " ngày " + exStart.toLocalDate().format(DD_MM_YYYY) : "";
        return new BusinessRuleException(
                "Người phụ trách đã có lịch chăm sóc khác trong khoảng thời gian này"
                        + " (chăm sóc " + petName + ", khung giờ " + window + datePart + ")."
                        + " Vui lòng chọn thời gian hoặc người phụ trách khác."
        );
    }

    private CareScheduleAvailabilityResponse evaluateAssigneeFirst(
            HouseholdMember actorMembership,
            Long householdId,
            LocalDate date,
            int durationMinutes,
            Long assignedToUserId,
            Long excludeTaskId
    ) {
        if (assignedToUserId == null) {
            throw new BusinessRuleException("Vui lòng chọn người phụ trách để xem khung giờ trống.");
        }

        boolean isOwner = actorMembership.getRole() == HouseholdRole.OWNER;
        if (!isOwner && !assignedToUserId.equals(actorMembership.getUser().getId())) {
            throw new AccessDeniedHouseholdException("Chỉ Chủ hộ mới có quyền kiểm tra lịch phân công của thành viên khác.");
        }

        HouseholdMember targetMember = householdMemberRepository
                .findActiveMembership(householdId, assignedToUserId, MemberStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException(
                        "Người phụ trách phải là thành viên đang hoạt động trong hộ gia đình."
                ));

        LocalDate rangeStart = date.minusDays(1);
        LocalDate rangeEnd = date.plusDays(1);

        List<CareTask> pendingTasks = careTaskRepository.findPendingAssignedTasksForAvailability(
                householdId, assignedToUserId, rangeStart, rangeEnd, excludeTaskId
        );

        List<BusyIntervalDto> allOccurrences = expandOccurrences(pendingTasks, rangeStart, rangeEnd, date);

        LocalDateTime dayStart = LocalDateTime.of(date, LocalTime.MIN);
        LocalDateTime dayEnd = dayStart.plusDays(1);
        List<BusyIntervalDto> dayBusyIntervals = allOccurrences.stream()
                .filter(b -> isOverlapping(b.startAt(), b.endAt(), dayStart, dayEnd))
                .sorted(Comparator.comparing(BusyIntervalDto::startAt))
                .toList();

        List<TimeSlotDto> slots = buildDaySlots(date, durationMinutes, allOccurrences);

        MemberAvailabilityDto memberSummary = new MemberAvailabilityDto(
                targetMember.getUser().getId(),
                targetMember.getUser().getFullName(),
                targetMember.getUser().getAvatarUrl(),
                targetMember.getRole().name(),
                true,
                slots.stream().anyMatch(TimeSlotDto::available),
                slots.stream().anyMatch(TimeSlotDto::available) ? null : "Không còn khung giờ trống trong ngày này.",
                dayBusyIntervals.isEmpty() ? null : dayBusyIntervals.get(0).startAt(),
                dayBusyIntervals.isEmpty() ? null : dayBusyIntervals.get(0).endAt(),
                dayBusyIntervals.isEmpty() ? null : dayBusyIntervals.get(0).petName(),
                dayBusyIntervals
        );

        return new CareScheduleAvailabilityResponse(
                AvailabilityMode.ASSIGNEE_FIRST,
                date,
                durationMinutes,
                scheduleProperties.getOpenTime().format(HH_MM),
                scheduleProperties.getCloseTime().format(HH_MM),
                scheduleProperties.getSlotMinutes(),
                targetMember.getUser().getId(),
                targetMember.getUser().getFullName(),
                null,
                null,
                null,
                null,
                false,
                dayBusyIntervals,
                slots,
                List.of(memberSummary)
        );
    }

    private CareScheduleAvailabilityResponse evaluateTimeFirst(
            HouseholdMember actorMembership,
            Long householdId,
            LocalDate date,
            int durationMinutes,
            LocalTime startTime,
            Long excludeTaskId
    ) {
        if (startTime == null) {
            throw new BusinessRuleException("Vui lòng chọn giờ bắt đầu để kiểm tra thành viên khả dụng.");
        }

        LocalDateTime requestedStartAt = LocalDateTime.of(date, startTime);
        LocalDateTime requestedEndAt = requestedStartAt.plusMinutes(durationMinutes);
        boolean crossesMidnight = !requestedEndAt.toLocalDate().equals(date);

        List<HouseholdMember> activeMembers = householdMemberRepository.findMembersByHouseholdAndStatus(
                householdId, MemberStatus.ACTIVE
        );

        LocalDate rangeStart = date.minusDays(1);
        LocalDate rangeEnd = requestedEndAt.toLocalDate();

        List<CareTask> pendingTasks = careTaskRepository.findPendingAssignedTasksForAvailability(
                householdId, null, rangeStart, rangeEnd, excludeTaskId
        );

        Map<Long, List<CareTask>> tasksByAssigneeId = new HashMap<>();
        for (CareTask task : pendingTasks) {
            if (task.getAssignedTo() != null) {
                tasksByAssigneeId.computeIfAbsent(task.getAssignedTo().getId(), k -> new ArrayList<>()).add(task);
            }
        }

        boolean isOwner = actorMembership.getRole() == HouseholdRole.OWNER;
        Long actorUserId = actorMembership.getUser().getId();

        List<MemberAvailabilityDto> memberDtos = new ArrayList<>(activeMembers.size());
        for (HouseholdMember member : activeMembers) {
            Long memberUserId = member.getUser().getId();
            boolean assignable = isOwner || memberUserId.equals(actorUserId);

            List<BusyIntervalDto> memberOccurrences = expandOccurrences(
                    tasksByAssigneeId.getOrDefault(memberUserId, List.of()),
                    rangeStart,
                    rangeEnd,
                    date
            );

            List<BusyIntervalDto> conflicts = memberOccurrences.stream()
                    .filter(b -> isOverlapping(b.startAt(), b.endAt(), requestedStartAt, requestedEndAt))
                    .sorted(Comparator.comparing(BusyIntervalDto::startAt))
                    .toList();

            boolean available = conflicts.isEmpty();
            BusyIntervalDto firstConflict = available ? null : conflicts.get(0);
            String reason = available ? null : formatConflictReason(firstConflict);

            memberDtos.add(new MemberAvailabilityDto(
                    memberUserId,
                    member.getUser().getFullName(),
                    member.getUser().getAvatarUrl(),
                    member.getRole().name(),
                    assignable,
                    available,
                    reason,
                    firstConflict != null ? firstConflict.startAt() : null,
                    firstConflict != null ? firstConflict.endAt() : null,
                    firstConflict != null ? firstConflict.petName() : null,
                    conflicts
            ));
        }

        return new CareScheduleAvailabilityResponse(
                AvailabilityMode.TIME_FIRST,
                date,
                durationMinutes,
                scheduleProperties.getOpenTime().format(HH_MM),
                scheduleProperties.getCloseTime().format(HH_MM),
                scheduleProperties.getSlotMinutes(),
                null,
                null,
                startTime.format(HH_MM),
                requestedEndAt.toLocalTime().format(HH_MM) + (crossesMidnight ? " (+1 ngày)" : ""),
                requestedStartAt,
                requestedEndAt,
                crossesMidnight,
                List.of(),
                List.of(),
                memberDtos
        );
    }

    private List<TimeSlotDto> buildDaySlots(
            LocalDate date,
            int durationMinutes,
            List<BusyIntervalDto> allOccurrences
    ) {
        LocalTime openTime = scheduleProperties.getOpenTime();
        LocalTime closeTime = scheduleProperties.getCloseTime();
        int stepMinutes = scheduleProperties.getSlotMinutes();
        boolean allowOutside = scheduleProperties.isAllowOutsideOperatingHours();

        LocalDateTime closeBoundary = LocalDateTime.of(date, closeTime);
        LocalDateTime cursor = LocalDateTime.of(date, openTime);

        List<TimeSlotDto> slots = new ArrayList<>();
        while (cursor.isBefore(closeBoundary)) {
            LocalDateTime slotEnd = cursor.plusMinutes(durationMinutes);
            String startLabel = cursor.toLocalTime().format(HH_MM);
            boolean slotCrossesMidnight = !slotEnd.toLocalDate().equals(date);
            String endLabel = slotEnd.toLocalTime().format(HH_MM) + (slotCrossesMidnight ? " (+1 ngày)" : "");

            if (!allowOutside && slotEnd.isAfter(closeBoundary)) {
                slots.add(new TimeSlotDto(
                        startLabel,
                        endLabel,
                        false,
                        "Hoàn thành sau khung giờ hoạt động (" + closeTime.format(HH_MM) + ")",
                        null
                ));
            } else {
                BusyIntervalDto conflict = findFirstOverlap(allOccurrences, cursor, slotEnd);
                if (conflict != null) {
                    slots.add(new TimeSlotDto(
                            startLabel,
                            endLabel,
                            false,
                            formatConflictReason(conflict),
                            conflict.petName()
                    ));
                } else {
                    slots.add(new TimeSlotDto(startLabel, endLabel, true, null, null));
                }
            }

            cursor = cursor.plusMinutes(stepMinutes);
        }
        return slots;
    }

    private BusyIntervalDto findFirstOverlap(
            List<BusyIntervalDto> intervals,
            LocalDateTime start,
            LocalDateTime end
    ) {
        for (BusyIntervalDto interval : intervals) {
            if (isOverlapping(interval.startAt(), interval.endAt(), start, end)) {
                return interval;
            }
        }
        return null;
    }

    private List<BusyIntervalDto> expandOccurrences(
            List<CareTask> tasks,
            LocalDate rangeStart,
            LocalDate rangeEnd,
            LocalDate referenceDate
    ) {
        if (tasks == null || tasks.isEmpty()) {
            return List.of();
        }
        List<BusyIntervalDto> result = new ArrayList<>();
        for (CareTask task : tasks) {
            if (task.getScheduledTime() == null) {
                continue;
            }
            int taskDuration = effectiveTaskDuration(task);
            LocalDate cursor = rangeStart;
            while (!cursor.isAfter(rangeEnd)) {
                if (recurrenceCalculator.occursOnDate(task, cursor)) {
                    LocalDateTime occStart = LocalDateTime.of(cursor, task.getScheduledTime());
                    LocalDateTime occEnd = occStart.plusMinutes(taskDuration);
                    boolean crossesMidnight = !occStart.toLocalDate().equals(occEnd.toLocalDate());

                    String startLabel = occStart.toLocalDate().isBefore(referenceDate)
                            ? "Hôm trước " + occStart.toLocalTime().format(HH_MM)
                            : occStart.toLocalTime().format(HH_MM);
                    String endLabel = occEnd.toLocalDate().isAfter(referenceDate)
                            ? occEnd.toLocalTime().format(HH_MM) + " (+1 ngày)"
                            : occEnd.toLocalTime().format(HH_MM);

                    result.add(new BusyIntervalDto(
                            task.getId(),
                            task.getTitle(),
                            task.getPet() != null ? task.getPet().getName() : "Thú cưng",
                            occStart,
                            occEnd,
                            startLabel,
                            endLabel,
                            crossesMidnight,
                            task.getRecurrenceType() != null && task.getRecurrenceType().isRecurring()
                    ));
                }
                cursor = cursor.plusDays(1);
            }
        }
        result.sort(Comparator.comparing(BusyIntervalDto::startAt));
        return result;
    }

    private CareTask validateAndLoadExcludedTask(
            HouseholdMember actorMembership,
            Long householdId,
            Long excludeTaskId
    ) {
        if (excludeTaskId == null) {
            return null;
        }
        CareTask task = careTaskRepository.findByIdWithDetails(excludeTaskId)
                .orElseThrow(() -> new AccessDeniedHouseholdException(
                        "Không thể loại trừ lịch không tồn tại hoặc không thuộc hộ gia đình hiện tại."
                ));
        if (!task.getHousehold().getId().equals(householdId)) {
            throw new AccessDeniedHouseholdException("Không thể loại trừ lịch thuộc hộ gia đình khác.");
        }
        boolean canManage = actorMembership.getRole() == HouseholdRole.OWNER
                || (task.getCreatedBy() != null && task.getCreatedBy().getId().equals(actorMembership.getUser().getId()));
        if (!canManage) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền loại trừ lịch chăm sóc của thành viên khác.");
        }
        return task;
    }

    private int resolveDurationFromDatabase(List<Long> rawCatalogIds, CareTask excludedTask) {
        if (rawCatalogIds != null && !rawCatalogIds.isEmpty()) {
            Set<Long> uniqueIds = new LinkedHashSet<>();
            for (Long cid : rawCatalogIds) {
                if (cid == null || cid <= 0) {
                    throw new BusinessRuleException("Mã công việc danh mục không hợp lệ.");
                }
                uniqueIds.add(cid);
            }

            Map<Long, CareTaskCatalog> catalogMap = catalogRepository.findAllById(uniqueIds).stream()
                    .collect(Collectors.toMap(CareTaskCatalog::getId, Function.identity()));

            int total = 0;
            for (Long cid : uniqueIds) {
                CareTaskCatalog catalog = catalogMap.get(cid);
                if (catalog == null) {
                    throw new BusinessRuleException("Không tìm thấy công việc danh mục #" + cid + ".");
                }
                if (catalog.getOrganization() != null) {
                    throw new BusinessRuleException(
                            "Công việc \"" + catalog.getName() + "\" thuộc tổ chức khác, không áp dụng cho Hộ gia đình."
                    );
                }
                if (catalog.getStatus() != CatalogItemStatus.ACTIVE) {
                    throw new BusinessRuleException(
                            "Công việc \"" + catalog.getName() + "\" hiện đã ngừng sử dụng."
                    );
                }
                if (catalog.getAudienceScope() != CatalogAudienceScope.HOUSEHOLD
                        && catalog.getAudienceScope() != CatalogAudienceScope.BOTH) {
                    throw new BusinessRuleException(
                            "Công việc \"" + catalog.getName() + "\" chỉ áp dụng cho Pet Shop, không áp dụng cho Hộ gia đình."
                    );
                }
                if (catalog.getDefaultDurationMinutes() == null || catalog.getDefaultDurationMinutes() <= 0) {
                    throw new BusinessRuleException(
                            "Thời lượng mặc định của công việc \"" + catalog.getName() + "\" không hợp lệ."
                    );
                }
                total += catalog.getDefaultDurationMinutes();
            }

            if (total <= 0 || total > MAX_TOTAL_DURATION_MINUTES) {
                throw new BusinessRuleException(
                        "Tổng thời lượng công việc không hợp lệ (phải từ 1 đến " + MAX_TOTAL_DURATION_MINUTES + " phút)."
                );
            }
            return total;
        }

        // Editing a legacy task without catalogIds: compute strictly from persisted CareTaskItem / CareTask in DB
        if (excludedTask != null) {
            List<CareTaskItem> existingItems = careTaskItemRepository.findByCareTaskIdOrderBySortOrder(excludedTask.getId());
            int sumFromItems = existingItems.stream()
                    .map(CareTaskItem::getDurationMinutesSnapshot)
                    .filter(d -> d != null && d > 0)
                    .mapToInt(Integer::intValue)
                    .sum();
            int resolved = sumFromItems > 0 ? sumFromItems : effectiveTaskDuration(excludedTask);
            if (resolved <= 0 || resolved > MAX_TOTAL_DURATION_MINUTES) {
                throw new BusinessRuleException("Tổng thời lượng lịch hiện tại không hợp lệ.");
            }
            return resolved;
        }

        throw new BusinessRuleException("Vui lòng chọn ít nhất một công việc chăm sóc để tính thời lượng và kiểm tra lịch trống.");
    }

    private int effectiveTaskDuration(CareTask task) {
        return task.getDurationMinutes() != null && task.getDurationMinutes() > 0
                ? task.getDurationMinutes()
                : DEFAULT_LEGACY_DURATION_MINUTES;
    }

    private String formatConflictReason(BusyIntervalDto conflict) {
        return "Đang bận chăm sóc " + conflict.petName()
                + " (" + conflict.startTimeLabel() + "–" + conflict.endTimeLabel() + ")";
    }
}
