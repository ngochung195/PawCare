package com.pawcare.appointment.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.appointment.dto.AppointmentStaffDto;
import com.pawcare.appointment.dto.EmployeeAvailabilityDto;
import com.pawcare.appointment.entity.Appointment;
import com.pawcare.appointment.entity.AppointmentStaff;
import com.pawcare.appointment.entity.AppointmentStaffStatus;
import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.appointment.entity.StaffAssignmentRole;
import com.pawcare.appointment.repository.AppointmentRepository;
import com.pawcare.appointment.repository.AppointmentStaffRepository;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.employee.entity.EmployeeProfile;
import com.pawcare.employee.entity.EmploymentStatus;
import com.pawcare.employee.repository.EmployeeProfileRepository;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.shift.entity.ShiftAssignmentStatus;
import com.pawcare.shift.repository.ShiftAssignmentRepository;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@Transactional(readOnly = true)
public class AppointmentStaffService {

    public static final Set<AppointmentStatus> BUSY_APPOINTMENT_STATUSES = EnumSet.of(
            AppointmentStatus.PENDING,
            AppointmentStatus.CONFIRMED,
            AppointmentStatus.IN_PROGRESS
    );

    public static final Set<ShiftAssignmentStatus> AVAILABLE_SHIFT_STATUSES = EnumSet.of(
            ShiftAssignmentStatus.SCHEDULED,
            ShiftAssignmentStatus.WORKING
    );

    private final AppointmentRepository appointmentRepository;
    private final AppointmentStaffRepository appointmentStaffRepository;
    private final EmployeeProfileRepository employeeRepository;
    private final ShiftAssignmentRepository shiftAssignmentRepository;
    private final UserRepository userRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public AppointmentStaffService(
            AppointmentRepository appointmentRepository,
            AppointmentStaffRepository appointmentStaffRepository,
            EmployeeProfileRepository employeeRepository,
            ShiftAssignmentRepository shiftAssignmentRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard,
            AdminAuditLogService auditLogService
    ) {
        this.appointmentRepository = appointmentRepository;
        this.appointmentStaffRepository = appointmentStaffRepository;
        this.employeeRepository = employeeRepository;
        this.shiftAssignmentRepository = shiftAssignmentRepository;
        this.userRepository = userRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.auditLogService = auditLogService;
    }

    public AppointmentStaffService(
            AppointmentRepository appointmentRepository,
            AppointmentStaffRepository appointmentStaffRepository,
            EmployeeProfileRepository employeeRepository,
            ShiftAssignmentRepository shiftAssignmentRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this(appointmentRepository, appointmentStaffRepository, employeeRepository, shiftAssignmentRepository,
                userRepository, organizationAccessGuard, null);
    }

    public List<AppointmentStaffDto> listStaffAssignments(
            Long actorUserId,
            Long organizationId,
            Long appointmentId
    ) {
        requireViewPermission(actorUserId, organizationId);
        requireAppointmentInOrganization(organizationId, appointmentId);
        return appointmentStaffRepository.findAllByAppointmentIdWithDetails(appointmentId)
                .stream()
                .map(AppointmentStaffDto::from)
                .toList();
    }

    /**
     * Evaluates ALL employees in the shop for a given [startAt, endAt] window and explains
     * clearly why any unavailable employee cannot be assigned.
     */
    public List<EmployeeAvailabilityDto> evaluateStaffAvailability(
            Long actorUserId,
            Long organizationId,
            LocalDateTime startAt,
            LocalDateTime endAt,
            Long excludeAppointmentId
    ) {
        requireViewPermission(actorUserId, organizationId);
        List<EmployeeProfile> employees = employeeRepository.searchByOrganization(organizationId, null, null);
        return employees.stream()
                .map(emp -> evaluateSingleEmployee(organizationId, emp, startAt, endAt, excludeAppointmentId))
                .toList();
    }

    /**
     * Assigns an employee (PRIMARY or ASSISTANT) to an Appointment using PESSIMISTIC_WRITE lock
     * on EmployeeProfile to prevent concurrent double-booking.
     */
    @Transactional
    public AppointmentStaffDto assignStaff(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            Long employeeId,
            StaffAssignmentRole role
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );
        Appointment appointment = requireAppointmentInOrganization(organizationId, appointmentId);
        if (!BUSY_APPOINTMENT_STATUSES.contains(appointment.getStatus())) {
            throw new BusinessRuleException(
                    "Không thể phân công nhân viên cho lịch hẹn ở trạng thái " + appointment.getStatus().getDisplayName() + "."
            );
        }

        // Acquire PESSIMISTIC_WRITE lock on EmployeeProfile before checking shifts & overlaps
        EmployeeProfile employee = lockAndValidateShopEmployee(
                organizationId, employeeId, appointment.getStartAt(), appointment.getEndAt(), appointment.getId()
        );

        if (appointmentStaffRepository.existsByAppointmentIdAndEmployeeIdAndStatus(
                appointment.getId(), employee.getId(), AppointmentStaffStatus.ACTIVE)) {
            throw new BusinessRuleException("Nhân viên " + employee.getFullName() + " đã được phân công vào lịch hẹn này.");
        }

        User assigner = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người phân công."));

        AppointmentStaff staff = new AppointmentStaff();
        staff.setAppointment(appointment);
        staff.setEmployee(employee);
        staff.setAssignmentRole(role != null ? role : StaffAssignmentRole.PRIMARY);
        staff.setStatus(AppointmentStaffStatus.ACTIVE);
        staff.setAssignedBy(assigner);
        staff.setAssignedAt(Instant.now());

        AppointmentStaff saved = appointmentStaffRepository.saveAndFlush(staff);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.APPOINTMENT_STAFF_CHANGED,
                    "APPOINTMENT",
                    appointment.getId(),
                    AuditResult.SUCCESS,
                    "Phân công nhân viên " + employee.getFullName() + " (" + saved.getAssignmentRole().name() + ") cho lịch hẹn #" + appointment.getId() + ".",
                    null,
                    snapshotAppointmentStaff(saved)
            );
        }
        return AppointmentStaffDto.from(saved);
    }

    /**
     * Reassigns an existing ACTIVE staff slot to a new employee atomically, preserving history
     * on the old record (UNASSIGNED + unassignedAt). Locks employees in ascending ID order to avoid deadlock.
     */
    @Transactional
    public AppointmentStaffDto reassignStaff(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            Long existingAssignmentId,
            Long newEmployeeId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );
        Appointment appointment = requireAppointmentInOrganization(organizationId, appointmentId);
        if (!BUSY_APPOINTMENT_STATUSES.contains(appointment.getStatus())) {
            throw new BusinessRuleException("Không thể đổi nhân viên cho lịch hẹn đã kết thúc hoặc đã hủy.");
        }

        AppointmentStaff oldAssignment = appointmentStaffRepository
                .findByIdAndOrganizationId(existingAssignmentId, organizationId)
                .filter(a -> a.getAppointment().getId().equals(appointment.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phân công nhân viên cần thay đổi."));

        if (oldAssignment.getStatus() != AppointmentStaffStatus.ACTIVE) {
            throw new BusinessRuleException("Phân công này đã được gỡ trước đó.");
        }
        if (oldAssignment.getEmployee().getId().equals(newEmployeeId)) {
            throw new BusinessRuleException("Nhân viên mới trùng với nhân viên đang phụ trách hiện tại.");
        }

        // Deterministic lock order on EmployeeProfile IDs (ascending) to prevent deadlocks
        Long oldEmpId = oldAssignment.getEmployee().getId();
        if (newEmployeeId != null && oldEmpId < newEmployeeId) {
            employeeRepository.findByIdForUpdate(oldEmpId);
        }

        EmployeeProfile newEmployee = lockAndValidateShopEmployee(
                organizationId, newEmployeeId, appointment.getStartAt(), appointment.getEndAt(), appointment.getId()
        );
        if (oldEmpId > newEmployee.getId()) {
            employeeRepository.findByIdForUpdate(oldEmpId);
        }

        if (appointmentStaffRepository.existsByAppointmentIdAndEmployeeIdAndStatus(
                appointment.getId(), newEmployee.getId(), AppointmentStaffStatus.ACTIVE)) {
            throw new BusinessRuleException("Nhân viên " + newEmployee.getFullName() + " đã đang phụ trách lịch hẹn này.");
        }

        User assigner = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người phân công."));

        Map<String, Object> before = snapshotAppointmentStaff(oldAssignment);
        oldAssignment.setStatus(AppointmentStaffStatus.UNASSIGNED);
        oldAssignment.setUnassignedAt(Instant.now());
        appointmentStaffRepository.saveAndFlush(oldAssignment);

        AppointmentStaff replacement = new AppointmentStaff();
        replacement.setAppointment(appointment);
        replacement.setEmployee(newEmployee);
        replacement.setAssignmentRole(oldAssignment.getAssignmentRole());
        replacement.setStatus(AppointmentStaffStatus.ACTIVE);
        replacement.setAssignedBy(assigner);
        replacement.setAssignedAt(Instant.now());

        AppointmentStaff saved = appointmentStaffRepository.saveAndFlush(replacement);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.APPOINTMENT_STAFF_CHANGED,
                    "APPOINTMENT",
                    appointment.getId(),
                    AuditResult.SUCCESS,
                    "Đổi nhân viên phụ trách lịch hẹn #" + appointment.getId() + " từ "
                            + oldAssignment.getEmployee().getFullName() + " sang " + newEmployee.getFullName() + ".",
                    before,
                    snapshotAppointmentStaff(saved)
            );
        }
        return AppointmentStaffDto.from(saved);
    }

    @Transactional
    public AppointmentStaffDto unassignStaff(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            Long assignmentId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );
        requireAppointmentInOrganization(organizationId, appointmentId);

        AppointmentStaff assignment = appointmentStaffRepository
                .findByIdAndOrganizationId(assignmentId, organizationId)
                .filter(a -> a.getAppointment().getId().equals(appointmentId))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy phân công nhân viên."));
        if (assignment.getStatus() != AppointmentStaffStatus.ACTIVE) {
            throw new BusinessRuleException("Nhân viên này đã được gỡ khỏi lịch hẹn trước đó.");
        }

        Map<String, Object> before = snapshotAppointmentStaff(assignment);
        assignment.setStatus(AppointmentStaffStatus.UNASSIGNED);
        assignment.setUnassignedAt(Instant.now());
        AppointmentStaff saved = appointmentStaffRepository.saveAndFlush(assignment);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.APPOINTMENT_STAFF_CHANGED,
                    "APPOINTMENT",
                    appointmentId,
                    AuditResult.SUCCESS,
                    "Gỡ phân công nhân viên " + saved.getEmployee().getFullName() + " khỏi lịch hẹn #" + appointmentId + ".",
                    before,
                    snapshotAppointmentStaff(saved)
            );
        }
        return AppointmentStaffDto.from(saved);
    }

    private Map<String, Object> snapshotAppointmentStaff(AppointmentStaff s) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("assignmentId", s.getId());
        snap.put("appointmentId", s.getAppointment() != null ? s.getAppointment().getId() : null);
        snap.put("employeeId", s.getEmployee() != null ? s.getEmployee().getId() : null);
        snap.put("employeeName", s.getEmployee() != null ? s.getEmployee().getFullName() : null);
        snap.put("assignmentRole", s.getAssignmentRole() != null ? s.getAssignmentRole().name() : null);
        snap.put("status", s.getStatus() != null ? s.getStatus().name() : null);
        return snap;
    }

    /**
     * Execution guard: unassigned staff CANNOT perform service work on an Appointment.
     */
    public void requireAssignedActiveEmployee(Long organizationId, Long appointmentId, Long userId) {
        boolean assigned = appointmentStaffRepository.existsActiveAssignmentForUser(organizationId, appointmentId, userId);
        if (!assigned) {
            throw new BusinessRuleException(
                    "Bạn chưa được phân công phụ trách lịch hẹn này nên không thể thực hiện công việc."
            );
        }
    }

    /**
     * Package-internal helper used by AppointmentService when creating an Appointment with a primary employee
     * inside the same transaction (AFTER locking Pet first to preserve canonical Pet -> Employee lock order).
     */
    EmployeeProfile lockAndValidateShopEmployee(
            Long organizationId,
            Long employeeId,
            LocalDateTime startAt,
            LocalDateTime endAt,
            Long excludeAppointmentId
    ) {
        if (employeeId == null || employeeId <= 0) {
            throw new BusinessRuleException("Vui lòng chọn nhân viên hợp lệ.");
        }
        EmployeeProfile employee = employeeRepository.findByIdForUpdate(employeeId)
                .filter(e -> e.getOrganization().getId().equals(organizationId))
                .orElseThrow(() -> new BusinessRuleException("Nhân viên không thuộc cửa hàng hiện tại."));

        if (employee.getEmploymentStatus() == EmploymentStatus.RESIGNED) {
            throw new BusinessRuleException("Nhân viên " + employee.getFullName() + " đã nghỉ việc, không thể nhận lịch hẹn.");
        }
        if (employee.getEmploymentStatus() == EmploymentStatus.ON_LEAVE) {
            throw new BusinessRuleException("Nhân viên " + employee.getFullName() + " đang tạm nghỉ phép, không thể nhận lịch hẹn.");
        }

        boolean coveredByShift = shiftAssignmentRepository.existsAvailableShiftCovering(
                organizationId, employee.getId(), startAt, endAt, AVAILABLE_SHIFT_STATUSES
        );
        if (!coveredByShift) {
            throw new BusinessRuleException(
                    "Nhân viên " + employee.getFullName() + " không có ca làm việc hợp lệ bao phủ khung giờ lịch hẹn (hoặc đã hủy ca / vắng mặt)."
            );
        }

        boolean busyOverlap = appointmentStaffRepository.existsOverlappingBusyAppointment(
                employee.getId(), startAt, endAt, BUSY_APPOINTMENT_STATUSES, excludeAppointmentId
        );
        if (busyOverlap) {
            throw new BusinessRuleException(
                    "Nhân viên " + employee.getFullName() + " đã có lịch hẹn khác bị chồng giờ trong khung giờ này."
            );
        }
        return employee;
    }

    private EmployeeAvailabilityDto evaluateSingleEmployee(
            Long organizationId,
            EmployeeProfile emp,
            LocalDateTime startAt,
            LocalDateTime endAt,
            Long excludeAppointmentId
    ) {
        if (emp.getEmploymentStatus() == EmploymentStatus.RESIGNED) {
            return new EmployeeAvailabilityDto(
                    emp.getId(), emp.getEmployeeCode(), emp.getFullName(), emp.getJobTitle(),
                    emp.getEmploymentStatus(), false, "Nhân viên đã nghỉ việc"
            );
        }
        if (emp.getEmploymentStatus() == EmploymentStatus.ON_LEAVE) {
            return new EmployeeAvailabilityDto(
                    emp.getId(), emp.getEmployeeCode(), emp.getFullName(), emp.getJobTitle(),
                    emp.getEmploymentStatus(), false, "Nhân viên đang tạm nghỉ phép"
            );
        }
        if (startAt != null && endAt != null && endAt.isAfter(startAt)) {
            boolean coveredByShift = shiftAssignmentRepository.existsAvailableShiftCovering(
                    organizationId, emp.getId(), startAt, endAt, AVAILABLE_SHIFT_STATUSES
            );
            if (!coveredByShift) {
                return new EmployeeAvailabilityDto(
                        emp.getId(), emp.getEmployeeCode(), emp.getFullName(), emp.getJobTitle(),
                        emp.getEmploymentStatus(), false, "Không có ca làm việc bao phủ khung giờ (hoặc đã hủy ca / vắng mặt)"
                );
            }
            boolean busyOverlap = appointmentStaffRepository.existsOverlappingBusyAppointment(
                    emp.getId(), startAt, endAt, BUSY_APPOINTMENT_STATUSES, excludeAppointmentId
            );
            if (busyOverlap) {
                return new EmployeeAvailabilityDto(
                        emp.getId(), emp.getEmployeeCode(), emp.getFullName(), emp.getJobTitle(),
                        emp.getEmploymentStatus(), false, "Đang bận lịch hẹn khác trong khung giờ này"
                );
            }
        }
        return new EmployeeAvailabilityDto(
                emp.getId(), emp.getEmployeeCode(), emp.getFullName(), emp.getJobTitle(),
                emp.getEmploymentStatus(), true, null
        );
    }

    private void requireViewPermission(Long userId, Long organizationId) {
        if (organizationAccessGuard.hasPermission(userId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_ALL)) {
            organizationAccessGuard.requirePermission(userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_VIEW_ALL);
            return;
        }
        organizationAccessGuard.requirePermission(userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_VIEW_OWN);
    }

    private Appointment requireAppointmentInOrganization(Long organizationId, Long appointmentId) {
        if (appointmentId == null || appointmentId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy lịch hẹn.");
        }
        return appointmentRepository.findWithDetailsByIdAndOrganizationId(appointmentId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch hẹn trong cửa hàng hiện tại."));
    }
}
