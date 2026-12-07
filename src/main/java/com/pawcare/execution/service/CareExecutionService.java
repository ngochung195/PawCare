package com.pawcare.execution.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentStaffDto;
import com.pawcare.appointment.dto.AppointmentSummaryDto;
import com.pawcare.appointment.entity.Appointment;
import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.appointment.entity.AppointmentTask;
import com.pawcare.appointment.entity.AppointmentTaskStatus;
import com.pawcare.appointment.repository.AppointmentRepository;
import com.pawcare.appointment.repository.AppointmentStaffRepository;
import com.pawcare.appointment.service.AppointmentService;
import com.pawcare.appointment.service.AppointmentStaffService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.execution.dto.AdHocStepForm;
import com.pawcare.execution.dto.AppointmentExecutionDto;
import com.pawcare.execution.dto.CareStepInstanceDto;
import com.pawcare.execution.dto.CareTaskExecutionDto;
import com.pawcare.execution.dto.TodayExecutionItemDto;
import com.pawcare.execution.entity.CareStepInstance;
import com.pawcare.execution.entity.CareStepStatus;
import com.pawcare.execution.repository.CareStepInstanceRepository;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class CareExecutionService {

    public static final Set<CareStepStatus> UNRESOLVED_STEP_STATUSES = EnumSet.of(
            CareStepStatus.PENDING,
            CareStepStatus.IN_PROGRESS
    );

    private final AppointmentService appointmentService;
    private final AppointmentStaffService appointmentStaffService;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentStaffRepository appointmentStaffRepository;
    private final CareStepInstanceRepository stepInstanceRepository;
    private final UserRepository userRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public CareExecutionService(
            AppointmentService appointmentService,
            AppointmentStaffService appointmentStaffService,
            AppointmentRepository appointmentRepository,
            AppointmentStaffRepository appointmentStaffRepository,
            CareStepInstanceRepository stepInstanceRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard,
            AdminAuditLogService auditLogService
    ) {
        this.appointmentService = appointmentService;
        this.appointmentStaffService = appointmentStaffService;
        this.appointmentRepository = appointmentRepository;
        this.appointmentStaffRepository = appointmentStaffRepository;
        this.stepInstanceRepository = stepInstanceRepository;
        this.userRepository = userRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.auditLogService = auditLogService;
    }

    public CareExecutionService(
            AppointmentService appointmentService,
            AppointmentStaffService appointmentStaffService,
            AppointmentRepository appointmentRepository,
            AppointmentStaffRepository appointmentStaffRepository,
            CareStepInstanceRepository stepInstanceRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this(appointmentService, appointmentStaffService, appointmentRepository, appointmentStaffRepository,
                stepInstanceRepository, userRepository, organizationAccessGuard, null);
    }

    /**
     * Lists the work queue for a given date (default: today) with per-appointment step progress.
     * Staff with APPOINTMENT_VIEW_OWN only see appointments assigned to them; managers see all.
     */
    public List<TodayExecutionItemDto> listWorkQueue(
            Long actorUserId,
            Long organizationId,
            LocalDate workDate,
            AppointmentStatus statusFilter
    ) {
        LocalDate effectiveDate = workDate != null ? workDate : LocalDate.now();
        List<AppointmentSummaryDto> appointments = appointmentService.searchAppointments(
                actorUserId, organizationId, effectiveDate, statusFilter, null
        );
        if (appointments.isEmpty()) {
            return List.of();
        }

        List<Long> ids = appointments.stream().map(AppointmentSummaryDto::id).toList();
        Map<Long, Integer> totalByAppt = new HashMap<>();
        Map<Long, Integer> resolvedByAppt = new HashMap<>();
        for (Object[] row : stepInstanceRepository.countStatusByAppointmentIds(ids)) {
            Long apptId = (Long) row[0];
            CareStepStatus st = (CareStepStatus) row[1];
            int cnt = ((Number) row[2]).intValue();
            totalByAppt.merge(apptId, cnt, Integer::sum);
            if (st != null && st.isResolved()) {
                resolvedByAppt.merge(apptId, cnt, Integer::sum);
            }
        }

        return appointments.stream()
                .map(a -> new TodayExecutionItemDto(
                        a,
                        totalByAppt.getOrDefault(a.id(), 0),
                        resolvedByAppt.getOrDefault(a.id(), 0)
                ))
                .toList();
    }

    public AppointmentExecutionDto getExecutionDetail(
            Long actorUserId,
            Long organizationId,
            Long appointmentId
    ) {
        requireViewPermission(actorUserId, organizationId);
        Appointment appointment = requireAppointmentInOrganization(organizationId, appointmentId);

        boolean canViewAll = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_ALL
        );
        boolean isAssigned = appointmentStaffRepository.existsActiveAssignmentForUser(
                organizationId, appointmentId, actorUserId
        );
        if (!canViewAll && !isAssigned) {
            throw new BusinessRuleException("Bạn chỉ có thể xem các công việc được phân công cho mình.");
        }

        boolean hasPerform = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.EXECUTION_PERFORM
        );
        boolean canManage = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.APPOINTMENT_MANAGE
        );
        boolean canOperate = hasPerform && (canManage || isAssigned);

        List<AppointmentStaffDto> activeStaff = appointmentStaffRepository
                .findAllByAppointmentIdWithDetails(appointmentId)
                .stream()
                .map(AppointmentStaffDto::from)
                .filter(AppointmentStaffDto::isActive)
                .toList();

        List<CareStepInstance> allSteps = stepInstanceRepository.findAllByAppointmentId(appointmentId);
        Map<Long, List<CareStepInstanceDto>> stepsByTaskId = new LinkedHashMap<>();
        int totalSteps = 0;
        int resolvedSteps = 0;
        int unresolvedRequired = 0;

        for (CareStepInstance s : allSteps) {
            CareStepInstanceDto dto = CareStepInstanceDto.from(s);
            stepsByTaskId.computeIfAbsent(dto.appointmentTaskId(), k -> new ArrayList<>()).add(dto);
            totalSteps++;
            if (dto.isResolved()) {
                resolvedSteps++;
            } else if (dto.required()) {
                unresolvedRequired++;
            }
        }

        List<CareTaskExecutionDto> taskDtos = appointment.getTasks().stream()
                .map(t -> CareTaskExecutionDto.from(t, stepsByTaskId.getOrDefault(t.getId(), List.of())))
                .toList();

        return new AppointmentExecutionDto(
                AppointmentDetailDto.from(appointment),
                activeStaff,
                taskDtos,
                totalSteps,
                resolvedSteps,
                unresolvedRequired,
                canOperate,
                canManage
        );
    }

    @Transactional
    public AppointmentDetailDto startAppointmentExecution(
            Long actorUserId,
            Long organizationId,
            Long appointmentId
    ) {
        Appointment appointment = requireAuthorizedExecutionOperator(actorUserId, organizationId, appointmentId);
        if (appointment.getStatus() != AppointmentStatus.CONFIRMED) {
            throw new BusinessRuleException(
                    "Chỉ có thể bắt đầu thực hiện lịch hẹn khi đang ở trạng thái Đã xác nhận (hiện tại: "
                            + appointment.getStatus().getDisplayName() + ")."
            );
        }

        User actor = requireUser(actorUserId);
        appointment.setStatus(AppointmentStatus.IN_PROGRESS);
        appointment.setUpdatedBy(actor);
        return AppointmentDetailDto.from(appointmentRepository.saveAndFlush(appointment));
    }

    @Transactional
    public CareStepInstanceDto startStep(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            Long stepId
    ) {
        Appointment appointment = requireAuthorizedExecutionOperator(actorUserId, organizationId, appointmentId);
        requireInProgressAppointment(appointment);

        CareStepInstance step = requireStepInAppointment(organizationId, appointmentId, stepId);
        if (step.getStatus() != CareStepStatus.PENDING) {
            throw new BusinessRuleException(
                    "Chỉ có thể bắt đầu bước đang ở trạng thái Chờ thực hiện (hiện tại: " + step.getStatus().getDisplayName() + ")."
            );
        }

        Map<String, Object> before = snapshotStep(step);
        User actor = requireUser(actorUserId);
        step.setStatus(CareStepStatus.IN_PROGRESS);
        step.setPerformedBy(actor);
        step.setPerformedAt(Instant.now());
        CareStepInstance saved = stepInstanceRepository.saveAndFlush(step);

        syncParentTaskStatus(step.getAppointmentTask());
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.CARE_STEP_UPDATED,
                    "CARE_STEP",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Bắt đầu bước \"" + saved.getTitleSnapshot() + "\" (lịch hẹn #" + appointmentId + ").",
                    before,
                    snapshotStep(saved)
            );
        }
        return CareStepInstanceDto.from(saved);
    }

    @Transactional
    public CareStepInstanceDto completeStep(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            Long stepId,
            String notes
    ) {
        Appointment appointment = requireAuthorizedExecutionOperator(actorUserId, organizationId, appointmentId);
        requireInProgressAppointment(appointment);

        CareStepInstance step = requireStepInAppointment(organizationId, appointmentId, stepId);
        if (step.getStatus() == CareStepStatus.COMPLETED) {
            throw new BusinessRuleException("Bước này đã được hoàn thành trước đó.");
        }
        if (step.getStatus() == CareStepStatus.SKIPPED) {
            throw new BusinessRuleException("Bước này đã bị bỏ qua, không thể đánh dấu hoàn thành.");
        }

        Map<String, Object> before = snapshotStep(step);
        User actor = requireUser(actorUserId);
        step.setStatus(CareStepStatus.COMPLETED);
        step.setPerformedBy(actor);
        step.setPerformedAt(Instant.now());
        if (notes != null && !notes.isBlank()) {
            step.setNotes(notes);
        }
        CareStepInstance saved = stepInstanceRepository.saveAndFlush(step);

        syncParentTaskStatus(step.getAppointmentTask());
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.CARE_STEP_UPDATED,
                    "CARE_STEP",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Hoàn thành bước \"" + saved.getTitleSnapshot() + "\" (lịch hẹn #" + appointmentId + ").",
                    before,
                    snapshotStep(saved)
            );
        }
        return CareStepInstanceDto.from(saved);
    }

    @Transactional
    public CareStepInstanceDto skipStep(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            Long stepId,
            String reason
    ) {
        Appointment appointment = requireAuthorizedExecutionOperator(actorUserId, organizationId, appointmentId);
        requireInProgressAppointment(appointment);

        CareStepInstance step = requireStepInAppointment(organizationId, appointmentId, stepId);
        if (step.getStatus().isResolved()) {
            throw new BusinessRuleException("Bước này đã được xử lý (" + step.getStatus().getDisplayName() + ").");
        }

        boolean canSkipRequired = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.APPOINTMENT_MANAGE
        );
        if (step.isRequired() && !canSkipRequired) {
            throw new BusinessRuleException(
                    "Bạn không có quyền bỏ qua bước bắt buộc \"" + step.getTitleSnapshot()
                            + "\". Cần quyền Quản lý lịch hẹn (Chủ cửa hàng / Quản lý)."
            );
        }
        if (reason == null || reason.isBlank()) {
            throw new BusinessRuleException("Vui lòng nhập lý do bỏ qua bước thực hiện.");
        }

        Map<String, Object> before = snapshotStep(step);
        User actor = requireUser(actorUserId);
        step.setStatus(CareStepStatus.SKIPPED);
        step.setNotes(reason);
        step.setPerformedBy(actor);
        step.setPerformedAt(Instant.now());
        CareStepInstance saved = stepInstanceRepository.saveAndFlush(step);

        syncParentTaskStatus(step.getAppointmentTask());
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.CARE_STEP_UPDATED,
                    "CARE_STEP",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Bỏ qua bước \"" + saved.getTitleSnapshot() + "\" (lịch hẹn #" + appointmentId + ").",
                    before,
                    snapshotStep(saved)
            );
        }
        return CareStepInstanceDto.from(saved);
    }

    @Transactional
    public CareStepInstanceDto updateStepNotes(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            Long stepId,
            String notes
    ) {
        Appointment appointment = requireAuthorizedExecutionOperator(actorUserId, organizationId, appointmentId);
        requireInProgressAppointment(appointment);

        CareStepInstance step = requireStepInAppointment(organizationId, appointmentId, stepId);
        User actor = requireUser(actorUserId);
        step.setNotes(notes);
        step.setPerformedBy(actor);
        step.setPerformedAt(Instant.now());
        return CareStepInstanceDto.from(stepInstanceRepository.saveAndFlush(step));
    }

    @Transactional
    public CareStepInstanceDto addAdHocStep(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            Long taskId,
            AdHocStepForm form
    ) {
        Appointment appointment = requireAuthorizedExecutionOperator(actorUserId, organizationId, appointmentId);
        requireInProgressAppointment(appointment);

        if (form == null || form.getTitle() == null || form.getTitle().isBlank()) {
            throw new BusinessRuleException("Vui lòng nhập tên bước phát sinh.");
        }

        AppointmentTask task = appointment.getTasks().stream()
                .filter(t -> t.getId().equals(taskId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ thuộc lịch hẹn này."));

        int nextOrder = stepInstanceRepository.findMaxStepOrderByTaskId(task.getId()) + 1;
        User actor = requireUser(actorUserId);

        CareStepInstance adHoc = new CareStepInstance();
        adHoc.setAppointmentTask(task);
        adHoc.setStepOrder(nextOrder);
        adHoc.setTitleSnapshot(form.getTitle());
        adHoc.setInstructionsSnapshot(form.getInstructions());
        adHoc.setRequirePhotoSnapshot(false);
        adHoc.setRequired(false);
        adHoc.setAdHoc(true);
        adHoc.setStatus(CareStepStatus.PENDING);
        adHoc.setNotes(form.getNotes());
        adHoc.setPerformedBy(actor);
        adHoc.setPerformedAt(Instant.now());

        CareStepInstance saved = stepInstanceRepository.saveAndFlush(adHoc);
        syncParentTaskStatus(task);
        return CareStepInstanceDto.from(saved);
    }

    @Transactional
    public AppointmentDetailDto completeAppointmentExecution(
            Long actorUserId,
            Long organizationId,
            Long appointmentId
    ) {
        Appointment appointment = requireAuthorizedExecutionOperator(actorUserId, organizationId, appointmentId);
        if (appointment.getStatus() != AppointmentStatus.IN_PROGRESS) {
            throw new BusinessRuleException(
                    "Chỉ có thể hoàn thành lịch hẹn khi đang ở trạng thái Đang thực hiện (hiện tại: "
                            + appointment.getStatus().getDisplayName() + ")."
            );
        }

        long unresolvedRequired = stepInstanceRepository.countUnresolvedRequiredSteps(
                appointmentId, UNRESOLVED_STEP_STATUSES
        );
        if (unresolvedRequired > 0) {
            throw new BusinessRuleException(
                    "Không thể hoàn thành lịch hẹn vì còn " + unresolvedRequired
                            + " bước bắt buộc chưa được hoàn thành (hoặc bỏ qua hợp lệ)."
            );
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("appointmentId", appointment.getId());
        before.put("status", appointment.getStatus().name());

        User actor = requireUser(actorUserId);
        appointment.setStatus(AppointmentStatus.COMPLETED);
        appointment.setUpdatedBy(actor);
        for (AppointmentTask task : appointment.getTasks()) {
            if (task.getStatus() == AppointmentTaskStatus.PENDING || task.getStatus() == AppointmentTaskStatus.IN_PROGRESS) {
                task.setStatus(AppointmentTaskStatus.COMPLETED);
            }
        }
        Appointment saved = appointmentRepository.saveAndFlush(appointment);
        if (auditLogService != null) {
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("appointmentId", saved.getId());
            after.put("status", saved.getStatus().name());
            after.put("petName", saved.getPet() != null ? saved.getPet().getName() : null);
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.APPOINTMENT_COMPLETED,
                    "APPOINTMENT",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Hoàn thành thực hiện lịch hẹn #" + saved.getId() + ".",
                    before,
                    after
            );
        }
        return AppointmentDetailDto.from(saved);
    }

    private Map<String, Object> snapshotStep(CareStepInstance s) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("stepId", s.getId());
        snap.put("title", s.getTitleSnapshot());
        snap.put("status", s.getStatus() != null ? s.getStatus().name() : null);
        snap.put("notes", s.getNotes());
        return snap;
    }

    private void syncParentTaskStatus(AppointmentTask task) {
        List<CareStepInstance> steps = stepInstanceRepository.findAllByAppointmentTaskId(task.getId());
        if (steps.isEmpty()) {
            return;
        }
        boolean allResolved = steps.stream().allMatch(s -> s.getStatus().isResolved());
        boolean anyStartedOrResolved = steps.stream().anyMatch(s -> s.getStatus() != CareStepStatus.PENDING);

        if (allResolved) {
            task.setStatus(AppointmentTaskStatus.COMPLETED);
        } else if (anyStartedOrResolved) {
            task.setStatus(AppointmentTaskStatus.IN_PROGRESS);
        } else {
            task.setStatus(AppointmentTaskStatus.PENDING);
        }
    }

    private Appointment requireAuthorizedExecutionOperator(Long actorUserId, Long organizationId, Long appointmentId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EXECUTION_PERFORM
        );
        Appointment appointment = requireAppointmentInOrganization(organizationId, appointmentId);
        boolean canManage = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.APPOINTMENT_MANAGE
        );
        if (!canManage) {
            appointmentStaffService.requireAssignedActiveEmployee(organizationId, appointmentId, actorUserId);
        }
        return appointment;
    }

    private void requireInProgressAppointment(Appointment appointment) {
        if (appointment.getStatus() != AppointmentStatus.IN_PROGRESS) {
            throw new BusinessRuleException(
                    "Chỉ có thể thao tác trên các bước khi lịch hẹn đang ở trạng thái Đang thực hiện (hiện tại: "
                            + appointment.getStatus().getDisplayName() + ")."
            );
        }
    }

    private CareStepInstance requireStepInAppointment(Long organizationId, Long appointmentId, Long stepId) {
        CareStepInstance step = stepInstanceRepository.findByIdAndOrganizationId(stepId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bước thực hiện thuộc cửa hàng hiện tại."));
        if (!step.getAppointmentTask().getAppointment().getId().equals(appointmentId)) {
            throw new ResourceNotFoundException("Bước thực hiện không thuộc lịch hẹn #" + appointmentId + ".");
        }
        return step;
    }

    private Appointment requireAppointmentInOrganization(Long organizationId, Long appointmentId) {
        if (appointmentId == null || appointmentId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy lịch hẹn.");
        }
        return appointmentRepository.findWithDetailsByIdAndOrganizationId(appointmentId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch hẹn thuộc cửa hàng hiện tại."));
    }

    private void requireViewPermission(Long actorUserId, Long organizationId) {
        boolean canView = organizationAccessGuard.hasPermission(actorUserId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_ALL)
                || organizationAccessGuard.hasPermission(actorUserId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_OWN)
                || organizationAccessGuard.hasPermission(actorUserId, organizationId, PermissionMatrix.EXECUTION_PERFORM);
        if (!canView) {
            organizationAccessGuard.requirePermission(
                    actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EXECUTION_PERFORM
            );
        } else {
            organizationAccessGuard.requireMembership(actorUserId, organizationId);
        }
    }

    private User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người thực hiện."));
    }
}
