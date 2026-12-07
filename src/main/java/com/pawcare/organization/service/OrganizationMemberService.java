package com.pawcare.organization.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdInvitation;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.InvitationStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdInvitationRepository;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.organization.dto.OrganizationMemberDto;
import com.pawcare.organization.dto.UserOrganizationMembershipDto;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.mapper.OrganizationMemberMapper;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.rbac.entity.OrganizationMemberRoleAssignment;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.repository.OrganizationMemberRoleRepository;
import com.pawcare.rbac.repository.RoleRepository;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class OrganizationMemberService {

    private final OrganizationMemberRepository memberRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final HouseholdRepository householdRepository;
    private final HouseholdMemberRepository householdMemberRepository;
    private final HouseholdInvitationRepository householdInvitationRepository;
    private final OrganizationMemberMapper mapper;
    private final RoleRepository roleRepository;
    private final OrganizationMemberRoleRepository memberRoleRepository;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public OrganizationMemberService(
            OrganizationMemberRepository memberRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            HouseholdRepository householdRepository,
            HouseholdMemberRepository householdMemberRepository,
            HouseholdInvitationRepository householdInvitationRepository,
            OrganizationMemberMapper mapper,
            RoleRepository roleRepository,
            OrganizationMemberRoleRepository memberRoleRepository,
            AdminAuditLogService auditLogService
    ) {
        this.memberRepository = memberRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.householdRepository = householdRepository;
        this.householdMemberRepository = householdMemberRepository;
        this.householdInvitationRepository = householdInvitationRepository;
        this.mapper = mapper;
        this.roleRepository = roleRepository;
        this.memberRoleRepository = memberRoleRepository;
        this.auditLogService = auditLogService;
    }

    public OrganizationMemberService(
            OrganizationMemberRepository memberRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            HouseholdRepository householdRepository,
            HouseholdMemberRepository householdMemberRepository,
            HouseholdInvitationRepository householdInvitationRepository,
            OrganizationMemberMapper mapper
    ) {
        this(memberRepository, organizationRepository, userRepository, householdRepository,
                householdMemberRepository, householdInvitationRepository, mapper, null, null, null);
    }

    @Transactional
    public OrganizationMemberDto addMember(Long organizationId, Long userId, OrganizationMemberRole role) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new BusinessRuleException("Tổ chức hiện không ở trạng thái hoạt động, không thể thêm thành viên.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new BusinessRuleException("Không thể thêm tài khoản đang bị khóa vào tổ chức.");
        }

        OrganizationMemberRole effectiveRole = (role == null) ? OrganizationMemberRole.MEMBER : role;
        Instant now = Instant.now();

        Optional<OrganizationMember> existingOpt = memberRepository.findByOrganizationIdAndUserId(organizationId, userId);
        OrganizationMember saved;
        if (existingOpt.isPresent()) {
            OrganizationMember existing = existingOpt.get();
            if (existing.getStatus() == MembershipStatus.ACTIVE) {
                throw new BusinessRuleException("Người dùng này hiện đã là thành viên của tổ chức.");
            }
            // Reactivate prior LEFT / REMOVED / INACTIVE record without creating a duplicate row
            existing.setStatus(MembershipStatus.ACTIVE);
            existing.setMemberRole(effectiveRole);
            existing.setJoinedAt(now);
            existing.setLeftAt(null);
            saved = memberRepository.save(existing);
        } else {
            OrganizationMember created = new OrganizationMember();
            created.setOrganization(org);
            created.setUser(user);
            created.setMemberRole(effectiveRole);
            created.setStatus(MembershipStatus.ACTIVE);
            created.setJoinedAt(now);
            created.setLeftAt(null);
            saved = memberRepository.save(created);
        }

        // Ensure default dynamic RBAC role assignment if template role exists in DB
        ensureDefaultDynamicRoleAssignment(saved, org, effectiveRole, now);

        // Transitional dual-sync for HOUSEHOLD organizations + clear conflicting pending invitations
        if (org.getType() == OrganizationType.HOUSEHOLD) {
            syncToHouseholdMemberAndClearPendingInvitations(org.getId(), user, effectiveRole, MembershipStatus.ACTIVE, now, null);
        }

        if (auditLogService != null) {
            auditLogService.recordEvent(
                    org.getId(),
                    null,
                    AuditAction.MEMBER_ADDED,
                    "ORGANIZATION_MEMBER",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Thêm thành viên " + user.getEmail() + " vào tổ chức " + org.getName() + " với vai trò " + effectiveRole.name() + ".",
                    null,
                    snapshotMember(saved)
            );
        }

        return mapper.toMemberDto(saved);
    }

    private void ensureDefaultDynamicRoleAssignment(
            OrganizationMember member,
            Organization org,
            OrganizationMemberRole effectiveRole,
            Instant assignedAt
    ) {
        if (roleRepository == null || memberRoleRepository == null || member.getId() == null) {
            return;
        }
        String defaultRoleCode = PermissionMatrix.defaultRoleCodeFor(org.getType(), effectiveRole);
        roleRepository.findByCodeIgnoreCaseAndOrganizationIsNullAndScope(defaultRoleCode, RoleScope.ORGANIZATION)
                .ifPresent(role -> {
                    if (!memberRoleRepository.existsByMemberIdAndRoleId(member.getId(), role.getId())) {
                        OrganizationMemberRoleAssignment assignment = new OrganizationMemberRoleAssignment();
                        assignment.setMember(member);
                        assignment.setRole(role);
                        assignment.setAssignedAt(assignedAt);
                        memberRoleRepository.save(assignment);
                    }
                });
    }

    public Optional<OrganizationMemberDto> findMember(Long organizationId, Long userId) {
        return memberRepository.findWithDetailsByOrganizationIdAndUserId(organizationId, userId)
                .map(mapper::toMemberDto);
    }

    public List<OrganizationMemberDto> listActiveMembers(Long organizationId) {
        return memberRepository.findMembersByOrganizationAndStatus(organizationId, MembershipStatus.ACTIVE)
                .stream()
                .map(mapper::toMemberDto)
                .toList();
    }

    public boolean isActiveMember(Long organizationId, Long userId) {
        if (organizationId == null || userId == null) {
            return false;
        }
        return memberRepository.existsByOrganizationIdAndUserIdAndStatus(
                organizationId, userId, MembershipStatus.ACTIVE
        );
    }

    @Transactional
    public OrganizationMemberDto updateMembershipStatus(
            Long organizationId,
            Long userId,
            MembershipStatus newStatus
    ) {
        if (newStatus == null) {
            throw new BusinessRuleException("Trạng thái thành viên không hợp lệ.");
        }
        OrganizationMember member = memberRepository.findWithDetailsByOrganizationIdAndUserId(organizationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thành viên trong tổ chức."));

        if (member.getStatus() == newStatus) {
            return mapper.toMemberDto(member);
        }

        if (member.getMemberRole() == OrganizationMemberRole.OWNER
                && member.getStatus() == MembershipStatus.ACTIVE
                && newStatus != MembershipStatus.ACTIVE) {
            ensureAnotherActiveOwnerExists(organizationId);
        }

        Instant now = Instant.now();
        member.setStatus(newStatus);
        if (newStatus == MembershipStatus.ACTIVE) {
            member.setJoinedAt(now);
            member.setLeftAt(null);
        } else {
            member.setLeftAt(now);
        }
        OrganizationMember saved = memberRepository.save(member);

        if (member.getOrganization().getType() == OrganizationType.HOUSEHOLD) {
            syncToHouseholdMemberAndClearPendingInvitations(
                    organizationId, member.getUser(), member.getMemberRole(), newStatus, member.getJoinedAt(), member.getLeftAt()
            );
        }

        return mapper.toMemberDto(saved);
    }

    @Transactional
    public void leaveOrganization(Long organizationId, Long userId) {
        OrganizationMember member = memberRepository.findWithDetailsByOrganizationIdAndUserId(organizationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Bạn không phải là thành viên của tổ chức này."));

        if (member.getStatus() != MembershipStatus.ACTIVE) {
            throw new BusinessRuleException("Thành viên hiện không còn hoạt động trong tổ chức này.");
        }
        if (member.getMemberRole() == OrganizationMemberRole.OWNER) {
            ensureAnotherActiveOwnerExists(organizationId);
        }

        Instant now = Instant.now();
        Map<String, Object> before = snapshotMember(member);
        member.setStatus(MembershipStatus.LEFT);
        member.setLeftAt(now);
        memberRepository.save(member);

        if (member.getOrganization().getType() == OrganizationType.HOUSEHOLD) {
            syncToHouseholdMemberAndClearPendingInvitations(
                    organizationId, member.getUser(), member.getMemberRole(), MembershipStatus.LEFT, member.getJoinedAt(), now
            );
        }

        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    userId,
                    AuditAction.MEMBER_REMOVED,
                    "ORGANIZATION_MEMBER",
                    member.getId(),
                    AuditResult.SUCCESS,
                    "Thành viên " + member.getUser().getEmail() + " rời tổ chức " + member.getOrganization().getName() + ".",
                    before,
                    snapshotMember(member)
            );
        }
    }

    @Transactional
    public void removeMember(Long organizationId, Long targetUserId, Long actorUserId) {
        if (targetUserId != null && targetUserId.equals(actorUserId)) {
            throw new BusinessRuleException("Không thể tự gỡ chính mình khỏi tổ chức. Hãy dùng chức năng rời tổ chức.");
        }
        OrganizationMember target = memberRepository.findWithDetailsByOrganizationIdAndUserId(organizationId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thành viên cần gỡ khỏi tổ chức."));

        if (target.getStatus() != MembershipStatus.ACTIVE) {
            throw new BusinessRuleException("Thành viên này hiện không còn hoạt động trong tổ chức.");
        }
        if (target.getMemberRole() == OrganizationMemberRole.OWNER) {
            throw new BusinessRuleException("Không thể gỡ Chủ sở hữu khỏi tổ chức.");
        }

        Instant now = Instant.now();
        Map<String, Object> before = snapshotMember(target);
        target.setStatus(MembershipStatus.REMOVED);
        target.setLeftAt(now);
        memberRepository.save(target);

        if (target.getOrganization().getType() == OrganizationType.HOUSEHOLD) {
            syncToHouseholdMemberAndClearPendingInvitations(
                    organizationId, target.getUser(), target.getMemberRole(), MembershipStatus.REMOVED, target.getJoinedAt(), now
            );
        }

        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.MEMBER_REMOVED,
                    "ORGANIZATION_MEMBER",
                    target.getId(),
                    AuditResult.SUCCESS,
                    "Gỡ thành viên " + target.getUser().getEmail() + " khỏi tổ chức " + target.getOrganization().getName() + ".",
                    before,
                    snapshotMember(target)
            );
        }
    }

    private Map<String, Object> snapshotMember(OrganizationMember member) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("memberId", member.getId());
        snap.put("organizationId", member.getOrganization() != null ? member.getOrganization().getId() : null);
        snap.put("userId", member.getUser() != null ? member.getUser().getId() : null);
        snap.put("userEmail", member.getUser() != null ? member.getUser().getEmail() : null);
        snap.put("memberRole", member.getMemberRole() != null ? member.getMemberRole().name() : null);
        snap.put("status", member.getStatus() != null ? member.getStatus().name() : null);
        return snap;
    }

    public List<UserOrganizationMembershipDto> listUserOrganizations(Long userId) {
        return memberRepository.findUserOrganizationsByStatus(userId, MembershipStatus.ACTIVE)
                .stream()
                .map(mapper::toUserOrganizationDto)
                .toList();
    }

    public List<UserOrganizationMembershipDto> listActiveUserOrganizations(Long userId) {
        return memberRepository.findActiveMembershipsInActiveOrganizations(userId)
                .stream()
                .map(mapper::toUserOrganizationDto)
                .toList();
    }

    /**
     * Explicit owner membership creation when an Organization (HOUSEHOLD or PET_SHOP) is created.
     */
    @Transactional
    public void ensureOwnerMembership(Organization org, User owner) {
        if (org == null || org.getId() == null || owner == null || owner.getId() == null) {
            return;
        }
        Instant now = Instant.now();
        OrganizationMember member = memberRepository.findByOrganizationIdAndUserId(org.getId(), owner.getId())
                .orElseGet(() -> {
                    OrganizationMember om = new OrganizationMember();
                    om.setOrganization(org);
                    om.setUser(owner);
                    return om;
                });
        member.setMemberRole(OrganizationMemberRole.OWNER);
        member.setStatus(MembershipStatus.ACTIVE);
        member.setJoinedAt(member.getJoinedAt() != null ? member.getJoinedAt() : now);
        member.setLeftAt(null);
        OrganizationMember saved = memberRepository.save(member);
        ensureDefaultDynamicRoleAssignment(saved, org, OrganizationMemberRole.OWNER, saved.getJoinedAt());
    }

    /**
     * Transitional sync from legacy HouseholdMember writes into organization_members.
     */
    @Transactional
    public void syncFromHouseholdMember(
            Organization org,
            User user,
            HouseholdRole hhRole,
            MemberStatus hhStatus,
            Instant joinedAt,
            Instant leftAt
    ) {
        if (org == null || org.getId() == null || user == null || user.getId() == null) {
            return;
        }
        OrganizationMember member = memberRepository.findByOrganizationIdAndUserId(org.getId(), user.getId())
                .orElseGet(() -> {
                    OrganizationMember om = new OrganizationMember();
                    om.setOrganization(org);
                    om.setUser(user);
                    return om;
                });
        OrganizationMemberRole mappedRole = (hhRole == HouseholdRole.OWNER)
                ? OrganizationMemberRole.OWNER
                : OrganizationMemberRole.MEMBER;
        member.setMemberRole(mappedRole);
        member.setStatus(mapHouseholdStatus(hhStatus));
        member.setJoinedAt(joinedAt != null ? joinedAt : Instant.now());
        member.setLeftAt(leftAt);
        OrganizationMember saved = memberRepository.save(member);
        ensureDefaultDynamicRoleAssignment(saved, org, mappedRole, saved.getJoinedAt());
    }

    private void syncToHouseholdMemberAndClearPendingInvitations(
            Long organizationId,
            User user,
            OrganizationMemberRole orgRole,
            MembershipStatus orgStatus,
            Instant joinedAt,
            Instant leftAt
    ) {
        Optional<Household> hhOpt = householdRepository.findByOrganizationId(organizationId);
        if (hhOpt.isEmpty()) {
            return;
        }
        Household household = hhOpt.get();
        HouseholdRole mappedRole = (orgRole == OrganizationMemberRole.OWNER) ? HouseholdRole.OWNER : HouseholdRole.MEMBER;
        MemberStatus mappedStatus = mapToHouseholdStatus(orgStatus);

        HouseholdMember hm = householdMemberRepository.findByHouseholdIdAndUserId(household.getId(), user.getId())
                .orElseGet(() -> {
                    HouseholdMember created = new HouseholdMember();
                    created.setHousehold(household);
                    created.setUser(user);
                    return created;
                });
        hm.setRole(mappedRole);
        hm.setStatus(mappedStatus);
        hm.setJoinedAt(joinedAt != null ? joinedAt : Instant.now());
        hm.setLeftAt(leftAt);
        householdMemberRepository.save(hm);

        // If user became ACTIVE directly via OrganizationMemberService, cancel any stale pending invitation
        if (orgStatus == MembershipStatus.ACTIVE && user.getEmail() != null) {
            List<HouseholdInvitation> pending = householdInvitationRepository
                    .findByHouseholdIdAndStatusOrderByCreatedAtDesc(household.getId(), InvitationStatus.PENDING);
            Instant now = Instant.now();
            for (HouseholdInvitation inv : pending) {
                if (inv.getInvitedEmail() != null && inv.getInvitedEmail().equalsIgnoreCase(user.getEmail())) {
                    inv.setStatus(InvitationStatus.CANCELLED);
                    inv.setRespondedAt(now);
                    householdInvitationRepository.save(inv);
                }
            }
        }
    }

    private void ensureAnotherActiveOwnerExists(Long organizationId) {
        long activeOwners = memberRepository.countByOrganizationIdAndMemberRoleAndStatus(
                organizationId, OrganizationMemberRole.OWNER, MembershipStatus.ACTIVE
        );
        if (activeOwners <= 1) {
            throw new BusinessRuleException(
                    "Chủ sở hữu duy nhất không thể rời hoặc tạm ngưng hoạt động khi chưa chuyển quyền sở hữu."
            );
        }
    }

    private MembershipStatus mapHouseholdStatus(MemberStatus status) {
        if (status == null) {
            return MembershipStatus.ACTIVE;
        }
        return switch (status) {
            case ACTIVE -> MembershipStatus.ACTIVE;
            case LEFT -> MembershipStatus.LEFT;
            case REMOVED -> MembershipStatus.REMOVED;
        };
    }

    private MemberStatus mapToHouseholdStatus(MembershipStatus status) {
        if (status == null || status == MembershipStatus.ACTIVE) {
            return MemberStatus.ACTIVE;
        }
        if (status == MembershipStatus.LEFT) {
            return MemberStatus.LEFT;
        }
        return MemberStatus.REMOVED;
    }
}
