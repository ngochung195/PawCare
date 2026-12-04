package com.pawcare.rbac.service;

import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.rbac.entity.OrganizationMemberRoleAssignment;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import com.pawcare.rbac.repository.OrganizationMemberRoleRepository;
import com.pawcare.user.entity.UserStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Dynamic RBAC Permission Engine.
 * Always verifies User, Organization, Membership, OrganizationType, Role, and Permission from DB.
 * Never trusts Role or Permission values from the client, and NEVER grants SYSTEM permissions.
 */
@Service
@Transactional(readOnly = true)
public class PermissionCheckService {

    private final OrganizationMemberRepository memberRepository;
    private final OrganizationMemberRoleRepository memberRoleRepository;

    public PermissionCheckService(
            OrganizationMemberRepository memberRepository,
            OrganizationMemberRoleRepository memberRoleRepository
    ) {
        this.memberRepository = memberRepository;
        this.memberRoleRepository = memberRoleRepository;
    }

    public boolean hasPermission(Long userId, Long organizationId, String permissionCode) {
        return hasPermission(userId, organizationId, null, permissionCode, false);
    }

    public boolean hasPermission(
            Long userId,
            Long organizationId,
            OrganizationType expectedOrgType,
            String permissionCode
    ) {
        return hasPermission(userId, organizationId, expectedOrgType, permissionCode, false);
    }

    public boolean hasPermissionAllowLocked(Long userId, Long organizationId, String permissionCode) {
        return hasPermission(userId, organizationId, null, permissionCode, true);
    }

    /**
     * Evaluates permission via Dynamic RBAC if an OrganizationMember record exists for (userId, organizationId).
     * Returns Optional.empty() only when no OrganizationMember row exists at all (legacy transitional data).
     */
    public Optional<Boolean> evaluatePermissionIfMemberExists(
            Long userId,
            Long organizationId,
            String permissionCode,
            boolean allowLockedOrg
    ) {
        if (userId == null || organizationId == null || organizationId <= 0) {
            return Optional.of(false);
        }
        if (memberRepository.findByOrganizationIdAndUserId(organizationId, userId).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(hasPermission(userId, organizationId, null, permissionCode, allowLockedOrg));
    }

    public void requirePermission(Long userId, Long organizationId, String permissionCode) {
        requirePermission(userId, organizationId, null, permissionCode);
    }

    public void requirePermission(
            Long userId,
            Long organizationId,
            OrganizationType expectedOrgType,
            String permissionCode
    ) {
        String normalizedCode = normalizeCode(permissionCode);
        if (normalizedCode.isEmpty() || PermissionMatrix.isSystemOnlyPermission(normalizedCode)) {
            throw new AccessDeniedOrganizationException("Bạn không có quyền thực hiện thao tác cấp hệ thống này.");
        }

        OrganizationMember member = resolveValidMember(userId, organizationId, expectedOrgType, false)
                .orElseThrow(() -> new AccessDeniedOrganizationException(
                        "Bạn không có quyền truy cập tổ chức này hoặc tư cách thành viên không còn hiệu lực."
                ));

        Set<String> effectivePermissions = resolvePermissionsForMember(member);
        if (!effectivePermissions.contains(normalizedCode)) {
            throw new AccessDeniedOrganizationException(
                    "Bạn không có quyền thực hiện thao tác này (" + normalizedCode + ")."
            );
        }
    }

    public Set<String> getCurrentPermissions(Long userId, Long organizationId) {
        return resolveValidMember(userId, organizationId, null, true)
                .map(this::resolvePermissionsForMember)
                .orElse(Set.of());
    }

    public List<String> getMemberRoles(Long userId, Long organizationId) {
        Optional<OrganizationMember> memberOpt = resolveValidMember(userId, organizationId, null, true);
        if (memberOpt.isEmpty()) {
            return List.of();
        }
        OrganizationMember member = memberOpt.get();
        List<OrganizationMemberRoleAssignment> assignments =
                memberRoleRepository.findByMemberIdWithRole(member.getId());

        if (!assignments.isEmpty()) {
            Organization org = member.getOrganization();
            return assignments.stream()
                    .map(OrganizationMemberRoleAssignment::getRole)
                    .filter(r -> isRoleApplicableToOrg(r, org))
                    .map(Role::getCode)
                    .distinct()
                    .toList();
        }

        // Transitional fallback when legacy/test membership has not been assigned rows in organization_member_roles yet
        return List.of(PermissionMatrix.defaultRoleCodeFor(
                member.getOrganization().getType(),
                member.getMemberRole()
        ));
    }

    private boolean hasPermission(
            Long userId,
            Long organizationId,
            OrganizationType expectedOrgType,
            String permissionCode,
            boolean allowLockedOrg
    ) {
        String normalizedCode = normalizeCode(permissionCode);
        if (normalizedCode.isEmpty() || PermissionMatrix.isSystemOnlyPermission(normalizedCode)) {
            return false;
        }
        return resolveValidMember(userId, organizationId, expectedOrgType, allowLockedOrg)
                .map(member -> resolvePermissionsForMember(member).contains(normalizedCode))
                .orElse(false);
    }

    private Optional<OrganizationMember> resolveValidMember(
            Long userId,
            Long organizationId,
            OrganizationType expectedOrgType,
            boolean allowLockedOrg
    ) {
        if (userId == null || organizationId == null || organizationId <= 0) {
            return Optional.empty();
        }

        Optional<OrganizationMember> memberOpt =
                memberRepository.findWithDetailsByOrganizationIdAndUserId(organizationId, userId);
        if (memberOpt.isEmpty()) {
            return Optional.empty();
        }

        OrganizationMember member = memberOpt.get();
        if (member.getUser() == null || member.getUser().getStatus() != UserStatus.ACTIVE) {
            return Optional.empty();
        }
        if (member.getStatus() != MembershipStatus.ACTIVE) {
            return Optional.empty();
        }

        Organization org = member.getOrganization();
        if (org == null || org.getStatus() == OrganizationStatus.ARCHIVED) {
            return Optional.empty();
        }
        if (!allowLockedOrg && org.getStatus() != OrganizationStatus.ACTIVE) {
            return Optional.empty();
        }
        if (expectedOrgType != null && org.getType() != expectedOrgType) {
            return Optional.empty();
        }

        return Optional.of(member);
    }

    private Set<String> resolvePermissionsForMember(OrganizationMember member) {
        List<OrganizationMemberRoleAssignment> assignments =
                memberRoleRepository.findByMemberIdWithRole(member.getId());

        if (!assignments.isEmpty()) {
            Organization org = member.getOrganization();
            List<Role> validRoles = assignments.stream()
                    .map(OrganizationMemberRoleAssignment::getRole)
                    .filter(r -> isRoleApplicableToOrg(r, org))
                    .toList();
            if (validRoles.isEmpty()) {
                return Set.of();
            }
            Set<String> dbPermissions = memberRoleRepository.findEffectivePermissionCodesByMemberId(member.getId());
            Set<String> safePerms = new LinkedHashSet<>();
            for (String code : dbPermissions) {
                if (code != null && !PermissionMatrix.isSystemOnlyPermission(code)) {
                    safePerms.add(code.trim().toUpperCase());
                }
            }
            // If a system-protected template role has no explicit permissions in DB (e.g. H2 test without V12 seed),
            // use its canonical PermissionMatrix permissions.
            if (safePerms.isEmpty()) {
                for (Role r : validRoles) {
                    if (r.isSystemProtected()) {
                        safePerms.addAll(PermissionMatrix.defaultPermissionsForRoleCode(r.getCode()));
                    }
                }
            }
            return Collections.unmodifiableSet(safePerms);
        }

        // Transitional fallback to canonical PermissionMatrix when no explicit dynamic roles exist yet
        String defaultRoleCode = PermissionMatrix.defaultRoleCodeFor(
                member.getOrganization().getType(),
                member.getMemberRole()
        );
        return PermissionMatrix.defaultPermissionsForRoleCode(defaultRoleCode);
    }

    private boolean isRoleApplicableToOrg(Role role, Organization org) {
        if (role == null || org == null) {
            return false;
        }
        if (role.getStatus() != RoleStatus.ACTIVE || role.getScope() != RoleScope.ORGANIZATION) {
            return false;
        }
        if (role.getOrganization() != null && !role.getOrganization().getId().equals(org.getId())) {
            return false;
        }
        return role.getOrgType() == null || role.getOrgType() == org.getType();
    }

    private String normalizeCode(String permissionCode) {
        if (permissionCode == null) {
            return "";
        }
        return permissionCode.trim().toUpperCase();
    }
}
