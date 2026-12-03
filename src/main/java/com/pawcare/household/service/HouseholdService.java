package com.pawcare.household.service;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.dto.HouseholdDetailDto;
import com.pawcare.household.dto.HouseholdForm;
import com.pawcare.household.dto.HouseholdSummaryDto;
import com.pawcare.household.dto.InvitationViewDto;
import com.pawcare.household.dto.MemberViewDto;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdInvitation;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.InvitationStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdInvitationRepository;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class HouseholdService {

    private static final List<HouseholdStatus> VISIBLE_STATUSES = List.of(
            HouseholdStatus.ACTIVE,
            HouseholdStatus.LOCKED
    );

    private final HouseholdRepository householdRepository;
    private final HouseholdMemberRepository memberRepository;
    private final HouseholdInvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final HouseholdAccessGuard accessGuard;
    private final OrganizationService organizationService;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberService organizationMemberService;

    public HouseholdService(
            HouseholdRepository householdRepository,
            HouseholdMemberRepository memberRepository,
            HouseholdInvitationRepository invitationRepository,
            UserRepository userRepository,
            HouseholdAccessGuard accessGuard
    ) {
        this(householdRepository, memberRepository, invitationRepository, userRepository, accessGuard, null, null, null);
    }

    @Autowired
    public HouseholdService(
            HouseholdRepository householdRepository,
            HouseholdMemberRepository memberRepository,
            HouseholdInvitationRepository invitationRepository,
            UserRepository userRepository,
            HouseholdAccessGuard accessGuard,
            OrganizationService organizationService,
            OrganizationRepository organizationRepository,
            OrganizationMemberService organizationMemberService
    ) {
        this.householdRepository = householdRepository;
        this.memberRepository = memberRepository;
        this.invitationRepository = invitationRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
        this.organizationService = organizationService;
        this.organizationRepository = organizationRepository;
        this.organizationMemberService = organizationMemberService;
    }

    @Transactional
    public HouseholdSummaryDto createHousehold(Long userId, HouseholdForm form) {
        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        String normalizedName = OrganizationService.normalizeName(form.getName());
        Organization organization = (organizationService != null)
                ? organizationService.createHouseholdOrganization(creator, normalizedName)
                : null;

        Household household = new Household();
        if (organization != null) {
            household.setOrganization(organization);
        }
        household.setName(normalizedName);
        household.setDescription(blankToNull(form.getDescription()));
        household.setStatus(HouseholdStatus.ACTIVE);
        household.setCreatedBy(creator);
        Household savedHousehold = householdRepository.save(household);

        HouseholdMember ownerMember = new HouseholdMember();
        ownerMember.setHousehold(savedHousehold);
        ownerMember.setUser(creator);
        ownerMember.setRole(HouseholdRole.OWNER);
        ownerMember.setStatus(MemberStatus.ACTIVE);
        ownerMember.setJoinedAt(Instant.now());
        memberRepository.save(ownerMember);

        return new HouseholdSummaryDto(
                savedHousehold.getId(),
                savedHousehold.getName(),
                savedHousehold.getDescription(),
                HouseholdStatus.ACTIVE,
                HouseholdRole.OWNER,
                1L,
                ownerMember.getJoinedAt()
        );
    }

    public List<HouseholdSummaryDto> listMyHouseholds(Long userId) {
        List<HouseholdMember> memberships = memberRepository.findUserHouseholdsByStatuses(
                userId, MemberStatus.ACTIVE, VISIBLE_STATUSES
        );
        return memberships.stream()
                .map(m -> new HouseholdSummaryDto(
                        m.getHousehold().getId(),
                        m.getHousehold().getName(),
                        m.getHousehold().getDescription(),
                        m.getHousehold().getStatus(),
                        m.getRole(),
                        memberRepository.countByHouseholdIdAndStatus(m.getHousehold().getId(), MemberStatus.ACTIVE),
                        m.getJoinedAt()
                ))
                .toList();
    }

    @Transactional
    public HouseholdDetailDto getHouseholdDetail(Long userId, Long householdId) {
        HouseholdMember currentMember = accessGuard.requireMemberAllowLocked(userId, householdId);
        Household household = currentMember.getHousehold();

        List<MemberViewDto> members = memberRepository
                .findMembersByHouseholdAndStatus(householdId, MemberStatus.ACTIVE)
                .stream()
                .map(MemberViewDto::from)
                .toList();

        List<InvitationViewDto> pendingInvitations = List.of();
        if (currentMember.getRole() == HouseholdRole.OWNER && household.getStatus() == HouseholdStatus.ACTIVE) {
            Instant now = Instant.now();
            List<HouseholdInvitation> pending = invitationRepository
                    .findByHouseholdIdAndStatusOrderByCreatedAtDesc(householdId, InvitationStatus.PENDING);
            for (HouseholdInvitation inv : pending) {
                if (inv.isExpiredAt(now)) {
                    inv.setStatus(InvitationStatus.EXPIRED);
                    invitationRepository.save(inv);
                }
            }
            pendingInvitations = pending.stream()
                    .filter(inv -> inv.getStatus() == InvitationStatus.PENDING)
                    .map(InvitationViewDto::from)
                    .toList();
        }

        return new HouseholdDetailDto(
                household.getId(),
                household.getName(),
                household.getDescription(),
                household.getStatus(),
                currentMember.getRole(),
                userId,
                household.getCreatedAt(),
                members,
                pendingInvitations
        );
    }

    @Transactional
    public void updateHousehold(Long userId, Long householdId, HouseholdForm form) {
        HouseholdMember owner = accessGuard.requireOwner(userId, householdId);
        Household household = owner.getHousehold();
        String normalizedName = OrganizationService.normalizeName(form.getName());

        Organization org = household.getOrganization();
        if (org != null && organizationService != null) {
            organizationService.validateNoDuplicateForOwner(
                    org.getOwner().getId(), OrganizationType.HOUSEHOLD, normalizedName, org.getId()
            );
            org.setName(normalizedName);
            if (organizationRepository != null) {
                organizationRepository.save(org);
            }
        }

        household.setName(normalizedName);
        household.setDescription(blankToNull(form.getDescription()));
        householdRepository.save(household);
    }

    @Transactional
    public void transferOwnership(Long currentOwnerId, Long householdId, Long targetMemberId) {
        HouseholdMember currentOwner = accessGuard.requireOwner(currentOwnerId, householdId);

        HouseholdMember target = memberRepository.findById(targetMemberId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thành viên cần chuyển quyền."));

        if (!target.getHousehold().getId().equals(householdId) || target.getStatus() != MemberStatus.ACTIVE) {
            throw new BusinessRuleException("Thành viên được chọn không thuộc hộ gia đình đang hoạt động này.");
        }
        if (target.getId().equals(currentOwner.getId())) {
            throw new BusinessRuleException("Bạn hiện đã là Chủ hộ của hộ gia đình này.");
        }

        currentOwner.setRole(HouseholdRole.MEMBER);
        target.setRole(HouseholdRole.OWNER);
        memberRepository.save(currentOwner);
        memberRepository.save(target);

        Organization org = currentOwner.getHousehold().getOrganization();
        if (org != null && organizationRepository != null) {
            org.setOwner(target.getUser());
            organizationRepository.save(org);
        }
        if (org != null && organizationMemberService != null) {
            organizationMemberService.syncFromHouseholdMember(
                    org, currentOwner.getUser(), HouseholdRole.MEMBER, currentOwner.getStatus(),
                    currentOwner.getJoinedAt(), currentOwner.getLeftAt()
            );
            organizationMemberService.syncFromHouseholdMember(
                    org, target.getUser(), HouseholdRole.OWNER, target.getStatus(),
                    target.getJoinedAt(), target.getLeftAt()
            );
        }
    }

    @Transactional
    public void removeMember(Long ownerId, Long householdId, Long targetMemberId) {
        HouseholdMember owner = accessGuard.requireOwner(ownerId, householdId);

        HouseholdMember target = memberRepository.findById(targetMemberId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thành viên cần xóa."));

        if (!target.getHousehold().getId().equals(householdId) || target.getStatus() != MemberStatus.ACTIVE) {
            throw new BusinessRuleException("Thành viên không tồn tại hoặc đã rời khỏi hộ gia đình.");
        }
        if (target.getId().equals(owner.getId()) || target.getRole() == HouseholdRole.OWNER) {
            throw new BusinessRuleException("Không thể xóa Chủ hộ khỏi hộ gia đình.");
        }

        target.setStatus(MemberStatus.REMOVED);
        target.setLeftAt(Instant.now());
        memberRepository.save(target);

        if (owner.getHousehold().getOrganization() != null && organizationMemberService != null) {
            organizationMemberService.syncFromHouseholdMember(
                    owner.getHousehold().getOrganization(), target.getUser(), target.getRole(),
                    target.getStatus(), target.getJoinedAt(), target.getLeftAt()
            );
        }
    }

    @Transactional
    public void leaveHousehold(Long userId, Long householdId) {
        HouseholdMember member = accessGuard.requireMemberAllowLocked(userId, householdId);
        if (member.getRole() == HouseholdRole.OWNER) {
            throw new BusinessRuleException(
                    "Chủ hộ không thể rời hộ gia đình khi chưa chuyển quyền sở hữu. Hãy chuyển quyền cho thành viên khác hoặc xóa hộ gia đình."
            );
        }

        member.setStatus(MemberStatus.LEFT);
        member.setLeftAt(Instant.now());
        memberRepository.save(member);

        if (member.getHousehold().getOrganization() != null && organizationMemberService != null) {
            organizationMemberService.syncFromHouseholdMember(
                    member.getHousehold().getOrganization(), member.getUser(), member.getRole(),
                    member.getStatus(), member.getJoinedAt(), member.getLeftAt()
            );
        }
    }

    @Transactional
    public void lockHousehold(Long ownerId, Long householdId) {
        HouseholdMember owner = accessGuard.requireOwner(ownerId, householdId);
        Household household = owner.getHousehold();
        Instant now = Instant.now();

        household.setStatus(HouseholdStatus.LOCKED);
        household.setArchivedAt(now);
        householdRepository.save(household);
        syncOrganizationStatus(household, OrganizationStatus.LOCKED, now);

        cancelPendingInvitations(householdId, now);
    }

    @Transactional
    public void unlockHousehold(Long ownerId, Long householdId) {
        HouseholdMember owner = accessGuard.requireOwnerAllowLocked(ownerId, householdId);
        Household household = owner.getHousehold();
        if (household.getStatus() != HouseholdStatus.LOCKED) {
            throw new BusinessRuleException("Hộ gia đình này hiện không ở trạng thái khóa.");
        }

        household.setStatus(HouseholdStatus.ACTIVE);
        household.setArchivedAt(null);
        householdRepository.save(household);
        syncOrganizationStatus(household, OrganizationStatus.ACTIVE, null);
    }

    @Transactional
    public void deleteHousehold(Long ownerId, Long householdId) {
        HouseholdMember owner = accessGuard.requireOwnerAllowLocked(ownerId, householdId);
        Household household = owner.getHousehold();
        Instant now = Instant.now();

        household.setStatus(HouseholdStatus.DELETED);
        household.setArchivedAt(now);
        householdRepository.save(household);
        syncOrganizationStatus(household, OrganizationStatus.ARCHIVED, now);

        cancelPendingInvitations(householdId, now);
    }

    private void syncOrganizationStatus(Household household, OrganizationStatus status, Instant archivedAt) {
        Organization org = household.getOrganization();
        if (org != null && organizationRepository != null) {
            org.setStatus(status);
            org.setArchivedAt(archivedAt);
            organizationRepository.save(org);
        }
    }

    private void cancelPendingInvitations(Long householdId, Instant now) {
        List<HouseholdInvitation> pending = invitationRepository
                .findByHouseholdIdAndStatusOrderByCreatedAtDesc(householdId, InvitationStatus.PENDING);
        for (HouseholdInvitation inv : pending) {
            inv.setStatus(InvitationStatus.CANCELLED);
            inv.setRespondedAt(now);
            invitationRepository.save(inv);
        }
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
