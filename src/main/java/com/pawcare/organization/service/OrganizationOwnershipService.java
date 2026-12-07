package com.pawcare.organization.service;

import com.pawcare.admin.entity.AdminAuditLog;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.repository.AdminAuditLogRepository;
import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.organization.dto.OrgOwnershipTransferViewDto;
import com.pawcare.organization.dto.OrganizationMemberDto;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.OrgOwnershipTransfer;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.entity.OwnershipTransferStatus;
import com.pawcare.organization.mapper.OrganizationMemberMapper;
import com.pawcare.organization.repository.OrgOwnershipTransferRepository;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class OrganizationOwnershipService {

    public static final long TRANSFER_EXPIRY_HOURS = 72L;

    private final OrgOwnershipTransferRepository transferRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository memberRepository;
    private final OrganizationMemberRoleRepository memberRoleRepository;
    private final RoleRepository roleRepository;
    private final HouseholdRepository householdRepository;
    private final HouseholdMemberRepository householdMemberRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final OrganizationMemberMapper memberMapper;
    private final AdminAuditLogRepository auditLogRepository;

    public OrganizationOwnershipService(
            OrgOwnershipTransferRepository transferRepository,
            OrganizationRepository organizationRepository,
            OrganizationMemberRepository memberRepository,
            OrganizationMemberRoleRepository memberRoleRepository,
            RoleRepository roleRepository,
            HouseholdRepository householdRepository,
            HouseholdMemberRepository householdMemberRepository,
            OrganizationAccessGuard organizationAccessGuard,
            OrganizationMemberMapper memberMapper,
            AdminAuditLogRepository auditLogRepository
    ) {
        this.transferRepository = transferRepository;
        this.organizationRepository = organizationRepository;
        this.memberRepository = memberRepository;
        this.memberRoleRepository = memberRoleRepository;
        this.roleRepository = roleRepository;
        this.householdRepository = householdRepository;
        this.householdMemberRepository = householdMemberRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.memberMapper = memberMapper;
        this.auditLogRepository = auditLogRepository;
    }

    public boolean isCurrentOwner(Long userId, Long organizationId) {
        if (userId == null || organizationId == null || organizationId <= 0) {
            return false;
        }
        return organizationRepository.findById(organizationId)
                .filter(org -> org.getStatus() == OrganizationStatus.ACTIVE)
                .filter(org -> org.getOwner() != null && org.getOwner().getId().equals(userId))
                .map(org -> organizationAccessGuard.hasPermission(userId, organizationId, PermissionMatrix.ORG_MANAGE))
                .orElse(false);
    }

    public List<OrganizationMemberDto> listEligibleRecipients(Long currentOwnerId, Long organizationId) {
        requireCurrentOwner(currentOwnerId, organizationId);
        return memberRepository.findMembersByOrganizationAndStatus(organizationId, MembershipStatus.ACTIVE)
                .stream()
                .filter(m -> m.getUser() != null
                        && m.getUser().getStatus() == UserStatus.ACTIVE
                        && !m.getUser().getId().equals(currentOwnerId))
                .map(memberMapper::toMemberDto)
                .toList();
    }

    public List<OrgOwnershipTransferViewDto> listOrganizationTransfers(Long currentOwnerId, Long organizationId) {
        requireCurrentOwner(currentOwnerId, organizationId);
        Instant now = Instant.now();
        return transferRepository.findAllByOrganizationIdWithDetails(organizationId)
                .stream()
                .map(t -> toViewDto(t, now))
                .toList();
    }

    public List<OrgOwnershipTransferViewDto> listPendingTransfersForRecipient(Long recipientUserId) {
        Instant now = Instant.now();
        return transferRepository.findPendingForRecipient(recipientUserId)
                .stream()
                .filter(t -> !t.isExpiredAt(now))
                .map(t -> toViewDto(t, now))
                .toList();
    }

    @Transactional
    public OrgOwnershipTransferViewDto initiateTransfer(
            Long currentOwnerId,
            Long organizationId,
            Long targetUserId,
            String rawNote
    ) {
        // Lock organization row to guarantee at most one active PENDING transfer
        Organization org = organizationRepository.findByIdForUpdate(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));

        requireCurrentOwner(currentOwnerId, org);

        if (targetUserId == null) {
            throw new BusinessRuleException("Vui lòng chọn thành viên nhận quyền sở hữu.");
        }
        if (targetUserId.equals(currentOwnerId)) {
            throw new BusinessRuleException("Bạn hiện đã là Chủ sở hữu của tổ chức này.");
        }

        Instant now = Instant.now();
        expireStalePendingTransfers(organizationId, now);

        List<OrgOwnershipTransfer> activePending = transferRepository.findByOrganizationIdAndStatus(
                organizationId, OwnershipTransferStatus.PENDING
        );
        if (!activePending.isEmpty()) {
            throw new BusinessRuleException(
                    "Tổ chức hiện đã có một yêu cầu chuyển quyền sở hữu đang chờ xác nhận. Hãy hủy yêu cầu cũ trước khi tạo yêu cầu mới."
            );
        }

        OrganizationMember targetMember = memberRepository
                .findWithDetailsByOrganizationIdAndUserId(organizationId, targetUserId)
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException(
                        "Thành viên nhận quyền phải là thành viên đang hoạt động trong tổ chức này."
                ));

        if (targetMember.getUser().getStatus() != UserStatus.ACTIVE) {
            throw new BusinessRuleException("Tài khoản người nhận quyền hiện đang bị khóa.");
        }

        OrgOwnershipTransfer transfer = new OrgOwnershipTransfer();
        transfer.setOrganization(org);
        transfer.setFromUser(org.getOwner());
        transfer.setToUser(targetMember.getUser());
        transfer.setStatus(OwnershipTransferStatus.PENDING);
        transfer.setNote(rawNote == null || rawNote.isBlank() ? null : rawNote.trim());
        transfer.setExpiresAt(now.plus(TRANSFER_EXPIRY_HOURS, ChronoUnit.HOURS));
        transfer.setCreatedAt(now);

        OrgOwnershipTransfer saved = transferRepository.saveAndFlush(transfer);

        recordAuditLog(
                org.getId(),
                org.getOwner(),
                AuditAction.OWNERSHIP_TRANSFER_REQUESTED,
                saved.getId(),
                "Khởi tạo chuyển quyền sở hữu tổ chức " + org.getName()
                        + " từ " + org.getOwner().getEmail()
                        + " sang " + targetMember.getUser().getEmail() + "."
        );

        return toViewDto(saved, now);
    }

    @Transactional
    public OrgOwnershipTransferViewDto acceptTransfer(Long recipientUserId, Long transferId) {
        Long orgId = transferRepository.findOrganizationIdByTransferId(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu chuyển quyền sở hữu."));

        // Lock Organization row first to serialize ownership transitions
        Organization org = organizationRepository.findByIdForUpdate(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + orgId + "."));

        OrgOwnershipTransfer transfer = transferRepository.findWithDetailsById(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu chuyển quyền sở hữu."));

        if (!transfer.getToUser().getId().equals(recipientUserId)) {
            throw new AccessDeniedOrganizationException("Bạn không phải người được chỉ định tiếp nhận quyền sở hữu này.");
        }

        if (transfer.getStatus() != OwnershipTransferStatus.PENDING) {
            throw new BusinessRuleException("Yêu cầu chuyển quyền sở hữu này đã được xử lý trước đó.");
        }

        Instant now = Instant.now();
        if (transfer.isExpiredAt(now)) {
            transfer.setStatus(OwnershipTransferStatus.EXPIRED);
            transfer.setRespondedAt(now);
            transferRepository.saveAndFlush(transfer);
            throw new BusinessRuleException("Yêu cầu chuyển quyền sở hữu này đã quá thời hạn xác nhận.");
        }

        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new BusinessRuleException("Tổ chức hiện không ở trạng thái hoạt động, không thể chuyển quyền sở hữu.");
        }

        if (!org.getOwner().getId().equals(transfer.getFromUser().getId())) {
            transfer.setStatus(OwnershipTransferStatus.CANCELLED);
            transfer.setRespondedAt(now);
            transferRepository.saveAndFlush(transfer);
            throw new BusinessRuleException("Chủ sở hữu hiện tại của tổ chức đã thay đổi, yêu cầu này không còn hiệu lực.");
        }

        OrganizationMember fromMember = memberRepository
                .findWithDetailsByOrganizationIdAndUserId(org.getId(), transfer.getFromUser().getId())
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException("Chủ sở hữu cũ không còn là thành viên hoạt động."));

        OrganizationMember toMember = memberRepository
                .findWithDetailsByOrganizationIdAndUserId(org.getId(), recipientUserId)
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException("Bạn không còn là thành viên hoạt động của tổ chức này."));

        if (toMember.getUser().getStatus() != UserStatus.ACTIVE) {
            throw new BusinessRuleException("Tài khoản của bạn hiện không ở trạng thái hoạt động.");
        }

        // 1. Transfer canonical organization owner (single-Owner invariant preserved)
        org.setOwner(toMember.getUser());
        organizationRepository.save(org);

        // 2. Update transitional organization_members.member_role
        OrganizationMemberRole demotedMemberRole = (org.getType() == OrganizationType.HOUSEHOLD)
                ? OrganizationMemberRole.MEMBER
                : OrganizationMemberRole.MANAGER;
        fromMember.setMemberRole(demotedMemberRole);
        toMember.setMemberRole(OrganizationMemberRole.OWNER);
        memberRepository.save(fromMember);
        memberRepository.save(toMember);

        // 3. Synchronize Dynamic RBAC organization_member_roles
        syncDynamicRolesOnTransfer(org, fromMember, toMember, now);

        // 4. Synchronize legacy household_members if HOUSEHOLD
        if (org.getType() == OrganizationType.HOUSEHOLD) {
            syncHouseholdMembersOnTransfer(org.getId(), fromMember.getUser().getId(), toMember.getUser().getId());
        }

        // 5. Mark transfer ACCEPTED
        transfer.setStatus(OwnershipTransferStatus.ACCEPTED);
        transfer.setRespondedAt(now);
        OrgOwnershipTransfer saved = transferRepository.saveAndFlush(transfer);

        // 6. Write immutable Audit Log inside same transaction
        recordAuditLog(
                org.getId(),
                toMember.getUser(),
                AuditAction.OWNERSHIP_TRANSFER_COMPLETED,
                saved.getId(),
                "Hoàn tất chuyển quyền sở hữu tổ chức " + org.getName()
                        + " từ " + fromMember.getUser().getEmail()
                        + " sang " + toMember.getUser().getEmail()
                        + " (chủ cũ chuyển sang " + demotedMemberRole.name() + ")."
        );

        return toViewDto(saved, now);
    }

    @Transactional
    public OrgOwnershipTransferViewDto rejectTransfer(Long recipientUserId, Long transferId) {
        OrgOwnershipTransfer transfer = transferRepository.findWithDetailsById(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu chuyển quyền sở hữu."));

        if (!transfer.getToUser().getId().equals(recipientUserId)) {
            throw new AccessDeniedOrganizationException("Bạn không phải người được chỉ định tiếp nhận quyền sở hữu này.");
        }
        if (transfer.getStatus() != OwnershipTransferStatus.PENDING) {
            throw new BusinessRuleException("Yêu cầu chuyển quyền sở hữu này đã được xử lý trước đó.");
        }

        Instant now = Instant.now();
        if (transfer.isExpiredAt(now)) {
            transfer.setStatus(OwnershipTransferStatus.EXPIRED);
            transfer.setRespondedAt(now);
            transferRepository.saveAndFlush(transfer);
            throw new BusinessRuleException("Yêu cầu chuyển quyền sở hữu này đã quá thời hạn xác nhận.");
        }

        transfer.setStatus(OwnershipTransferStatus.REJECTED);
        transfer.setRespondedAt(now);
        OrgOwnershipTransfer saved = transferRepository.saveAndFlush(transfer);

        recordAuditLog(
                transfer.getOrganization().getId(),
                transfer.getToUser(),
                AuditAction.OWNERSHIP_TRANSFER_REJECTED,
                saved.getId(),
                "Từ chối tiếp nhận quyền sở hữu tổ chức " + transfer.getOrganization().getName()
                        + " từ " + transfer.getFromUser().getEmail() + "."
        );

        return toViewDto(saved, now);
    }

    @Transactional
    public OrgOwnershipTransferViewDto cancelTransfer(Long currentOwnerId, Long organizationId, Long transferId) {
        requireCurrentOwner(currentOwnerId, organizationId);

        OrgOwnershipTransfer transfer = transferRepository.findWithDetailsById(transferId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu chuyển quyền sở hữu."));

        if (!transfer.getOrganization().getId().equals(organizationId)) {
            throw new ResourceNotFoundException("Không tìm thấy yêu cầu chuyển quyền trong tổ chức này.");
        }
        if (transfer.getStatus() != OwnershipTransferStatus.PENDING) {
            throw new BusinessRuleException("Chỉ có thể hủy yêu cầu chuyển quyền đang chờ xác nhận.");
        }

        Instant now = Instant.now();
        transfer.setStatus(OwnershipTransferStatus.CANCELLED);
        transfer.setRespondedAt(now);
        OrgOwnershipTransfer saved = transferRepository.saveAndFlush(transfer);

        recordAuditLog(
                transfer.getOrganization().getId(),
                transfer.getFromUser(),
                AuditAction.OWNERSHIP_TRANSFER_CANCELLED,
                saved.getId(),
                "Hủy yêu cầu chuyển quyền sở hữu tổ chức " + transfer.getOrganization().getName()
                        + " tới " + transfer.getToUser().getEmail() + "."
        );

        return toViewDto(saved, now);
    }

    private void requireCurrentOwner(Long userId, Long organizationId) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        requireCurrentOwner(userId, org);
    }

    private void requireCurrentOwner(Long userId, Organization org) {
        organizationAccessGuard.requirePermission(userId, org.getId(), PermissionMatrix.ORG_MANAGE);
        if (org.getOwner() == null || !org.getOwner().getId().equals(userId)) {
            throw new AccessDeniedOrganizationException("Chỉ Chủ sở hữu hiện tại mới có quyền chuyển quyền sở hữu tổ chức.");
        }
    }

    private void expireStalePendingTransfers(Long organizationId, Instant now) {
        List<OrgOwnershipTransfer> pending = transferRepository.findByOrganizationIdAndStatus(
                organizationId, OwnershipTransferStatus.PENDING
        );
        for (OrgOwnershipTransfer t : pending) {
            if (t.isExpiredAt(now)) {
                t.setStatus(OwnershipTransferStatus.EXPIRED);
                t.setRespondedAt(now);
                transferRepository.saveAndFlush(t);
            }
        }
    }

    private void syncDynamicRolesOnTransfer(
            Organization org,
            OrganizationMember fromMember,
            OrganizationMember toMember,
            Instant now
    ) {
        String ownerRoleCode = PermissionMatrix.ownerRoleCodeFor(org.getType());
        String demotedRoleCode = PermissionMatrix.demotedOwnerRoleCodeFor(org.getType());

        // Remove owner-level roles from old owner
        List<OrganizationMemberRoleAssignment> oldOwnerAssignments =
                memberRoleRepository.findByMemberIdWithRole(fromMember.getId());
        for (OrganizationMemberRoleAssignment a : oldOwnerAssignments) {
            if (PermissionMatrix.isOwnerLevelRoleCode(a.getRole().getCode())) {
                memberRoleRepository.delete(a);
            }
        }

        // Assign demoted role to old owner if template role exists in DB
        roleRepository.findByCodeIgnoreCaseAndOrganizationIsNullAndScope(demotedRoleCode, RoleScope.ORGANIZATION)
                .ifPresent(demotedRole -> {
                    if (!memberRoleRepository.existsByMemberIdAndRoleId(fromMember.getId(), demotedRole.getId())) {
                        OrganizationMemberRoleAssignment a = new OrganizationMemberRoleAssignment();
                        a.setMember(fromMember);
                        a.setRole(demotedRole);
                        a.setAssignedAt(now);
                        memberRoleRepository.save(a);
                    }
                });

        // Assign owner role to new owner if template role exists in DB
        roleRepository.findByCodeIgnoreCaseAndOrganizationIsNullAndScope(ownerRoleCode, RoleScope.ORGANIZATION)
                .ifPresent(ownerRole -> {
                    if (!memberRoleRepository.existsByMemberIdAndRoleId(toMember.getId(), ownerRole.getId())) {
                        OrganizationMemberRoleAssignment a = new OrganizationMemberRoleAssignment();
                        a.setMember(toMember);
                        a.setRole(ownerRole);
                        a.setAssignedBy(fromMember.getUser());
                        a.setAssignedAt(now);
                        memberRoleRepository.save(a);
                    }
                });
    }

    private void syncHouseholdMembersOnTransfer(Long organizationId, Long fromUserId, Long toUserId) {
        householdRepository.findByOrganizationId(organizationId).ifPresent(hh -> {
            householdMemberRepository.findActiveMembership(hh.getId(), fromUserId, MemberStatus.ACTIVE)
                    .ifPresent(hm -> {
                        hm.setRole(HouseholdRole.MEMBER);
                        householdMemberRepository.save(hm);
                    });
            householdMemberRepository.findActiveMembership(hh.getId(), toUserId, MemberStatus.ACTIVE)
                    .ifPresent(hm -> {
                        hm.setRole(HouseholdRole.OWNER);
                        householdMemberRepository.save(hm);
                    });
        });
    }

    private void recordAuditLog(Long organizationId, User actor, AuditAction action, Long transferId, String description) {
        AdminAuditLog log = new AdminAuditLog();
        log.setOrganizationId(organizationId);
        log.setActorId(actor != null ? actor.getId() : null);
        log.setActorName(actor != null ? actor.getFullName() : "Hệ thống");
        log.setActorEmail(actor != null ? actor.getEmail() : "system@pawcare.local");
        log.setAction(action);
        log.setTargetType("ORG_OWNERSHIP_TRANSFER");
        log.setTargetId(transferId);
        log.setResult(AuditResult.SUCCESS);
        log.setDescription(description != null && description.length() > 500
                ? description.substring(0, 500)
                : description);
        auditLogRepository.save(log);
    }

    private OrgOwnershipTransferViewDto toViewDto(OrgOwnershipTransfer t, Instant now) {
        OwnershipTransferStatus effective = t.isExpiredAt(now)
                ? OwnershipTransferStatus.EXPIRED
                : t.getStatus();
        return new OrgOwnershipTransferViewDto(
                t.getId(),
                t.getOrganization().getId(),
                t.getOrganization().getName(),
                t.getOrganization().getType(),
                t.getFromUser().getId(),
                t.getFromUser().getFullName(),
                t.getFromUser().getEmail(),
                t.getToUser().getId(),
                t.getToUser().getFullName(),
                t.getToUser().getEmail(),
                effective,
                t.getNote(),
                t.getExpiresAt(),
                t.getRespondedAt(),
                t.getCreatedAt()
        );
    }
}
