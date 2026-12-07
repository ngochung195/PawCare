package com.pawcare.employee.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.employee.dto.EmployeeDetailDto;
import com.pawcare.employee.dto.EmployeeForm;
import com.pawcare.employee.dto.EmployeeSummaryDto;
import com.pawcare.employee.entity.EmployeeProfile;
import com.pawcare.employee.entity.EmploymentStatus;
import com.pawcare.employee.repository.EmployeeProfileRepository;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.rbac.entity.OrganizationMemberRoleAssignment;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.repository.OrganizationMemberRoleRepository;
import com.pawcare.rbac.repository.RoleRepository;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@Transactional(readOnly = true)
public class EmployeeService {

    private final EmployeeProfileRepository employeeRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final UserRepository userRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final RoleRepository roleRepository;
    private final OrganizationMemberRoleRepository memberRoleRepository;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public EmployeeService(
            EmployeeProfileRepository employeeRepository,
            OrganizationRepository organizationRepository,
            OrganizationMemberRepository organizationMemberRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard,
            RoleRepository roleRepository,
            OrganizationMemberRoleRepository memberRoleRepository,
            AdminAuditLogService auditLogService
    ) {
        this.employeeRepository = employeeRepository;
        this.organizationRepository = organizationRepository;
        this.organizationMemberRepository = organizationMemberRepository;
        this.userRepository = userRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.roleRepository = roleRepository;
        this.memberRoleRepository = memberRoleRepository;
        this.auditLogService = auditLogService;
    }

    public EmployeeService(
            EmployeeProfileRepository employeeRepository,
            OrganizationRepository organizationRepository,
            OrganizationMemberRepository organizationMemberRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard,
            RoleRepository roleRepository,
            OrganizationMemberRoleRepository memberRoleRepository
    ) {
        this(employeeRepository, organizationRepository, organizationMemberRepository, userRepository,
                organizationAccessGuard, roleRepository, memberRoleRepository, null);
    }

    public List<EmployeeSummaryDto> searchEmployees(
            Long actorUserId,
            Long organizationId,
            EmploymentStatus status,
            String rawKeyword
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_VIEW
        );

        String keyword = (rawKeyword == null || rawKeyword.isBlank()) ? null : rawKeyword.trim();
        return employeeRepository.searchByOrganization(organizationId, status, keyword)
                .stream()
                .map(EmployeeSummaryDto::from)
                .toList();
    }

    public EmployeeDetailDto getEmployeeDetail(Long actorUserId, Long organizationId, Long employeeId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_VIEW
        );
        EmployeeProfile employee = requireEmployeeInOrganization(organizationId, employeeId);
        return EmployeeDetailDto.from(employee);
    }

    @Transactional
    public EmployeeDetailDto createEmployee(Long actorUserId, Long organizationId, EmployeeForm form) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        Organization shop = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy cửa hàng #" + organizationId + "."));

        String normalizedCode = EmployeeProfile.normalizeCode(form.getEmployeeCode());
        if (normalizedCode.isBlank()) {
            throw new BusinessRuleException("Mã nhân viên không hợp lệ.");
        }
        if (employeeRepository.existsByOrganizationIdAndEmployeeCode(organizationId, normalizedCode)) {
            throw new BusinessRuleException("Mã nhân viên " + normalizedCode + " đã tồn tại trong cửa hàng.");
        }

        EmployeeProfile employee = new EmployeeProfile();
        employee.setOrganization(shop);
        employee.setUser(null);
        employee.setOrganizationMember(null);
        employee.setEmployeeCode(normalizedCode);
        employee.setFullName(form.getFullName());
        employee.setPhone(form.getPhone());
        employee.setEmail(form.getEmail());
        employee.setJobTitle(form.getJobTitle());
        employee.setEmploymentStatus(EmploymentStatus.ACTIVE);
        employee.setHiredAt(form.getHiredAt() != null ? form.getHiredAt() : LocalDate.now());
        employee.setResignedAt(null);

        EmployeeProfile saved = employeeRepository.saveAndFlush(employee);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.EMPLOYEE_CHANGED,
                    "EMPLOYEE",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Tạo hồ sơ nhân viên " + saved.getFullName() + " (" + saved.getEmployeeCode() + ").",
                    null,
                    snapshotEmployee(saved)
            );
        }
        return EmployeeDetailDto.from(saved);
    }

    @Transactional
    public EmployeeDetailDto updateEmployee(Long actorUserId, Long organizationId, Long employeeId, EmployeeForm form) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        EmployeeProfile employee = requireEmployeeInOrganization(organizationId, employeeId);
        if (employee.getEmploymentStatus() == EmploymentStatus.RESIGNED) {
            throw new BusinessRuleException("Nhân viên đã nghỉ việc, không thể chỉnh sửa hồ sơ.");
        }

        String normalizedCode = EmployeeProfile.normalizeCode(form.getEmployeeCode());
        if (normalizedCode.isBlank()) {
            throw new BusinessRuleException("Mã nhân viên không hợp lệ.");
        }
        if (employeeRepository.existsByOrganizationIdAndEmployeeCodeAndIdNot(organizationId, normalizedCode, employee.getId())) {
            throw new BusinessRuleException("Mã nhân viên " + normalizedCode + " đã được sử dụng bởi nhân viên khác trong cửa hàng.");
        }

        Map<String, Object> before = snapshotEmployee(employee);
        employee.setEmployeeCode(normalizedCode);
        employee.setFullName(form.getFullName());
        employee.setPhone(form.getPhone());
        employee.setEmail(form.getEmail());
        employee.setJobTitle(form.getJobTitle());
        employee.setHiredAt(form.getHiredAt());

        EmployeeProfile saved = employeeRepository.saveAndFlush(employee);
        syncLinkedMemberRoleWithJobTitle(organizationId, saved);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.EMPLOYEE_CHANGED,
                    "EMPLOYEE",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Cập nhật hồ sơ nhân viên " + saved.getFullName() + " (" + saved.getEmployeeCode() + ").",
                    before,
                    snapshotEmployee(saved)
            );
        }
        return EmployeeDetailDto.from(saved);
    }

    @Transactional
    public EmployeeDetailDto linkUserByEmail(Long actorUserId, Long organizationId, Long employeeId, String rawEmail) {
        if (rawEmail == null || rawEmail.isBlank()) {
            throw new BusinessRuleException("Vui lòng nhập email tài khoản PawCare cần liên kết.");
        }
        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new BusinessRuleException("Không tìm thấy tài khoản PawCare với email " + normalizedEmail + "."));
        return linkUser(actorUserId, organizationId, employeeId, user.getId());
    }

    @Transactional
    public EmployeeDetailDto linkUser(Long actorUserId, Long organizationId, Long employeeId, Long targetUserId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        EmployeeProfile employee = requireEmployeeInOrganization(organizationId, employeeId);
        if (employee.getEmploymentStatus() == EmploymentStatus.RESIGNED) {
            throw new BusinessRuleException("Không thể liên kết tài khoản cho nhân viên đã nghỉ việc.");
        }
        if (targetUserId == null || targetUserId <= 0) {
            throw new BusinessRuleException("Tài khoản người dùng cần liên kết không hợp lệ.");
        }

        User targetUser = userRepository.findById(targetUserId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException("Tài khoản người dùng không tồn tại hoặc đang bị khóa."));

        if (employeeRepository.existsByOrganizationIdAndUserIdAndIdNot(organizationId, targetUser.getId(), employee.getId())) {
            throw new BusinessRuleException("Tài khoản này đã được liên kết với một nhân viên khác trong cửa hàng.");
        }

        OrganizationMember member = organizationMemberRepository
                .findByOrganizationIdAndUserId(organizationId, targetUser.getId())
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElse(null);

        employee.setUser(targetUser);
        employee.setOrganizationMember(member);
        if (employee.getEmail() == null) {
            employee.setEmail(targetUser.getEmail());
        }

        EmployeeProfile saved = employeeRepository.saveAndFlush(employee);
        syncLinkedMemberRoleWithJobTitle(organizationId, saved);
        return EmployeeDetailDto.from(saved);
    }

    @Transactional
    public EmployeeDetailDto unlinkUser(Long actorUserId, Long organizationId, Long employeeId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        EmployeeProfile employee = requireEmployeeInOrganization(organizationId, employeeId);
        if (employee.getEmploymentStatus() == EmploymentStatus.RESIGNED) {
            throw new BusinessRuleException("Không thể thay đổi liên kết tài khoản của nhân viên đã nghỉ việc.");
        }
        employee.setUser(null);
        employee.setOrganizationMember(null);

        EmployeeProfile saved = employeeRepository.saveAndFlush(employee);
        return EmployeeDetailDto.from(saved);
    }

    @Transactional
    public EmployeeDetailDto changeStatus(
            Long actorUserId,
            Long organizationId,
            Long employeeId,
            EmploymentStatus targetStatus
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        if (targetStatus == null) {
            throw new BusinessRuleException("Vui lòng chọn trạng thái nhân viên hợp lệ.");
        }
        if (targetStatus == EmploymentStatus.RESIGNED) {
            return markResigned(actorUserId, organizationId, employeeId, LocalDate.now());
        }

        EmployeeProfile employee = requireEmployeeInOrganization(organizationId, employeeId);
        if (employee.getEmploymentStatus() == EmploymentStatus.RESIGNED) {
            throw new BusinessRuleException("Nhân viên đã nghỉ việc không thể chuyển trực tiếp lại trạng thái làm việc.");
        }
        if (employee.getEmploymentStatus() == targetStatus) {
            throw new BusinessRuleException("Nhân viên hiện đã ở trạng thái " + targetStatus.getDisplayName() + ".");
        }

        employee.setEmploymentStatus(targetStatus);
        EmployeeProfile saved = employeeRepository.saveAndFlush(employee);
        return EmployeeDetailDto.from(saved);
    }

    /**
     * Marks an employee as RESIGNED, revokes active OrganizationMember workspace access
     * (unless the member is the Shop OWNER, who must transfer ownership first),
     * and preserves all historical employee/service records.
     */
    @Transactional
    public EmployeeDetailDto markResigned(
            Long actorUserId,
            Long organizationId,
            Long employeeId,
            LocalDate resignedDate
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        EmployeeProfile employee = requireEmployeeInOrganization(organizationId, employeeId);
        if (employee.getEmploymentStatus() == EmploymentStatus.RESIGNED) {
            throw new BusinessRuleException("Nhân viên này đã được đánh dấu nghỉ việc trước đó.");
        }

        OrganizationMember linkedMember = resolveLinkedMember(organizationId, employee);
        if (linkedMember != null && linkedMember.getStatus() == MembershipStatus.ACTIVE) {
            if (linkedMember.getMemberRole() == OrganizationMemberRole.OWNER) {
                throw new BusinessRuleException(
                        "Không thể đánh dấu nghỉ việc trực tiếp cho Chủ sở hữu cửa hàng. Vui lòng chuyển quyền sở hữu trước."
                );
            }
            linkedMember.setStatus(MembershipStatus.LEFT);
            linkedMember.setLeftAt(Instant.now());
            organizationMemberRepository.saveAndFlush(linkedMember);
            employee.setOrganizationMember(linkedMember);
        }

        Map<String, Object> before = snapshotEmployee(employee);
        employee.setEmploymentStatus(EmploymentStatus.RESIGNED);
        employee.setResignedAt(resignedDate != null ? resignedDate : LocalDate.now());

        EmployeeProfile saved = employeeRepository.saveAndFlush(employee);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.EMPLOYEE_CHANGED,
                    "EMPLOYEE",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Đánh dấu nghỉ việc nhân viên " + saved.getFullName() + " (" + saved.getEmployeeCode() + ").",
                    before,
                    snapshotEmployee(saved)
            );
        }
        return EmployeeDetailDto.from(saved);
    }

    private Map<String, Object> snapshotEmployee(EmployeeProfile employee) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", employee.getId());
        snap.put("employeeCode", employee.getEmployeeCode());
        snap.put("fullName", employee.getFullName());
        snap.put("jobTitle", employee.getJobTitle());
        snap.put("phone", employee.getPhone());
        snap.put("email", employee.getEmail());
        snap.put("employmentStatus", employee.getEmploymentStatus() != null ? employee.getEmploymentStatus().name() : null);
        snap.put("linkedUserId", employee.getUser() != null ? employee.getUser().getId() : null);
        return snap;
    }

    /**
     * Deletes an employee profile only if it is not the Shop OWNER and has no historical
     * work/appointment records referencing it (protects historical data integrity).
     */
    @Transactional
    public void deleteEmployee(Long actorUserId, Long organizationId, Long employeeId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        EmployeeProfile employee = requireEmployeeInOrganization(organizationId, employeeId);
        OrganizationMember linkedMember = resolveLinkedMember(organizationId, employee);
        if (linkedMember != null
                && linkedMember.getStatus() == MembershipStatus.ACTIVE
                && linkedMember.getMemberRole() == OrganizationMemberRole.OWNER) {
            throw new BusinessRuleException("Không thể xóa hồ sơ của Chủ sở hữu cửa hàng.");
        }

        try {
            employeeRepository.delete(employee);
            employeeRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException(
                    "Nhân viên này đã có dữ liệu lịch sử công việc hoặc lịch hẹn nên không thể xóa vĩnh viễn. Vui lòng dùng chức năng Đánh dấu nghỉ việc."
            );
        }
    }

    /**
     * Domain rule guard for upcoming Shift / Appointment assignment modules:
     * RESIGNED or ON_LEAVE employees cannot be assigned new work.
     */
    public EmployeeProfile requireEligibleForNewWork(Long organizationId, Long employeeId) {
        EmployeeProfile employee = requireEmployeeInOrganization(organizationId, employeeId);
        if (employee.getEmploymentStatus() == EmploymentStatus.RESIGNED) {
            throw new BusinessRuleException("Nhân viên " + employee.getFullName() + " đã nghỉ việc, không thể nhận công việc mới.");
        }
        if (employee.getEmploymentStatus() == EmploymentStatus.ON_LEAVE) {
            throw new BusinessRuleException("Nhân viên " + employee.getFullName() + " đang tạm nghỉ phép, không thể nhận công việc mới.");
        }
        return employee;
    }

    public List<EmployeeSummaryDto> listProfilesForUser(Long userId) {
        return employeeRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(EmployeeSummaryDto::from)
                .toList();
    }

    private OrganizationMember resolveLinkedMember(Long organizationId, EmployeeProfile employee) {
        if (employee.getOrganizationMember() != null) {
            return employee.getOrganizationMember();
        }
        if (employee.getUser() != null) {
            return organizationMemberRepository
                    .findByOrganizationIdAndUserId(organizationId, employee.getUser().getId())
                    .orElse(null);
        }
        return null;
    }

    /**
     * Keeps OrganizationMember.memberRole and Dynamic RBAC role in sync whenever an employee's
     * jobTitle changes (never touches Shop OWNER).
     */
    private void syncLinkedMemberRoleWithJobTitle(Long organizationId, EmployeeProfile employee) {
        OrganizationMember member = resolveLinkedMember(organizationId, employee);
        if (member == null
                || member.getStatus() != MembershipStatus.ACTIVE
                || member.getMemberRole() == OrganizationMemberRole.OWNER) {
            return;
        }

        String title = employee.getJobTitle() == null ? "" : employee.getJobTitle().trim().toLowerCase(Locale.ROOT);
        OrganizationMemberRole targetMemberRole;
        String targetRbacCode;
        if (title.contains("quản lý")) {
            targetMemberRole = OrganizationMemberRole.MANAGER;
            targetRbacCode = PermissionMatrix.ROLE_SHOP_MANAGER;
        } else if (title.contains("lễ tân")) {
            targetMemberRole = OrganizationMemberRole.STAFF;
            targetRbacCode = PermissionMatrix.ROLE_SHOP_RECEPTIONIST;
        } else {
            targetMemberRole = OrganizationMemberRole.STAFF;
            targetRbacCode = PermissionMatrix.ROLE_SHOP_STAFF;
        }

        if (member.getMemberRole() != targetMemberRole) {
            member.setMemberRole(targetMemberRole);
            organizationMemberRepository.saveAndFlush(member);
        }
        if (employee.getOrganizationMember() == null) {
            employee.setOrganizationMember(member);
            employeeRepository.saveAndFlush(employee);
        }

        roleRepository.findByCodeIgnoreCaseAndOrganizationIsNullAndScope(targetRbacCode, RoleScope.ORGANIZATION)
                .ifPresent(role -> {
                    List<OrganizationMemberRoleAssignment> existing = memberRoleRepository.findByMemberIdWithRole(member.getId());
                    if (!existing.isEmpty()) {
                        memberRoleRepository.deleteAll(existing);
                        memberRoleRepository.flush();
                    }
                    OrganizationMemberRoleAssignment assignment = new OrganizationMemberRoleAssignment();
                    assignment.setMember(member);
                    assignment.setRole(role);
                    memberRoleRepository.saveAndFlush(assignment);
                });
    }

    private EmployeeProfile requireEmployeeInOrganization(Long organizationId, Long employeeId) {
        if (employeeId == null || employeeId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy hồ sơ nhân viên.");
        }
        return employeeRepository.findByIdAndOrganizationId(employeeId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy hồ sơ nhân viên trong cửa hàng hiện tại."
                ));
    }
}
