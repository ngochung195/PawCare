package com.pawcare.organization.service;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.dto.InviteCodePublicPreviewDto;
import com.pawcare.organization.dto.OrgInviteCodeViewDto;
import com.pawcare.organization.entity.InviteCodeStatus;
import com.pawcare.organization.entity.OrgInviteCode;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.repository.OrgInviteCodeRepository;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.rbac.entity.Permission;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import com.pawcare.rbac.repository.RoleRepository;
import com.pawcare.rbac.service.PermissionCheckService;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class OrgInviteCodeService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 10;
    private static final int MAX_GENERATION_ATTEMPTS = 10;
    private static final String GENERIC_INVALID_CODE_MSG =
            "Mã mời không hợp lệ, đã hết hạn hoặc đã hết lượt sử dụng.";

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final OrgInviteCodeRepository inviteCodeRepository;
    private final OrganizationRepository organizationRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final PermissionCheckService permissionCheckService;

    public OrgInviteCodeService(
            OrgInviteCodeRepository inviteCodeRepository,
            OrganizationRepository organizationRepository,
            RoleRepository roleRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard,
            PermissionCheckService permissionCheckService
    ) {
        this.inviteCodeRepository = inviteCodeRepository;
        this.organizationRepository = organizationRepository;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.permissionCheckService = permissionCheckService;
    }

    public List<Role> listAssignableRoles(Long userId, Long organizationId) {
        organizationAccessGuard.requirePermission(userId, organizationId, PermissionMatrix.MEMBER_MANAGE);
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));

        Set<String> creatorPermissions = permissionCheckService.getCurrentPermissions(userId, organizationId);
        List<Role> available = roleRepository.findAvailableRolesForOrganization(
                org.getId(), org.getType(), RoleStatus.ACTIVE
        );

        return available.stream()
                .filter(r -> r.getScope() == RoleScope.ORGANIZATION)
                .filter(r -> !isOwnerLevelRole(r))
                .filter(r -> isWithinCreatorPermissions(r, creatorPermissions))
                .toList();
    }

    public List<OrgInviteCodeViewDto> listCodes(Long userId, Long organizationId) {
        organizationAccessGuard.requirePermission(userId, organizationId, PermissionMatrix.MEMBER_MANAGE);
        Instant now = Instant.now();
        return inviteCodeRepository.findAllByOrganizationIdOrderByCreatedAtDesc(organizationId)
                .stream()
                .map(code -> toViewDto(code, now))
                .toList();
    }

    @Transactional
    public OrgInviteCodeViewDto createInviteCode(
            Long userId,
            Long organizationId,
            Long defaultRoleId,
            Integer maxUses,
            Instant expiresAt
    ) {
        organizationAccessGuard.requirePermission(userId, organizationId, PermissionMatrix.MEMBER_MANAGE);

        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        if (maxUses != null && (maxUses < 1 || maxUses > 10000)) {
            throw new BusinessRuleException("Giới hạn lượt sử dụng phải từ 1 đến 10.000.");
        }
        Instant now = Instant.now();
        if (expiresAt != null && !expiresAt.isAfter(now)) {
            throw new BusinessRuleException("Thời điểm hết hạn phải nằm trong tương lai.");
        }
        if (defaultRoleId == null) {
            throw new BusinessRuleException("Vui lòng chọn vai trò mặc định cho mã mời.");
        }

        Role targetRole = roleRepository.findByIdWithPermissions(defaultRoleId)
                .orElseThrow(() -> new BusinessRuleException("Vai trò mặc định không tồn tại."));

        validateTargetRoleForOrganizationAndCreator(targetRole, org, userId);

        OrgInviteCode inviteCode = new OrgInviteCode();
        inviteCode.setOrganization(org);
        inviteCode.setCode(generateUniqueCode());
        inviteCode.setDefaultRole(targetRole);
        inviteCode.setMaxUses(maxUses);
        inviteCode.setUsedCount(0);
        inviteCode.setExpiresAt(expiresAt);
        inviteCode.setStatus(InviteCodeStatus.ACTIVE);
        inviteCode.setCreatedBy(creator);
        inviteCode.setCreatedAt(now);

        OrgInviteCode saved = inviteCodeRepository.save(inviteCode);
        return toViewDto(saved, now);
    }

    @Transactional
    public OrgInviteCodeViewDto revokeCode(Long userId, Long organizationId, Long codeId) {
        organizationAccessGuard.requirePermission(userId, organizationId, PermissionMatrix.MEMBER_MANAGE);

        OrgInviteCode code = inviteCodeRepository.findByIdAndOrganizationId(codeId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy mã mời trong tổ chức này."));

        if (code.getStatus() == InviteCodeStatus.REVOKED) {
            throw new BusinessRuleException("Mã mời này đã được vô hiệu hóa trước đó.");
        }

        code.setStatus(InviteCodeStatus.REVOKED);
        OrgInviteCode saved = inviteCodeRepository.save(code);
        return toViewDto(saved, Instant.now());
    }

    /**
     * Validates an invite code safely without leaking internal organization metadata.
     * Used before creating a Join Request in future prompts.
     */
    public InviteCodePublicPreviewDto validateUsableCode(String rawCode) {
        String normalized = extractCodeFromInput(rawCode);
        if (normalized.length() < 8 || normalized.length() > 12) {
            throw new BusinessRuleException(GENERIC_INVALID_CODE_MSG);
        }

        OrgInviteCode inviteCode = inviteCodeRepository.findWithDetailsByCodeIgnoreCase(normalized)
                .orElseThrow(() -> new BusinessRuleException(GENERIC_INVALID_CODE_MSG));

        Instant now = Instant.now();
        if (!inviteCode.isUsableAt(now)) {
            throw new BusinessRuleException(GENERIC_INVALID_CODE_MSG);
        }

        Organization org = inviteCode.getOrganization();
        if (org == null || org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new BusinessRuleException(GENERIC_INVALID_CODE_MSG);
        }

        Role role = inviteCode.getDefaultRole();
        if (role == null || role.getStatus() != RoleStatus.ACTIVE || role.getScope() != RoleScope.ORGANIZATION) {
            throw new BusinessRuleException(GENERIC_INVALID_CODE_MSG);
        }

        return new InviteCodePublicPreviewDto(
                inviteCode.getCode(),
                org.getName(),
                org.getType(),
                role.getName()
        );
    }

    public static String extractCodeFromInput(String rawInput) {
        if (rawInput == null) {
            return "";
        }
        String trimmed = rawInput.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        // Support pasting full invite links such as https://.../invitations?code=ABCD2345EF
        int idx = trimmed.toLowerCase().indexOf("code=");
        if (idx >= 0) {
            String after = trimmed.substring(idx + 5);
            int amp = after.indexOf('&');
            if (amp >= 0) {
                after = after.substring(0, amp);
            }
            int hash = after.indexOf('#');
            if (hash >= 0) {
                after = after.substring(0, hash);
            }
            return after.trim().toUpperCase();
        }
        return trimmed.toUpperCase();
    }

    private void validateTargetRoleForOrganizationAndCreator(Role targetRole, Organization org, Long creatorUserId) {
        if (targetRole.getStatus() != RoleStatus.ACTIVE) {
            throw new BusinessRuleException("Vai trò mặc định hiện không ở trạng thái hoạt động.");
        }
        if (targetRole.getScope() != RoleScope.ORGANIZATION) {
            throw new BusinessRuleException("Không được phép gán vai trò cấp hệ thống (SYSTEM) cho mã mời tổ chức.");
        }
        if (isOwnerLevelRole(targetRole)) {
            throw new BusinessRuleException(
                    "Không được phép tạo mã mời với vai trò Chủ sở hữu. Quyền Chủ sở hữu chỉ được cấp qua chức năng Chuyển quyền sở hữu."
            );
        }
        if (targetRole.getOrganization() != null && !targetRole.getOrganization().getId().equals(org.getId())) {
            throw new BusinessRuleException("Vai trò được chọn không thuộc tổ chức này.");
        }
        if (targetRole.getOrgType() != null && targetRole.getOrgType() != org.getType()) {
            throw new BusinessRuleException("Vai trò không phù hợp với loại hình tổ chức hiện tại.");
        }

        Set<String> creatorPermissions = permissionCheckService.getCurrentPermissions(creatorUserId, org.getId());
        if (!isWithinCreatorPermissions(targetRole, creatorPermissions)) {
            throw new BusinessRuleException(
                    "Bạn không thể tạo mã mời với vai trò có quyền vượt quá quyền hiện tại của mình."
            );
        }
    }

    public boolean isOwnerLevelRole(Role role) {
        if (role == null) {
            return false;
        }
        if (PermissionMatrix.isOwnerLevelRoleCode(role.getCode())) {
            return true;
        }
        for (String perm : resolveRolePermissionCodes(role)) {
            if (PermissionMatrix.isOwnerLevelPermission(perm)) {
                return true;
            }
        }
        return false;
    }

    private boolean isWithinCreatorPermissions(Role role, Set<String> creatorPermissions) {
        Set<String> rolePermissions = resolveRolePermissionCodes(role);
        for (String perm : rolePermissions) {
            if (PermissionMatrix.isSystemOnlyPermission(perm)) {
                return false;
            }
            if (!creatorHasPermissionOrSuperset(creatorPermissions, perm)) {
                return false;
            }
        }
        return true;
    }

    private boolean creatorHasPermissionOrSuperset(Set<String> creatorPermissions, String requiredPerm) {
        if (creatorPermissions.contains(requiredPerm)) {
            return true;
        }
        return PermissionMatrix.APPOINTMENT_VIEW_OWN.equals(requiredPerm)
                && creatorPermissions.contains(PermissionMatrix.APPOINTMENT_VIEW_ALL);
    }

    private Set<String> resolveRolePermissionCodes(Role role) {
        Set<String> codes = new LinkedHashSet<>();
        if (role.getPermissions() != null && !role.getPermissions().isEmpty()) {
            for (Permission p : role.getPermissions()) {
                if (p != null && p.getCode() != null) {
                    codes.add(p.getCode().trim().toUpperCase());
                }
            }
            return codes;
        }
        // Fallback for template roles in H2 test contexts where permissions may not be explicitly linked
        return PermissionMatrix.defaultPermissionsForRoleCode(role.getCode());
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < MAX_GENERATION_ATTEMPTS; attempt++) {
            StringBuilder sb = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                sb.append(CODE_ALPHABET.charAt(SECURE_RANDOM.nextInt(CODE_ALPHABET.length())));
            }
            String candidate = sb.toString();
            if (!inviteCodeRepository.existsByCodeIgnoreCase(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Không thể sinh mã mời duy nhất sau nhiều lần thử.");
    }

    private OrgInviteCodeViewDto toViewDto(OrgInviteCode entity, Instant now) {
        InviteCodeStatus effectiveStatus = entity.resolveEffectiveStatus(now);
        Integer remaining = (entity.getMaxUses() == null)
                ? null
                : Math.max(0, entity.getMaxUses() - entity.getUsedCount());
        return new OrgInviteCodeViewDto(
                entity.getId(),
                entity.getCode(),
                entity.getDefaultRole().getId(),
                entity.getDefaultRole().getCode(),
                entity.getDefaultRole().getName(),
                entity.getMaxUses(),
                entity.getUsedCount(),
                remaining,
                entity.getExpiresAt(),
                effectiveStatus,
                entity.getCreatedBy().getFullName(),
                entity.getCreatedAt()
        );
    }
}
