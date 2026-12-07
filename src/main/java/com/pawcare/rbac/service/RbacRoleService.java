package com.pawcare.rbac.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.rbac.entity.OrganizationMemberRoleAssignment;
import com.pawcare.rbac.entity.Permission;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import com.pawcare.rbac.repository.OrganizationMemberRoleRepository;
import com.pawcare.rbac.repository.PermissionRepository;
import com.pawcare.rbac.repository.RoleRepository;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@Transactional(readOnly = true)
public class RbacRoleService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final OrganizationMemberRoleRepository memberRoleRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public RbacRoleService(
            RoleRepository roleRepository,
            PermissionRepository permissionRepository,
            OrganizationMemberRoleRepository memberRoleRepository,
            OrganizationRepository organizationRepository,
            OrganizationMemberRepository memberRepository,
            UserRepository userRepository,
            AdminAuditLogService auditLogService
    ) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.memberRoleRepository = memberRoleRepository;
        this.organizationRepository = organizationRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    public RbacRoleService(
            RoleRepository roleRepository,
            PermissionRepository permissionRepository,
            OrganizationMemberRoleRepository memberRoleRepository,
            OrganizationRepository organizationRepository,
            OrganizationMemberRepository memberRepository,
            UserRepository userRepository
    ) {
        this(roleRepository, permissionRepository, memberRoleRepository,
                organizationRepository, memberRepository, userRepository, null);
    }

    @Transactional
    public Role createOrganizationCustomRole(
            Long organizationId,
            String rawCode,
            String rawName,
            String description,
            Collection<String> permissionCodes
    ) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new BusinessRuleException("Tổ chức không ở trạng thái hoạt động, không thể tạo vai trò mới.");
        }

        String normalizedCode = normalizeCode(rawCode);
        if (normalizedCode.isEmpty()) {
            throw new BusinessRuleException("Mã vai trò không được để trống.");
        }
        String normalizedName = (rawName == null) ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (normalizedName.isEmpty()) {
            throw new BusinessRuleException("Tên vai trò không được để trống.");
        }

        if (roleRepository.existsByCodeIgnoreCaseAndOrganizationIdAndScope(normalizedCode, org.getId(), RoleScope.ORGANIZATION)
                || roleRepository.existsByCodeIgnoreCaseAndOrganizationIsNullAndScope(normalizedCode, RoleScope.ORGANIZATION)) {
            throw new BusinessRuleException("Mã vai trò \"" + normalizedCode + "\" đã tồn tại.");
        }

        Set<Permission> resolvedPermissions = resolveOrganizationPermissions(permissionCodes);

        Role role = new Role();
        role.setCode(normalizedCode);
        role.setName(normalizedName);
        role.setDescription(description == null || description.isBlank() ? null : description.trim());
        role.setScope(RoleScope.ORGANIZATION);
        role.setOrgType(org.getType());
        role.setOrganization(org);
        role.setSystemProtected(false);
        role.setStatus(RoleStatus.ACTIVE);
        role.setPermissions(resolvedPermissions);
        Role saved = roleRepository.save(role);

        if (auditLogService != null) {
            auditLogService.recordEvent(
                    org.getId(),
                    null,
                    AuditAction.ROLE_CHANGED,
                    "ROLE",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Tạo vai trò tùy chỉnh \"" + saved.getName() + "\" (" + saved.getCode() + ").",
                    null,
                    snapshotRole(saved)
            );
        }
        return saved;
    }

    @Transactional
    public Role updateRolePermissions(
            Long organizationId,
            Long roleId,
            Collection<String> permissionCodes,
            Long actorUserId
    ) {
        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vai trò #" + roleId + "."));
        if (role.isSystemProtected() || role.getScope() != RoleScope.ORGANIZATION) {
            throw new BusinessRuleException("Không thể chỉnh sửa quyền của vai trò hệ thống được bảo vệ.");
        }
        if (role.getOrganization() == null || !role.getOrganization().getId().equals(organizationId)) {
            throw new BusinessRuleException("Vai trò không thuộc tổ chức hiện tại.");
        }

        Map<String, Object> before = snapshotRole(role);
        Set<Permission> resolvedPermissions = resolveOrganizationPermissions(permissionCodes);
        role.setPermissions(resolvedPermissions);
        Role saved = roleRepository.save(role);

        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.PERMISSION_CHANGED,
                    "ROLE",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Cập nhật danh sách quyền của vai trò \"" + saved.getName() + "\" (" + saved.getCode() + ").",
                    before,
                    snapshotRole(saved)
            );
        }
        return saved;
    }

    @Transactional
    public OrganizationMemberRoleAssignment assignRoleToMember(
            Long memberId,
            Long roleId,
            Long assignedByUserId
    ) {
        OrganizationMember member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thành viên #" + memberId + "."));
        if (member.getStatus() != MembershipStatus.ACTIVE) {
            throw new BusinessRuleException("Chỉ có thể gán vai trò cho thành viên đang hoạt động.");
        }
        if (assignedByUserId != null && member.getUser() != null
                && assignedByUserId.equals(member.getUser().getId())) {
            throw new BusinessRuleException("Không được phép tự cấp vai trò cho chính mình.");
        }

        Role role = roleRepository.findById(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vai trò #" + roleId + "."));
        if (role.getStatus() != RoleStatus.ACTIVE) {
            throw new BusinessRuleException("Vai trò này hiện không còn hoạt động.");
        }
        if (role.getScope() != RoleScope.ORGANIZATION) {
            throw new BusinessRuleException("Không được phép gán vai trò cấp hệ thống (SYSTEM) cho thành viên tổ chức.");
        }
        if (isOwnerLevelRole(role)) {
            throw new BusinessRuleException(
                    "Không thể gán trực tiếp vai trò Chủ sở hữu. Hãy sử dụng chức năng Chuyển quyền sở hữu."
            );
        }

        Organization memberOrg = member.getOrganization();
        if (role.getOrganization() != null && !role.getOrganization().getId().equals(memberOrg.getId())) {
            throw new BusinessRuleException("Không thể gán vai trò thuộc tổ chức khác.");
        }
        if (role.getOrgType() != null && role.getOrgType() != memberOrg.getType()) {
            throw new BusinessRuleException("Vai trò \"" + role.getCode() + "\" không phù hợp với loại hình tổ chức " + memberOrg.getType().getDisplayName() + ".");
        }

        if (memberRoleRepository.existsByMemberIdAndRoleId(memberId, roleId)) {
            throw new BusinessRuleException("Thành viên này đã được gán vai trò \"" + role.getCode() + "\" rồi.");
        }

        List<String> beforeRoles = memberRoleRepository.findByMemberIdWithRole(memberId).stream()
                .map(a -> a.getRole().getCode())
                .sorted()
                .toList();

        User assignedBy = (assignedByUserId == null)
                ? null
                : userRepository.findById(assignedByUserId).orElse(null);

        OrganizationMemberRoleAssignment assignment = new OrganizationMemberRoleAssignment();
        assignment.setMember(member);
        assignment.setRole(role);
        assignment.setAssignedBy(assignedBy);
        assignment.setAssignedAt(Instant.now());
        OrganizationMemberRoleAssignment saved = memberRoleRepository.save(assignment);

        if (auditLogService != null) {
            List<String> afterRoles = new java.util.ArrayList<>(beforeRoles);
            afterRoles.add(role.getCode());
            afterRoles.sort(String::compareTo);
            Map<String, Object> before = new LinkedHashMap<>();
            before.put("memberId", member.getId());
            before.put("userEmail", member.getUser() != null ? member.getUser().getEmail() : null);
            before.put("roles", beforeRoles);
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("memberId", member.getId());
            after.put("userEmail", member.getUser() != null ? member.getUser().getEmail() : null);
            after.put("roles", afterRoles);
            after.put("addedRole", role.getCode());
            auditLogService.recordEvent(
                    memberOrg.getId(),
                    assignedByUserId,
                    AuditAction.ROLE_CHANGED,
                    "ORGANIZATION_MEMBER",
                    member.getId(),
                    AuditResult.SUCCESS,
                    "Gán vai trò \"" + role.getCode() + "\" cho thành viên "
                            + (member.getUser() != null ? member.getUser().getEmail() : "#" + member.getId()) + ".",
                    before,
                    after
            );
        }
        return saved;
    }

    private Map<String, Object> snapshotRole(Role role) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", role.getId());
        snap.put("code", role.getCode());
        snap.put("name", role.getName());
        snap.put("status", role.getStatus() != null ? role.getStatus().name() : null);
        List<String> permCodes = role.getPermissions() == null ? List.of() : role.getPermissions().stream()
                .map(Permission::getCode)
                .sorted()
                .toList();
        snap.put("permissions", permCodes);
        return snap;
    }

    public Set<String> getEffectivePermissionCodes(Long memberId) {
        return memberRoleRepository.findEffectivePermissionCodesByMemberId(memberId);
    }

    public List<Role> listAvailableRoles(Organization org) {
        return roleRepository.findAvailableRolesForOrganization(org.getId(), org.getType(), RoleStatus.ACTIVE);
    }

    private Set<Permission> resolveOrganizationPermissions(Collection<String> permissionCodes) {
        Set<Permission> result = new LinkedHashSet<>();
        if (permissionCodes == null || permissionCodes.isEmpty()) {
            return result;
        }
        List<String> normalized = permissionCodes.stream()
                .filter(c -> c != null && !c.isBlank())
                .map(c -> c.trim().toUpperCase())
                .distinct()
                .toList();
        List<Permission> found = permissionRepository.findByCodeIn(normalized);
        if (found.size() != normalized.size()) {
            throw new BusinessRuleException("Danh sách quyền chứa mã quyền không tồn tại.");
        }
        for (Permission p : found) {
            if (p.getScope() != RoleScope.ORGANIZATION) {
                throw new BusinessRuleException("Không được phép gán quyền cấp hệ thống (" + p.getCode() + ") cho vai trò tổ chức.");
            }
            result.add(p);
        }
        return result;
    }

    private boolean isOwnerLevelRole(Role role) {
        if (PermissionMatrix.isOwnerLevelRoleCode(role.getCode())) {
            return true;
        }
        if (role.getPermissions() != null) {
            for (Permission p : role.getPermissions()) {
                if (p != null && PermissionMatrix.isOwnerLevelPermission(p.getCode())) {
                    return true;
                }
            }
        }
        return false;
    }

    private String normalizeCode(String rawCode) {
        if (rawCode == null) {
            return "";
        }
        return rawCode.trim().toUpperCase();
    }
}
