package com.pawcare.admin.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.rbac.entity.Permission;
import com.pawcare.rbac.entity.PermissionModuleGroup;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import com.pawcare.rbac.repository.OrganizationMemberRoleRepository;
import com.pawcare.rbac.repository.PermissionRepository;
import com.pawcare.rbac.repository.RoleRepository;
import com.pawcare.rbac.service.PermissionMatrix;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@PreAuthorize("hasRole('ADMIN')")
@Transactional(readOnly = true)
public class AdminRoleService {

    public record RoleRowDto(
            Long id,
            String code,
            String name,
            String description,
            RoleScope scope,
            OrganizationType orgType,
            String organizationName,
            boolean systemProtected,
            RoleStatus status,
            int permissionCount,
            long assignedMemberCount
    ) {
    }

    public record RoleDetailDto(
            Long id,
            String code,
            String name,
            String description,
            RoleScope scope,
            OrganizationType orgType,
            Long organizationId,
            String organizationName,
            boolean systemProtected,
            RoleStatus status,
            long assignedMemberCount,
            Set<String> assignedPermissionCodes
    ) {
    }

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final OrganizationMemberRoleRepository memberRoleRepository;
    private final AdminAuditLogService auditLogService;

    public AdminRoleService(
            RoleRepository roleRepository,
            PermissionRepository permissionRepository,
            OrganizationMemberRoleRepository memberRoleRepository,
            AdminAuditLogService auditLogService
    ) {
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.memberRoleRepository = memberRoleRepository;
        this.auditLogService = auditLogService;
    }

    public List<RoleRowDto> listAllRoles() {
        List<Role> roles = roleRepository.findAll(Sort.by(Sort.Direction.ASC, "id"));
        return roles.stream().map(r -> {
            Role withPerms = roleRepository.findByIdWithPermissions(r.getId()).orElse(r);
            return new RoleRowDto(
                    r.getId(),
                    r.getCode(),
                    r.getName(),
                    r.getDescription(),
                    r.getScope(),
                    r.getOrgType(),
                    r.getOrganization() != null ? r.getOrganization().getName() : null,
                    r.isSystemProtected(),
                    r.getStatus(),
                    withPerms.getPermissions() != null ? withPerms.getPermissions().size() : 0,
                    memberRoleRepository.countByRoleId(r.getId())
            );
        }).toList();
    }

    public Map<PermissionModuleGroup, List<Permission>> listPermissionsGrouped(RoleScope scope) {
        List<Permission> perms = (scope == null)
                ? permissionRepository.findAll(Sort.by(Sort.Direction.ASC, "moduleGroup").and(Sort.by(Sort.Direction.ASC, "code")))
                : permissionRepository.findByScopeOrderByModuleGroupAscCodeAsc(scope);
        Map<PermissionModuleGroup, List<Permission>> grouped = new LinkedHashMap<>();
        for (Permission p : perms) {
            grouped.computeIfAbsent(p.getModuleGroup(), k -> new java.util.ArrayList<>()).add(p);
        }
        return grouped;
    }

    public RoleDetailDto getRoleDetail(Long roleId) {
        if (roleId == null || roleId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy vai trò.");
        }
        Role role = roleRepository.findByIdWithPermissions(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vai trò #" + roleId + "."));
        Set<String> permCodes = role.getPermissions() == null ? Set.of() : role.getPermissions().stream()
                .map(Permission::getCode)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        return new RoleDetailDto(
                role.getId(),
                role.getCode(),
                role.getName(),
                role.getDescription(),
                role.getScope(),
                role.getOrgType(),
                role.getOrganization() != null ? role.getOrganization().getId() : null,
                role.getOrganization() != null ? role.getOrganization().getName() : null,
                role.isSystemProtected(),
                role.getStatus(),
                memberRoleRepository.countByRoleId(role.getId()),
                permCodes
        );
    }

    @Transactional
    public Role createRole(
            Long adminUserId,
            String rawCode,
            String rawName,
            String description,
            RoleScope scope,
            OrganizationType orgType,
            Collection<String> permissionCodes
    ) {
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase();
        String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (code.isBlank() || name.isBlank()) {
            throw new BusinessRuleException("Mã vai trò và tên vai trò không được để trống.");
        }
        RoleScope effectiveScope = scope != null ? scope : RoleScope.ORGANIZATION;
        if (roleRepository.existsByCodeIgnoreCaseAndOrganizationIsNullAndScope(code, effectiveScope)) {
            throw new BusinessRuleException("Mã vai trò \"" + code + "\" đã tồn tại trong phạm vi " + effectiveScope.name() + ".");
        }

        Set<Permission> permissions = resolveSafePermissions(effectiveScope, permissionCodes);

        Role role = new Role();
        role.setCode(code);
        role.setName(name);
        role.setDescription(description == null || description.isBlank() ? null : description.trim());
        role.setScope(effectiveScope);
        role.setOrgType(effectiveScope == RoleScope.ORGANIZATION ? orgType : null);
        role.setOrganization(null);
        role.setSystemProtected(false);
        role.setStatus(RoleStatus.ACTIVE);
        role.setPermissions(permissions);
        Role saved = roleRepository.saveAndFlush(role);

        auditLogService.recordEvent(
                null,
                adminUserId,
                AuditAction.ROLE_CHANGED,
                "ROLE",
                saved.getId(),
                AuditResult.SUCCESS,
                "Tạo vai trò mẫu \"" + saved.getName() + "\" (" + saved.getCode() + ").",
                null,
                snapshotRole(saved)
        );
        return saved;
    }

    @Transactional
    public void updateRolePermissions(Long adminUserId, Long roleId, Collection<String> permissionCodes) {
        Role role = roleRepository.findByIdWithPermissions(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vai trò #" + roleId + "."));

        if ("SYSTEM_ADMIN".equalsIgnoreCase(role.getCode()) && (permissionCodes == null || permissionCodes.isEmpty())) {
            throw new BusinessRuleException("Không được phép gỡ toàn bộ quyền khỏi vai trò SYSTEM_ADMIN.");
        }
        if (role.isSystemProtected() && PermissionMatrix.isOwnerLevelRoleCode(role.getCode())
                && (permissionCodes == null || !permissionCodes.contains(PermissionMatrix.ORG_MANAGE))) {
            throw new BusinessRuleException("Vai trò Chủ sở hữu mặc định bắt buộc phải giữ quyền quản trị tổ chức (ORG_MANAGE).");
        }

        Map<String, Object> before = snapshotRole(role);
        Set<Permission> resolved = resolveSafePermissions(role.getScope(), permissionCodes);
        role.setPermissions(resolved);
        Role saved = roleRepository.saveAndFlush(role);

        auditLogService.recordEvent(
                role.getOrganization() != null ? role.getOrganization().getId() : null,
                adminUserId,
                AuditAction.PERMISSION_CHANGED,
                "ROLE",
                saved.getId(),
                AuditResult.SUCCESS,
                "Cập nhật quyền cho vai trò \"" + saved.getName() + "\" (" + saved.getCode() + ").",
                before,
                snapshotRole(saved)
        );
    }

    @Transactional
    public void updateRoleInfo(Long adminUserId, Long roleId, String rawName, String description) {
        Role role = roleRepository.findByIdWithPermissions(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vai trò #" + roleId + "."));
        String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (name.isBlank()) {
            throw new BusinessRuleException("Tên vai trò không được để trống.");
        }
        Map<String, Object> before = snapshotRole(role);
        role.setName(name);
        role.setDescription(description == null || description.isBlank() ? null : description.trim());
        Role saved = roleRepository.saveAndFlush(role);

        auditLogService.recordEvent(
                role.getOrganization() != null ? role.getOrganization().getId() : null,
                adminUserId,
                AuditAction.ROLE_CHANGED,
                "ROLE",
                saved.getId(),
                AuditResult.SUCCESS,
                "Cập nhật thông tin vai trò \"" + saved.getName() + "\" (" + saved.getCode() + ").",
                before,
                snapshotRole(saved)
        );
    }

    @Transactional
    public void deleteRole(Long adminUserId, Long roleId) {
        Role role = roleRepository.findByIdWithPermissions(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vai trò #" + roleId + "."));

        if (role.isSystemProtected()) {
            throw new BusinessRuleException("Không thể xóa vai trò hệ thống được bảo vệ (" + role.getCode() + ").");
        }
        long assignedCount = memberRoleRepository.countByRoleId(role.getId());
        if (assignedCount > 0) {
            throw new BusinessRuleException(
                    "Không thể xóa vai trò \"" + role.getName() + "\" vì đang có " + assignedCount + " thành viên sử dụng."
            );
        }

        Map<String, Object> before = snapshotRole(role);
        Long orgId = role.getOrganization() != null ? role.getOrganization().getId() : null;
        roleRepository.delete(role);
        roleRepository.flush();

        auditLogService.recordEvent(
                orgId,
                adminUserId,
                AuditAction.ROLE_CHANGED,
                "ROLE",
                roleId,
                AuditResult.SUCCESS,
                "Xóa vai trò \"" + role.getName() + "\" (" + role.getCode() + ").",
                before,
                null
        );
    }

    private Set<Permission> resolveSafePermissions(RoleScope scope, Collection<String> permissionCodes) {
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
        for (Permission p : found) {
            if (scope == RoleScope.ORGANIZATION && p.getScope() != RoleScope.ORGANIZATION) {
                throw new BusinessRuleException(
                        "Không được phép gán quyền cấp hệ thống (" + p.getCode() + ") cho vai trò tổ chức."
                );
            }
            result.add(p);
        }
        return result;
    }

    private Map<String, Object> snapshotRole(Role role) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", role.getId());
        snap.put("code", role.getCode());
        snap.put("name", role.getName());
        snap.put("status", role.getStatus() != null ? role.getStatus().name() : null);
        List<String> perms = role.getPermissions() == null ? List.of() : role.getPermissions().stream()
                .map(Permission::getCode)
                .sorted()
                .toList();
        snap.put("permissions", perms);
        return snap;
    }
}
