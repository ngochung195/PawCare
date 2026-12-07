package com.pawcare.organization.service;

import com.pawcare.admin.entity.AdminAuditLog;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.repository.AdminAuditLogRepository;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.dto.OrgJoinRequestViewDto;
import com.pawcare.organization.dto.OrganizationMemberDto;
import com.pawcare.organization.entity.InviteCodeStatus;
import com.pawcare.organization.entity.JoinRequestStatus;
import com.pawcare.organization.entity.OrgInviteCode;
import com.pawcare.organization.entity.OrgJoinRequest;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrgInviteCodeRepository;
import com.pawcare.organization.repository.OrgJoinRequestRepository;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.rbac.entity.OrganizationMemberRoleAssignment;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import com.pawcare.rbac.repository.OrganizationMemberRoleRepository;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class OrgJoinRequestService {

    private final OrgJoinRequestRepository joinRequestRepository;
    private final OrgInviteCodeRepository inviteCodeRepository;
    private final OrgInviteCodeService inviteCodeService;
    private final OrganizationMemberService organizationMemberService;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final OrganizationMemberRoleRepository memberRoleRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final UserRepository userRepository;
    private final AdminAuditLogRepository auditLogRepository;

    public OrgJoinRequestService(
            OrgJoinRequestRepository joinRequestRepository,
            OrgInviteCodeRepository inviteCodeRepository,
            OrgInviteCodeService inviteCodeService,
            OrganizationMemberService organizationMemberService,
            OrganizationMemberRepository organizationMemberRepository,
            OrganizationMemberRoleRepository memberRoleRepository,
            OrganizationAccessGuard organizationAccessGuard,
            UserRepository userRepository,
            AdminAuditLogRepository auditLogRepository
    ) {
        this.joinRequestRepository = joinRequestRepository;
        this.inviteCodeRepository = inviteCodeRepository;
        this.inviteCodeService = inviteCodeService;
        this.organizationMemberService = organizationMemberService;
        this.organizationMemberRepository = organizationMemberRepository;
        this.memberRoleRepository = memberRoleRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.userRepository = userRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional
    public OrgJoinRequestViewDto submitJoinRequest(Long userId, String rawCode, String rawMessage) {
        User requester = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));
        if (requester.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessRuleException("Tài khoản của bạn hiện không ở trạng thái hoạt động.");
        }

        // Strict code validation (generic message on invalid/revoked/expired/exhausted/inactive org)
        inviteCodeService.validateUsableCode(rawCode);

        String normalizedCode = OrgInviteCodeService.extractCodeFromInput(rawCode);
        OrgInviteCode inviteCode = inviteCodeRepository.findWithDetailsByCodeIgnoreCase(normalizedCode)
                .orElseThrow(() -> new BusinessRuleException("Mã mời không hợp lệ, đã hết hạn hoặc đã hết lượt sử dụng."));

        Organization org = inviteCode.getOrganization();
        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new BusinessRuleException("Tổ chức này hiện không ở trạng thái hoạt động.");
        }

        if (organizationMemberService.isActiveMember(org.getId(), userId)) {
            throw new BusinessRuleException("Bạn hiện đã là thành viên của tổ chức này.");
        }

        if (joinRequestRepository.existsByOrganizationIdAndUserIdAndStatus(
                org.getId(), userId, JoinRequestStatus.PENDING)) {
            throw new BusinessRuleException("Bạn đã có một yêu cầu tham gia đang chờ duyệt tại tổ chức này.");
        }

        OrgJoinRequest request = new OrgJoinRequest();
        request.setOrganization(org);
        request.setInviteCode(inviteCode);
        request.setUser(requester);
        request.setStatus(JoinRequestStatus.PENDING);
        request.setMessage(rawMessage == null || rawMessage.isBlank() ? null : rawMessage.trim());
        request.setCreatedAt(Instant.now());

        OrgJoinRequest saved = joinRequestRepository.save(request);
        return toViewDto(saved);
    }

    public List<OrgJoinRequestViewDto> listMyJoinRequests(Long userId) {
        return joinRequestRepository.findAllByUserIdWithDetails(userId)
                .stream()
                .map(this::toViewDto)
                .toList();
    }

    @Transactional
    public OrgJoinRequestViewDto cancelMyRequest(Long userId, Long requestId) {
        OrgJoinRequest request = joinRequestRepository.findWithDetailsByIdAndUserId(requestId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu tham gia."));
        if (request.getStatus() != JoinRequestStatus.PENDING) {
            throw new BusinessRuleException("Chỉ có thể hủy yêu cầu đang ở trạng thái chờ duyệt.");
        }
        request.setStatus(JoinRequestStatus.CANCELLED);
        OrgJoinRequest saved = joinRequestRepository.save(request);
        return toViewDto(saved);
    }

    public List<OrgJoinRequestViewDto> listOrganizationRequests(Long reviewerUserId, Long organizationId) {
        organizationAccessGuard.requirePermission(reviewerUserId, organizationId, PermissionMatrix.MEMBER_MANAGE);
        return joinRequestRepository.findAllByOrganizationIdWithDetails(organizationId)
                .stream()
                .map(this::toViewDto)
                .toList();
    }

    public OrgJoinRequestViewDto getRequestDetail(Long reviewerUserId, Long organizationId, Long requestId) {
        organizationAccessGuard.requirePermission(reviewerUserId, organizationId, PermissionMatrix.MEMBER_MANAGE);
        OrgJoinRequest request = joinRequestRepository.findWithDetailsByIdAndOrganizationId(requestId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu tham gia trong tổ chức này."));
        return toViewDto(request);
    }

    @Transactional
    public OrgJoinRequestViewDto approveRequest(Long reviewerUserId, Long organizationId, Long requestId) {
        organizationAccessGuard.requirePermission(reviewerUserId, organizationId, PermissionMatrix.MEMBER_MANAGE);

        // Fetch inviteCodeId scalar first so OrgInviteCode is NOT loaded into L1 cache before locking
        Long inviteCodeId = joinRequestRepository.findInviteCodeIdByIdAndOrganizationId(requestId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu tham gia trong tổ chức này."));

        // Acquire PESSIMISTIC_WRITE lock on Invite Code row FIRST to prevent last-slot race conditions
        OrgInviteCode lockedCode = inviteCodeRepository.findByIdForUpdate(inviteCodeId)
                .orElseThrow(() -> new BusinessRuleException("Mã mời gắn với yêu cầu này không còn tồn tại."));

        OrgJoinRequest request = joinRequestRepository.findWithDetailsByIdAndOrganizationId(requestId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu tham gia trong tổ chức này."));

        if (request.getStatus() != JoinRequestStatus.PENDING) {
            throw new BusinessRuleException("Yêu cầu này đã được xử lý trước đó.");
        }

        Instant now = Instant.now();
        Organization org = lockedCode.getOrganization();
        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new BusinessRuleException("Tổ chức hiện không ở trạng thái hoạt động.");
        }

        if (!lockedCode.isUsableAt(now)) {
            throw new BusinessRuleException("Mã mời đã bị vô hiệu hóa, hết hạn hoặc đã hết lượt sử dụng.");
        }

        Role targetRole = lockedCode.getDefaultRole();
        if (targetRole == null || targetRole.getStatus() != RoleStatus.ACTIVE
                || targetRole.getScope() != RoleScope.ORGANIZATION) {
            throw new BusinessRuleException("Vai trò mặc định của mã mời hiện không còn hợp lệ.");
        }
        if (inviteCodeService.isOwnerLevelRole(targetRole)) {
            throw new BusinessRuleException(
                    "Không được phép cấp quyền Chủ sở hữu thông qua mã mời. Hãy sử dụng chức năng Chuyển quyền sở hữu."
            );
        }

        User requester = request.getUser();
        if (requester.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessRuleException("Tài khoản người gửi yêu cầu hiện đang bị khóa.");
        }

        if (organizationMemberService.isActiveMember(organizationId, requester.getId())) {
            throw new BusinessRuleException("Người dùng này đã là thành viên của tổ chức.");
        }

        // Create / reactivate OrganizationMember
        OrganizationMemberRole transitionalRole = mapToTransitionalMemberRole(org.getType(), targetRole.getCode());
        OrganizationMemberDto createdMemberDto = organizationMemberService.addMember(
                organizationId, requester.getId(), transitionalRole
        );

        // Assign the exact default Role from the invite code in organization_member_roles
        User reviewer = userRepository.findById(reviewerUserId).orElse(null);
        OrganizationMember memberEntity = organizationMemberRepository.findById(createdMemberDto.id())
                .orElseThrow(() -> new IllegalStateException("Không tìm thấy bản ghi thành viên vừa tạo."));
        if (!memberRoleRepository.existsByMemberIdAndRoleId(memberEntity.getId(), targetRole.getId())) {
            OrganizationMemberRoleAssignment assignment = new OrganizationMemberRoleAssignment();
            assignment.setMember(memberEntity);
            assignment.setRole(targetRole);
            assignment.setAssignedBy(reviewer);
            assignment.setAssignedAt(now);
            memberRoleRepository.save(assignment);
        }

        // Increment used_count and mark EXHAUSTED if reaching max_uses
        int nextUsedCount = lockedCode.getUsedCount() + 1;
        lockedCode.setUsedCount(nextUsedCount);
        if (lockedCode.getMaxUses() != null && nextUsedCount >= lockedCode.getMaxUses()) {
            lockedCode.setStatus(InviteCodeStatus.EXHAUSTED);
        }
        inviteCodeRepository.saveAndFlush(lockedCode);

        // Update Join Request status
        request.setStatus(JoinRequestStatus.APPROVED);
        request.setReviewedBy(reviewer);
        request.setReviewedAt(now);
        OrgJoinRequest savedRequest = joinRequestRepository.saveAndFlush(request);

        // Record immutable Audit Log within the same transaction
        recordAuditLog(
                org.getId(),
                reviewer,
                AuditAction.JOIN_REQUEST_APPROVE,
                savedRequest.getId(),
                "Duyệt yêu cầu tham gia tổ chức " + org.getName()
                        + " cho " + requester.getEmail()
                        + " với vai trò " + targetRole.getCode()
                        + " (mã " + lockedCode.getCode() + ")."
        );

        return toViewDto(savedRequest);
    }

    @Transactional
    public OrgJoinRequestViewDto rejectRequest(Long reviewerUserId, Long organizationId, Long requestId) {
        organizationAccessGuard.requirePermission(reviewerUserId, organizationId, PermissionMatrix.MEMBER_MANAGE);

        OrgJoinRequest request = joinRequestRepository.findWithDetailsByIdAndOrganizationId(requestId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu tham gia trong tổ chức này."));

        if (request.getStatus() != JoinRequestStatus.PENDING) {
            throw new BusinessRuleException("Yêu cầu này đã được xử lý trước đó.");
        }

        User reviewer = userRepository.findById(reviewerUserId).orElse(null);
        Instant now = Instant.now();
        request.setStatus(JoinRequestStatus.REJECTED);
        request.setReviewedBy(reviewer);
        request.setReviewedAt(now);
        OrgJoinRequest saved = joinRequestRepository.save(request);

        recordAuditLog(
                saved.getOrganization().getId(),
                reviewer,
                AuditAction.JOIN_REQUEST_REJECT,
                saved.getId(),
                "Từ chối yêu cầu tham gia tổ chức " + saved.getOrganization().getName()
                        + " của " + saved.getUser().getEmail() + "."
        );

        return toViewDto(saved);
    }

    private OrganizationMemberRole mapToTransitionalMemberRole(OrganizationType orgType, String roleCode) {
        if (roleCode == null) {
            return orgType == OrganizationType.HOUSEHOLD ? OrganizationMemberRole.MEMBER : OrganizationMemberRole.STAFF;
        }
        String upper = roleCode.trim().toUpperCase();
        if (PermissionMatrix.ROLE_HH_OWNER.equals(upper) || PermissionMatrix.ROLE_SHOP_OWNER.equals(upper)) {
            return OrganizationMemberRole.OWNER;
        }
        if (PermissionMatrix.ROLE_SHOP_MANAGER.equals(upper)) {
            return OrganizationMemberRole.MANAGER;
        }
        return orgType == OrganizationType.HOUSEHOLD ? OrganizationMemberRole.MEMBER : OrganizationMemberRole.STAFF;
    }

    private void recordAuditLog(Long organizationId, User actor, AuditAction action, Long requestId, String description) {
        AdminAuditLog log = new AdminAuditLog();
        log.setOrganizationId(organizationId);
        log.setActorId(actor != null ? actor.getId() : null);
        log.setActorName(actor != null ? actor.getFullName() : "Hệ thống");
        log.setActorEmail(actor != null ? actor.getEmail() : "system@pawcare.local");
        log.setAction(action);
        log.setTargetType("ORG_JOIN_REQUEST");
        log.setTargetId(requestId);
        log.setResult(AuditResult.SUCCESS);
        log.setDescription(description != null && description.length() > 500
                ? description.substring(0, 500)
                : description);
        auditLogRepository.save(log);
    }

    private OrgJoinRequestViewDto toViewDto(OrgJoinRequest entity) {
        return new OrgJoinRequestViewDto(
                entity.getId(),
                entity.getOrganization().getId(),
                entity.getOrganization().getName(),
                entity.getOrganization().getType(),
                entity.getInviteCode().getCode(),
                entity.getInviteCode().getDefaultRole().getCode(),
                entity.getInviteCode().getDefaultRole().getName(),
                entity.getUser().getId(),
                entity.getUser().getFullName(),
                entity.getUser().getEmail(),
                entity.getStatus(),
                entity.getMessage(),
                entity.getReviewedBy() != null ? entity.getReviewedBy().getFullName() : null,
                entity.getReviewedAt(),
                entity.getCreatedAt()
        );
    }
}
