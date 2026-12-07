package com.pawcare.shift.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.employee.dto.EmployeeSummaryDto;
import com.pawcare.employee.entity.EmployeeProfile;
import com.pawcare.employee.entity.EmploymentStatus;
import com.pawcare.employee.repository.EmployeeProfileRepository;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.shift.dto.ShiftAssignmentDto;
import com.pawcare.shift.dto.ShiftAssignmentForm;
import com.pawcare.shift.dto.WorkShiftDto;
import com.pawcare.shift.dto.WorkShiftForm;
import com.pawcare.shift.entity.ShiftAssignment;
import com.pawcare.shift.entity.ShiftAssignmentStatus;
import com.pawcare.shift.entity.WorkShift;
import com.pawcare.shift.entity.WorkShiftStatus;
import com.pawcare.shift.repository.ShiftAssignmentRepository;
import com.pawcare.shift.repository.WorkShiftRepository;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@Transactional(readOnly = true)
public class ShiftService {

    private static final Set<ShiftAssignmentStatus> BLOCKING_OVERLAP_STATUSES = EnumSet.of(
            ShiftAssignmentStatus.SCHEDULED,
            ShiftAssignmentStatus.WORKING,
            ShiftAssignmentStatus.COMPLETED
    );

    private static final Set<ShiftAssignmentStatus> APPOINTMENT_ELIGIBLE_STATUSES = EnumSet.of(
            ShiftAssignmentStatus.SCHEDULED,
            ShiftAssignmentStatus.WORKING
    );

    private final WorkShiftRepository workShiftRepository;
    private final ShiftAssignmentRepository shiftAssignmentRepository;
    private final EmployeeProfileRepository employeeRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public ShiftService(
            WorkShiftRepository workShiftRepository,
            ShiftAssignmentRepository shiftAssignmentRepository,
            EmployeeProfileRepository employeeRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard,
            AdminAuditLogService auditLogService
    ) {
        this.workShiftRepository = workShiftRepository;
        this.shiftAssignmentRepository = shiftAssignmentRepository;
        this.employeeRepository = employeeRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.auditLogService = auditLogService;
    }

    public ShiftService(
            WorkShiftRepository workShiftRepository,
            ShiftAssignmentRepository shiftAssignmentRepository,
            EmployeeProfileRepository employeeRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this(workShiftRepository, shiftAssignmentRepository, employeeRepository, organizationRepository,
                userRepository, organizationAccessGuard, null);
    }

    // ==================== WorkShift Templates ====================

    public List<WorkShiftDto> listShiftTemplates(Long actorUserId, Long organizationId, boolean activeOnly) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_VIEW
        );
        List<WorkShift> shifts = activeOnly
                ? workShiftRepository.findByOrganizationIdAndStatusOrderByStartTimeAscNameAsc(organizationId, WorkShiftStatus.ACTIVE)
                : workShiftRepository.findByOrganizationIdOrderByStartTimeAscNameAsc(organizationId);
        return shifts.stream().map(WorkShiftDto::from).toList();
    }

    @Transactional
    public WorkShiftDto createShiftTemplate(Long actorUserId, Long organizationId, WorkShiftForm form) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );
        validateShiftTimes(form.getStartTime(), form.getEndTime());

        String normalizedName = form.getName().trim().replaceAll("\\s+", " ");
        if (workShiftRepository.existsByOrganizationIdAndNameIgnoreCase(organizationId, normalizedName)) {
            throw new BusinessRuleException("Tên mẫu ca \"" + normalizedName + "\" đã tồn tại trong cửa hàng.");
        }

        Organization shop = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy cửa hàng #" + organizationId + "."));

        WorkShift shift = new WorkShift();
        shift.setOrganization(shop);
        shift.setName(normalizedName);
        shift.setStartTime(form.getStartTime());
        shift.setEndTime(form.getEndTime());
        shift.setStatus(WorkShiftStatus.ACTIVE);

        return WorkShiftDto.from(workShiftRepository.saveAndFlush(shift));
    }

    @Transactional
    public WorkShiftDto updateShiftTemplate(Long actorUserId, Long organizationId, Long shiftId, WorkShiftForm form) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );
        validateShiftTimes(form.getStartTime(), form.getEndTime());

        WorkShift shift = requireShiftInOrganization(organizationId, shiftId);
        String normalizedName = form.getName().trim().replaceAll("\\s+", " ");
        if (workShiftRepository.existsByOrganizationIdAndNameIgnoreCaseAndIdNot(organizationId, normalizedName, shift.getId())) {
            throw new BusinessRuleException("Tên mẫu ca \"" + normalizedName + "\" đã tồn tại trong cửa hàng.");
        }

        shift.setName(normalizedName);
        shift.setStartTime(form.getStartTime());
        shift.setEndTime(form.getEndTime());
        return WorkShiftDto.from(workShiftRepository.saveAndFlush(shift));
    }

    @Transactional
    public WorkShiftDto toggleShiftTemplateStatus(Long actorUserId, Long organizationId, Long shiftId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );
        WorkShift shift = requireShiftInOrganization(organizationId, shiftId);
        shift.setStatus(shift.getStatus() == WorkShiftStatus.ACTIVE ? WorkShiftStatus.INACTIVE : WorkShiftStatus.ACTIVE);
        return WorkShiftDto.from(workShiftRepository.saveAndFlush(shift));
    }

    // ==================== Shift Schedule Queries ====================

    /**
     * Lists shop employees for schedule filtering (requires only SHIFT_VIEW so staff can filter
     * their own shifts or view colleagues' schedules without needing full EMPLOYEE_VIEW access).
     */
    public List<EmployeeSummaryDto> listEmployeesForScheduleFilter(Long actorUserId, Long organizationId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_VIEW
        );
        return employeeRepository.searchByOrganization(organizationId, null, null)
                .stream()
                .filter(e -> e.getEmploymentStatus() != EmploymentStatus.RESIGNED)
                .map(EmployeeSummaryDto::from)
                .toList();
    }

    public List<ShiftAssignmentDto> getDailySchedule(
            Long actorUserId,
            Long organizationId,
            LocalDate workDate,
            Long employeeId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_VIEW
        );
        LocalDate date = workDate != null ? workDate : LocalDate.now();
        return shiftAssignmentRepository.findScheduleRange(organizationId, date, date, employeeId)
                .stream()
                .map(ShiftAssignmentDto::from)
                .toList();
    }

    public List<ShiftAssignmentDto> getWeeklySchedule(
            Long actorUserId,
            Long organizationId,
            LocalDate anyDateInWeek,
            Long employeeId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_VIEW
        );
        LocalDate anchor = anyDateInWeek != null ? anyDateInWeek : LocalDate.now();
        LocalDate weekStart = anchor.with(DayOfWeek.MONDAY);
        LocalDate weekEnd = weekStart.plusDays(6);
        return shiftAssignmentRepository.findScheduleRange(organizationId, weekStart, weekEnd, employeeId)
                .stream()
                .map(ShiftAssignmentDto::from)
                .toList();
    }

    public ShiftAssignmentDto getAssignmentDetail(Long actorUserId, Long organizationId, Long assignmentId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_VIEW
        );
        return ShiftAssignmentDto.from(requireAssignmentInOrganization(organizationId, assignmentId));
    }

    // ==================== Shift Assignment Operations ====================

    @Transactional
    public ShiftAssignmentDto assignShift(Long actorUserId, Long organizationId, ShiftAssignmentForm form) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );
        if (form.getWorkDate() == null) {
            throw new BusinessRuleException("Vui lòng chọn ngày làm việc hợp lệ.");
        }

        WorkShift shift = requireShiftInOrganization(organizationId, form.getShiftId());
        if (shift.getStatus() != WorkShiftStatus.ACTIVE) {
            throw new BusinessRuleException("Mẫu ca \"" + shift.getName() + "\" hiện đã ngừng sử dụng.");
        }

        EmployeeProfile employee = requireEligibleShopEmployee(organizationId, form.getEmployeeId());
        LocalDateTime startAt = LocalDateTime.of(form.getWorkDate(), shift.getStartTime());
        LocalDateTime endAt = computeEndDateTime(form.getWorkDate(), shift.getStartTime(), shift.getEndTime());

        checkNoOverlap(employee, startAt, endAt, null);

        User creator = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người tạo."));

        ShiftAssignment assignment = new ShiftAssignment();
        assignment.setOrganization(shift.getOrganization());
        assignment.setShift(shift);
        assignment.setEmployee(employee);
        assignment.setWorkDate(form.getWorkDate());
        assignment.setStartAt(startAt);
        assignment.setEndAt(endAt);
        assignment.setStatus(ShiftAssignmentStatus.SCHEDULED);
        assignment.setNotes(form.getNotes());
        assignment.setCreatedBy(creator);

        ShiftAssignment saved = shiftAssignmentRepository.saveAndFlush(assignment);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.SHIFT_ASSIGNMENT_CHANGED,
                    "SHIFT_ASSIGNMENT",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Phân công ca \"" + shift.getName() + "\" cho " + employee.getFullName() + " ngày " + form.getWorkDate() + ".",
                    null,
                    snapshotShiftAssignment(saved)
            );
        }
        return ShiftAssignmentDto.from(saved);
    }

    @Transactional
    public ShiftAssignmentDto changeShiftAssignment(
            Long actorUserId,
            Long organizationId,
            Long assignmentId,
            ShiftAssignmentForm form
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );
        ShiftAssignment assignment = requireAssignmentInOrganization(organizationId, assignmentId);
        if (assignment.getStatus() != ShiftAssignmentStatus.SCHEDULED) {
            throw new BusinessRuleException("Chỉ có thể đổi ca khi lịch phân công đang ở trạng thái Đã phân công.");
        }
        if (form.getWorkDate() == null) {
            throw new BusinessRuleException("Vui lòng chọn ngày làm việc hợp lệ.");
        }

        WorkShift newShift = requireShiftInOrganization(organizationId, form.getShiftId());
        if (newShift.getStatus() != WorkShiftStatus.ACTIVE) {
            throw new BusinessRuleException("Mẫu ca \"" + newShift.getName() + "\" hiện đã ngừng sử dụng.");
        }

        EmployeeProfile newEmployee = requireEligibleShopEmployee(organizationId, form.getEmployeeId());
        LocalDateTime newStartAt = LocalDateTime.of(form.getWorkDate(), newShift.getStartTime());
        LocalDateTime newEndAt = computeEndDateTime(form.getWorkDate(), newShift.getStartTime(), newShift.getEndTime());

        checkNoOverlap(newEmployee, newStartAt, newEndAt, assignment.getId());

        Map<String, Object> before = snapshotShiftAssignment(assignment);
        assignment.setShift(newShift);
        assignment.setEmployee(newEmployee);
        assignment.setWorkDate(form.getWorkDate());
        assignment.setStartAt(newStartAt);
        assignment.setEndAt(newEndAt);
        assignment.setNotes(form.getNotes());

        ShiftAssignment saved = shiftAssignmentRepository.saveAndFlush(assignment);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.SHIFT_ASSIGNMENT_CHANGED,
                    "SHIFT_ASSIGNMENT",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Cập nhật phân công ca #" + saved.getId() + " (" + newShift.getName() + " - " + newEmployee.getFullName() + ").",
                    before,
                    snapshotShiftAssignment(saved)
            );
        }
        return ShiftAssignmentDto.from(saved);
    }

    @Transactional
    public ShiftAssignmentDto startShift(Long actorUserId, Long organizationId, Long assignmentId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );
        ShiftAssignment assignment = requireAssignmentInOrganization(organizationId, assignmentId);
        if (assignment.getStatus() != ShiftAssignmentStatus.SCHEDULED) {
            throw new BusinessRuleException("Chỉ có thể bắt đầu ca từ trạng thái Đã phân công.");
        }
        if (assignment.getEmployee().getEmploymentStatus() != EmploymentStatus.ACTIVE) {
            throw new BusinessRuleException("Nhân viên không ở trạng thái Đang làm việc, không thể bắt đầu ca.");
        }
        assignment.setStatus(ShiftAssignmentStatus.WORKING);
        return ShiftAssignmentDto.from(shiftAssignmentRepository.saveAndFlush(assignment));
    }

    @Transactional
    public ShiftAssignmentDto completeShift(Long actorUserId, Long organizationId, Long assignmentId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );
        ShiftAssignment assignment = requireAssignmentInOrganization(organizationId, assignmentId);
        if (assignment.getStatus() != ShiftAssignmentStatus.WORKING) {
            throw new BusinessRuleException("Chỉ có thể kết thúc ca khi nhân viên đang ở trạng thái Đang làm ca.");
        }
        assignment.setStatus(ShiftAssignmentStatus.COMPLETED);
        return ShiftAssignmentDto.from(shiftAssignmentRepository.saveAndFlush(assignment));
    }

    @Transactional
    public ShiftAssignmentDto cancelShift(Long actorUserId, Long organizationId, Long assignmentId, String reason) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );
        ShiftAssignment assignment = requireAssignmentInOrganization(organizationId, assignmentId);
        if (assignment.getStatus() != ShiftAssignmentStatus.SCHEDULED) {
            throw new BusinessRuleException("Chỉ có thể hủy ca khi lịch đang ở trạng thái Đã phân công.");
        }
        Map<String, Object> before = snapshotShiftAssignment(assignment);
        assignment.setStatus(ShiftAssignmentStatus.OFF);
        if (reason != null && !reason.isBlank()) {
            assignment.setNotes(reason.trim());
        }
        ShiftAssignment saved = shiftAssignmentRepository.saveAndFlush(assignment);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.SHIFT_ASSIGNMENT_CHANGED,
                    "SHIFT_ASSIGNMENT",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Hủy ca phân công #" + saved.getId() + " của " + saved.getEmployee().getFullName() + ".",
                    before,
                    snapshotShiftAssignment(saved)
            );
        }
        return ShiftAssignmentDto.from(saved);
    }

    private Map<String, Object> snapshotShiftAssignment(ShiftAssignment a) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", a.getId());
        snap.put("shiftName", a.getShift() != null ? a.getShift().getName() : null);
        snap.put("employeeId", a.getEmployee() != null ? a.getEmployee().getId() : null);
        snap.put("employeeName", a.getEmployee() != null ? a.getEmployee().getFullName() : null);
        snap.put("workDate", a.getWorkDate() != null ? a.getWorkDate().toString() : null);
        snap.put("status", a.getStatus() != null ? a.getStatus().name() : null);
        snap.put("notes", a.getNotes());
        return snap;
    }

    @Transactional
    public ShiftAssignmentDto markAbsent(Long actorUserId, Long organizationId, Long assignmentId, String reason) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.SHIFT_MANAGE
        );
        ShiftAssignment assignment = requireAssignmentInOrganization(organizationId, assignmentId);
        if (assignment.getStatus() != ShiftAssignmentStatus.SCHEDULED) {
            throw new BusinessRuleException("Chỉ có thể đánh dấu vắng mặt cho ca đang ở trạng thái Đã phân công.");
        }
        assignment.setStatus(ShiftAssignmentStatus.ABSENT);
        if (reason != null && !reason.isBlank()) {
            assignment.setNotes(reason.trim());
        }
        return ShiftAssignmentDto.from(shiftAssignmentRepository.saveAndFlush(assignment));
    }

    /**
     * Appointment readiness check: an employee can receive an Appointment in [startAt, endAt]
     * ONLY if they belong to the Shop, are ACTIVE, and have an active SCHEDULED/WORKING shift
     * covering that interval (OFF, ABSENT, RESIGNED, ON_LEAVE are strictly rejected).
     */
    public boolean isEmployeeAvailableForAppointment(
            Long organizationId,
            Long employeeId,
            LocalDateTime appointmentStart,
            LocalDateTime appointmentEnd
    ) {
        if (appointmentStart == null || appointmentEnd == null || !appointmentEnd.isAfter(appointmentStart)) {
            return false;
        }
        EmployeeProfile employee = employeeRepository.findByIdAndOrganizationId(employeeId, organizationId).orElse(null);
        if (employee == null || employee.getEmploymentStatus() != EmploymentStatus.ACTIVE) {
            return false;
        }
        return shiftAssignmentRepository.existsAvailableShiftCovering(
                organizationId, employeeId, appointmentStart, appointmentEnd, APPOINTMENT_ELIGIBLE_STATUSES
        );
    }

    public static LocalDateTime computeEndDateTime(LocalDate workDate, LocalTime startTime, LocalTime endTime) {
        if (endTime.isAfter(startTime)) {
            return LocalDateTime.of(workDate, endTime);
        }
        // Overnight shift (e.g. 21:00 -> 06:00 next day)
        return LocalDateTime.of(workDate.plusDays(1), endTime);
    }

    private void validateShiftTimes(LocalTime startTime, LocalTime endTime) {
        if (startTime == null || endTime == null) {
            throw new BusinessRuleException("Vui lòng nhập đầy đủ giờ bắt đầu và giờ kết thúc.");
        }
        if (startTime.equals(endTime)) {
            throw new BusinessRuleException("Giờ bắt đầu và giờ kết thúc của ca làm việc không được trùng nhau.");
        }
    }

    private EmployeeProfile requireEligibleShopEmployee(Long organizationId, Long employeeId) {
        if (employeeId == null || employeeId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy nhân viên cần phân công.");
        }
        EmployeeProfile employee = employeeRepository.findByIdAndOrganizationId(employeeId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Nhân viên không thuộc cửa hàng hiện tại."));

        if (employee.getEmploymentStatus() == EmploymentStatus.RESIGNED) {
            throw new BusinessRuleException("Nhân viên " + employee.getFullName() + " đã nghỉ việc, không thể phân công ca mới.");
        }
        if (employee.getEmploymentStatus() == EmploymentStatus.ON_LEAVE) {
            throw new BusinessRuleException("Nhân viên " + employee.getFullName() + " đang tạm nghỉ phép, không thể phân công ca mới.");
        }
        return employee;
    }

    private void checkNoOverlap(EmployeeProfile employee, LocalDateTime newStartAt, LocalDateTime newEndAt, Long excludeId) {
        if (!newEndAt.isAfter(newStartAt)) {
            throw new BusinessRuleException("Thời gian kết thúc ca phải sau thời gian bắt đầu.");
        }
        boolean overlaps = shiftAssignmentRepository.existsOverlappingShift(
                employee.getId(), newStartAt, newEndAt, BLOCKING_OVERLAP_STATUSES, excludeId
        );
        if (overlaps) {
            throw new BusinessRuleException(
                    "Nhân viên " + employee.getFullName() + " đã có ca làm việc bị chồng lấn trong khung giờ này."
            );
        }
    }

    private WorkShift requireShiftInOrganization(Long organizationId, Long shiftId) {
        if (shiftId == null || shiftId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy mẫu ca làm việc.");
        }
        return workShiftRepository.findByIdAndOrganizationId(shiftId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy mẫu ca làm việc trong cửa hàng hiện tại."));
    }

    private ShiftAssignment requireAssignmentInOrganization(Long organizationId, Long assignmentId) {
        if (assignmentId == null || assignmentId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy lịch phân công ca.");
        }
        return shiftAssignmentRepository.findWithDetailsByIdAndOrganizationId(assignmentId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch phân công ca trong cửa hàng hiện tại."));
    }
}
