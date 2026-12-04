package com.pawcare.journal.service;

import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentStaffDto;
import com.pawcare.appointment.entity.Appointment;
import com.pawcare.appointment.entity.AppointmentStaff;
import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.appointment.entity.AppointmentTask;
import com.pawcare.appointment.repository.AppointmentRepository;
import com.pawcare.appointment.repository.AppointmentStaffRepository;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.execution.dto.CarePhotoDto;
import com.pawcare.execution.dto.CareStepInstanceDto;
import com.pawcare.execution.dto.CareTaskExecutionDto;
import com.pawcare.execution.entity.CarePhoto;
import com.pawcare.execution.entity.CarePhotoType;
import com.pawcare.execution.entity.CareStepInstance;
import com.pawcare.execution.entity.CareStepStatus;
import com.pawcare.execution.repository.CarePhotoRepository;
import com.pawcare.execution.repository.CareStepInstanceRepository;
import com.pawcare.journal.dto.CareJournalDetailDto;
import com.pawcare.journal.dto.CareJournalEntrySummaryDto;
import com.pawcare.journal.dto.PetCareHistoryDto;
import com.pawcare.journal.dto.SharedCareSummaryDto;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.repository.OrganizationPetLinkRepository;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Read-only Pet Shop Care Journal service.
 * Aggregates Appointment, AppointmentTask, AppointmentStaff, CareStepInstance, CarePhoto,
 * Customer, and Pet strictly within the active Pet Shop.
 * NEVER reads Household care_logs and NEVER mutates completed Appointments.
 */
@Service
@Transactional(readOnly = true)
public class CareJournalService {

    private final AppointmentRepository appointmentRepository;
    private final AppointmentStaffRepository appointmentStaffRepository;
    private final CareStepInstanceRepository careStepInstanceRepository;
    private final CarePhotoRepository carePhotoRepository;
    private final PetRepository petRepository;
    private final OrganizationPetLinkRepository petLinkRepository;
    private final OrganizationAccessGuard organizationAccessGuard;

    public CareJournalService(
            AppointmentRepository appointmentRepository,
            AppointmentStaffRepository appointmentStaffRepository,
            CareStepInstanceRepository careStepInstanceRepository,
            CarePhotoRepository carePhotoRepository,
            PetRepository petRepository,
            OrganizationPetLinkRepository petLinkRepository,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this.appointmentRepository = appointmentRepository;
        this.appointmentStaffRepository = appointmentStaffRepository;
        this.careStepInstanceRepository = careStepInstanceRepository;
        this.carePhotoRepository = carePhotoRepository;
        this.petRepository = petRepository;
        this.petLinkRepository = petLinkRepository;
        this.organizationAccessGuard = organizationAccessGuard;
    }

    public List<CareJournalEntrySummaryDto> searchJournal(
            Long actorUserId,
            Long organizationId,
            LocalDate fromDate,
            LocalDate toDate,
            Long catalogId,
            Long employeeId,
            AppointmentStatus status,
            Long petId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.JOURNAL_VIEW
        );

        LocalDateTime fromTime = fromDate != null ? fromDate.atStartOfDay() : null;
        LocalDateTime toTime = toDate != null ? toDate.plusDays(1).atStartOfDay() : null;

        List<Appointment> candidates = appointmentRepository.searchByOrganization(
                organizationId, fromTime, toTime, status, null
        );
        if (candidates.isEmpty()) {
            return List.of();
        }

        // Scope by APPOINTMENT_VIEW_ALL vs APPOINTMENT_VIEW_OWN
        boolean canViewAll = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_ALL
        );
        Set<Long> allowedAppointmentIds = null;
        if (!canViewAll) {
            allowedAppointmentIds = new HashSet<>(
                    appointmentStaffRepository.findAssignedAppointmentIdsForUser(organizationId, actorUserId)
            );
            if (allowedAppointmentIds.isEmpty()) {
                return List.of();
            }
        }

        // Deduplicate by appointment ID (preserving query order) and apply petId & catalogId filters
        Map<Long, Appointment> uniqueAppointments = new LinkedHashMap<>();
        for (Appointment a : candidates) {
            if (allowedAppointmentIds != null && !allowedAppointmentIds.contains(a.getId())) {
                continue;
            }
            if (petId != null && !a.getPet().getId().equals(petId)) {
                continue;
            }
            if (catalogId != null && !appointmentHasCatalog(a, catalogId)) {
                continue;
            }
            uniqueAppointments.putIfAbsent(a.getId(), a);
        }

        if (uniqueAppointments.isEmpty()) {
            return List.of();
        }

        List<Long> apptIds = new ArrayList<>(uniqueAppointments.keySet());

        // Batch load active staff per appointment
        Map<Long, List<AppointmentStaff>> staffByAppt = new HashMap<>();
        for (AppointmentStaff ast : appointmentStaffRepository.findActiveByAppointmentIds(apptIds)) {
            staffByAppt.computeIfAbsent(ast.getAppointment().getId(), k -> new ArrayList<>()).add(ast);
        }

        // Apply employeeId filter (only keep appointments where employeeId is assigned)
        if (employeeId != null) {
            uniqueAppointments.entrySet().removeIf(entry -> {
                List<AppointmentStaff> assigned = staffByAppt.getOrDefault(entry.getKey(), List.of());
                return assigned.stream().noneMatch(s -> s.getEmployee().getId().equals(employeeId));
            });
            if (uniqueAppointments.isEmpty()) {
                return List.of();
            }
            apptIds = new ArrayList<>(uniqueAppointments.keySet());
        }

        // Batch load step counts per appointment
        Map<Long, Integer> totalStepsByAppt = new HashMap<>();
        Map<Long, Integer> completedStepsByAppt = new HashMap<>();
        for (Object[] row : careStepInstanceRepository.countStatusByAppointmentIds(apptIds)) {
            Long aid = (Long) row[0];
            CareStepStatus st = (CareStepStatus) row[1];
            int cnt = ((Number) row[2]).intValue();
            totalStepsByAppt.merge(aid, cnt, Integer::sum);
            if (st == CareStepStatus.COMPLETED) {
                completedStepsByAppt.merge(aid, cnt, Integer::sum);
            }
        }

        // Batch load photo counts by type per appointment
        Map<Long, Integer> beforeByAppt = new HashMap<>();
        Map<Long, Integer> afterByAppt = new HashMap<>();
        Map<Long, Integer> otherByAppt = new HashMap<>();
        for (Object[] row : carePhotoRepository.countByAppointmentIdsAndImageType(organizationId, apptIds)) {
            Long aid = (Long) row[0];
            CarePhotoType type = (CarePhotoType) row[1];
            int cnt = ((Number) row[2]).intValue();
            if (type == CarePhotoType.BEFORE) {
                beforeByAppt.merge(aid, cnt, Integer::sum);
            } else if (type == CarePhotoType.AFTER) {
                afterByAppt.merge(aid, cnt, Integer::sum);
            } else {
                otherByAppt.merge(aid, cnt, Integer::sum);
            }
        }

        List<CareJournalEntrySummaryDto> results = new ArrayList<>(uniqueAppointments.size());
        for (Appointment a : uniqueAppointments.values()) {
            Long aid = a.getId();
            List<String> serviceNames = a.getTasks().stream()
                    .map(AppointmentTask::getTaskNameSnapshot)
                    .toList();
            List<String> staffNames = staffByAppt.getOrDefault(aid, List.of()).stream()
                    .map(s -> s.getEmployee().getFullName())
                    .distinct()
                    .toList();

            results.add(new CareJournalEntrySummaryDto(
                    aid,
                    a.getCustomer().getId(),
                    a.getCustomer().getFullName(),
                    a.getCustomer().getPhone(),
                    a.getPet().getId(),
                    a.getPet().getName(),
                    a.getPet().getSpecies().getDisplayName(),
                    a.getPet().getBreed(),
                    a.getStartAt(),
                    a.getEndAt(),
                    a.getTotalDurationMinutes(),
                    a.getStatus(),
                    serviceNames,
                    staffNames,
                    totalStepsByAppt.getOrDefault(aid, 0),
                    completedStepsByAppt.getOrDefault(aid, 0),
                    beforeByAppt.getOrDefault(aid, 0),
                    afterByAppt.getOrDefault(aid, 0),
                    otherByAppt.getOrDefault(aid, 0),
                    a.getNotes()
            ));
        }
        return results;
    }

    public CareJournalDetailDto getJournalDetail(
            Long actorUserId,
            Long organizationId,
            Long appointmentId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.JOURNAL_VIEW
        );

        Appointment appointment = appointmentRepository.findWithDetailsByIdAndOrganizationId(appointmentId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhật ký chăm sóc thuộc cửa hàng hiện tại."));

        boolean canViewAll = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_ALL
        );
        if (!canViewAll) {
            boolean isAssigned = appointmentStaffRepository.existsActiveAssignmentForUser(
                    organizationId, appointmentId, actorUserId
            );
            if (!isAssigned) {
                throw new BusinessRuleException("Bạn chỉ có thể xem nhật ký của các lịch hẹn được phân công cho mình.");
            }
        }

        List<AppointmentStaffDto> activeStaff = appointmentStaffRepository
                .findAllByAppointmentIdWithDetails(appointmentId)
                .stream()
                .map(AppointmentStaffDto::from)
                .filter(AppointmentStaffDto::isActive)
                .toList();

        List<CareStepInstance> allSteps = careStepInstanceRepository.findAllByAppointmentId(appointmentId);
        Map<Long, List<CareStepInstanceDto>> stepsByTaskId = new LinkedHashMap<>();
        int totalSteps = 0;
        int completedSteps = 0;
        int skippedSteps = 0;
        for (CareStepInstance s : allSteps) {
            CareStepInstanceDto dto = CareStepInstanceDto.from(s);
            stepsByTaskId.computeIfAbsent(dto.appointmentTaskId(), k -> new ArrayList<>()).add(dto);
            totalSteps++;
            if (dto.status() == CareStepStatus.COMPLETED) {
                completedSteps++;
            } else if (dto.status() == CareStepStatus.SKIPPED) {
                skippedSteps++;
            }
        }

        List<CareTaskExecutionDto> taskDtos = appointment.getTasks().stream()
                .map(t -> CareTaskExecutionDto.from(t, stepsByTaskId.getOrDefault(t.getId(), List.of())))
                .toList();

        List<CarePhoto> photos = carePhotoRepository.findByOrganizationIdAndAppointmentId(organizationId, appointmentId);
        List<CarePhotoDto> beforePhotos = new ArrayList<>();
        List<CarePhotoDto> afterPhotos = new ArrayList<>();
        List<CarePhotoDto> otherPhotos = new ArrayList<>();
        for (CarePhoto p : photos) {
            CarePhotoDto dto = CarePhotoDto.from(p);
            if (dto.imageType() == CarePhotoType.BEFORE) {
                beforePhotos.add(dto);
            } else if (dto.imageType() == CarePhotoType.AFTER) {
                afterPhotos.add(dto);
            } else {
                otherPhotos.add(dto);
            }
        }

        return new CareJournalDetailDto(
                AppointmentDetailDto.from(appointment),
                activeStaff,
                taskDtos,
                beforePhotos,
                afterPhotos,
                otherPhotos,
                totalSteps,
                completedSteps,
                skippedSteps
        );
    }

    public PetCareHistoryDto getPetCareHistory(
            Long actorUserId,
            Long organizationId,
            Long petId,
            Long catalogId,
            AppointmentStatus status
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.JOURNAL_VIEW
        );

        Pet pet = petRepository.findById(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thú cưng #" + petId + "."));
        boolean belongsOrServiced = (pet.getOrganization() != null && pet.getOrganization().getId().equals(organizationId))
                || petLinkRepository.findActiveByOrganizationIdAndPetId(organizationId, petId).isPresent();
        if (!belongsOrServiced) {
            throw new ResourceNotFoundException("Thú cưng này không thuộc phạm vi phục vụ của cửa hàng hiện tại.");
        }

        List<CareJournalEntrySummaryDto> entries = searchJournal(
                actorUserId, organizationId, null, null, catalogId, null, status, petId
        );

        int completedVisits = (int) entries.stream()
                .filter(e -> e.status() == AppointmentStatus.COMPLETED)
                .count();

        Long customerId = !entries.isEmpty()
                ? entries.get(0).customerId()
                : (pet.getCustomer() != null ? pet.getCustomer().getId() : null);
        String customerName = !entries.isEmpty()
                ? entries.get(0).customerName()
                : (pet.getCustomer() != null ? pet.getCustomer().getFullName() : "Khách hàng");
        String customerPhone = !entries.isEmpty()
                ? entries.get(0).customerPhone()
                : (pet.getCustomer() != null ? pet.getCustomer().getPhone() : "");

        return new PetCareHistoryDto(
                pet.getId(),
                pet.getName(),
                pet.getSpecies().getDisplayName(),
                pet.getBreed(),
                customerId,
                customerName,
                customerPhone,
                entries.size(),
                completedVisits,
                entries
        );
    }

    /**
     * Produces a safe, controlled summary of a service visit suitable for sharing with a Pet Owner
     * without leaking internal shop notes, staff assignment history, internal pricing, or Household data.
     */
    public SharedCareSummaryDto buildSharedCareSummary(
            Long actorUserId,
            Long organizationId,
            Long appointmentId
    ) {
        var ctx = organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.JOURNAL_VIEW
        );
        CareJournalDetailDto detail = getJournalDetail(actorUserId, organizationId, appointmentId);
        List<String> serviceNames = detail.tasks().stream()
                .map(CareTaskExecutionDto::taskNameSnapshot)
                .toList();
        return new SharedCareSummaryDto(
                ctx.organizationName(),
                detail.appointment().petName(),
                detail.appointment().startAt(),
                detail.appointment().totalDurationMinutes(),
                detail.appointment().status(),
                serviceNames,
                detail.completedSteps(),
                detail.totalSteps(),
                detail.beforePhotos().size(),
                detail.afterPhotos().size()
        );
    }

    private boolean appointmentHasCatalog(Appointment appointment, Long catalogId) {
        return appointment.getTasks().stream()
                .anyMatch(t -> t.getCatalog() != null && t.getCatalog().getId().equals(catalogId));
    }
}
