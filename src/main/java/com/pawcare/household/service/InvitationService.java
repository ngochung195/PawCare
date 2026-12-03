package com.pawcare.household.service;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.dto.InvitationViewDto;
import com.pawcare.household.dto.InviteMemberForm;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdInvitation;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.InvitationStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdInvitationRepository;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class InvitationService {

    private static final long INVITATION_VALIDITY_DAYS = 7L;

    private final HouseholdInvitationRepository invitationRepository;
    private final HouseholdMemberRepository memberRepository;
    private final UserRepository userRepository;
    private final HouseholdAccessGuard accessGuard;
    private final OrganizationMemberService organizationMemberService;

    public InvitationService(
            HouseholdInvitationRepository invitationRepository,
            HouseholdMemberRepository memberRepository,
            UserRepository userRepository,
            HouseholdAccessGuard accessGuard
    ) {
        this(invitationRepository, memberRepository, userRepository, accessGuard, null);
    }

    @Autowired
    public InvitationService(
            HouseholdInvitationRepository invitationRepository,
            HouseholdMemberRepository memberRepository,
            UserRepository userRepository,
            HouseholdAccessGuard accessGuard,
            OrganizationMemberService organizationMemberService
    ) {
        this.invitationRepository = invitationRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
        this.organizationMemberService = organizationMemberService;
    }

    @Transactional
    public InvitationViewDto sendInvitation(Long ownerId, Long householdId, InviteMemberForm form) {
        HouseholdMember owner = accessGuard.requireOwner(ownerId, householdId);
        Household household = owner.getHousehold();
        String targetEmail = normalizeEmail(form.getEmail());

        if (memberRepository.existsByHouseholdIdAndUserEmailIgnoreCaseAndStatus(
                householdId, targetEmail, MemberStatus.ACTIVE)) {
            throw new BusinessRuleException("Người dùng với email này hiện đã là thành viên của hộ gia đình.");
        }

        Instant now = Instant.now();
        List<HouseholdInvitation> existingPending = invitationRepository
                .findByHouseholdIdAndInvitedEmailIgnoreCaseAndStatus(householdId, targetEmail, InvitationStatus.PENDING);

        for (HouseholdInvitation inv : existingPending) {
            if (inv.isExpiredAt(now)) {
                inv.setStatus(InvitationStatus.EXPIRED);
                invitationRepository.save(inv);
            } else {
                throw new BusinessRuleException("Đã có lời mời đang chờ phản hồi cho email này trong hộ gia đình.");
            }
        }

        HouseholdInvitation invitation = new HouseholdInvitation();
        invitation.setHousehold(household);
        invitation.setInvitedEmail(targetEmail);
        invitation.setInvitedRole(HouseholdRole.MEMBER);
        invitation.setToken(UUID.randomUUID().toString().replace("-", ""));
        invitation.setStatus(InvitationStatus.PENDING);
        invitation.setInvitedBy(owner.getUser());
        invitation.setExpiresAt(now.plus(INVITATION_VALIDITY_DAYS, ChronoUnit.DAYS));

        HouseholdInvitation saved = invitationRepository.save(invitation);
        return InvitationViewDto.from(saved);
    }

    @Transactional
    public List<InvitationViewDto> listMyPendingInvitations(String userEmail) {
        String normalized = normalizeEmail(userEmail);
        Instant now = Instant.now();
        List<HouseholdInvitation> pending = invitationRepository
                .findByInvitedEmailIgnoreCaseAndStatusWithDetails(normalized, InvitationStatus.PENDING);

        for (HouseholdInvitation inv : pending) {
            if (inv.isExpiredAt(now)) {
                inv.setStatus(InvitationStatus.EXPIRED);
                invitationRepository.save(inv);
            } else if (inv.getHousehold().getStatus() != HouseholdStatus.ACTIVE) {
                inv.setStatus(InvitationStatus.CANCELLED);
                inv.setRespondedAt(now);
                invitationRepository.save(inv);
            }
        }

        return pending.stream()
                .filter(inv -> inv.getStatus() == InvitationStatus.PENDING)
                .map(InvitationViewDto::from)
                .toList();
    }

    @Transactional(noRollbackFor = BusinessRuleException.class)
    public Long acceptInvitation(Long userId, String userEmail, Long invitationId) {
        HouseholdInvitation invitation = invitationRepository.findWithDetailsById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lời mời tham gia hộ gia đình."));

        verifyRecipient(userEmail, invitation);

        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BusinessRuleException("Lời mời này không còn ở trạng thái chờ phản hồi.");
        }

        Instant now = Instant.now();
        if (invitation.isExpiredAt(now)) {
            invitation.setStatus(InvitationStatus.EXPIRED);
            invitationRepository.save(invitation);
            throw new BusinessRuleException("Lời mời này đã hết hạn và không thể chấp nhận.");
        }

        Household household = invitation.getHousehold();
        if (household.getStatus() != HouseholdStatus.ACTIVE) {
            invitation.setStatus(InvitationStatus.CANCELLED);
            invitation.setRespondedAt(now);
            invitationRepository.save(invitation);
            throw new BusinessRuleException("Hộ gia đình này đã đóng và không thể tham gia.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        Optional<HouseholdMember> existingMemberOpt = memberRepository
                .findByHouseholdIdAndUserId(household.getId(), userId);

        if (existingMemberOpt.isPresent()) {
            HouseholdMember existingMember = existingMemberOpt.get();
            if (existingMember.getStatus() == MemberStatus.ACTIVE) {
                invitation.setStatus(InvitationStatus.ACCEPTED);
                invitation.setRespondedAt(now);
                invitationRepository.save(invitation);
                throw new BusinessRuleException("Bạn hiện đã là thành viên của hộ gia đình này.");
            }
            existingMember.setStatus(MemberStatus.ACTIVE);
            existingMember.setRole(HouseholdRole.MEMBER);
            existingMember.setJoinedAt(now);
            existingMember.setLeftAt(null);
            memberRepository.save(existingMember);
        } else {
            HouseholdMember newMember = new HouseholdMember();
            newMember.setHousehold(household);
            newMember.setUser(user);
            newMember.setRole(HouseholdRole.MEMBER);
            newMember.setStatus(MemberStatus.ACTIVE);
            newMember.setJoinedAt(now);
            memberRepository.save(newMember);
        }

        if (household.getOrganization() != null && organizationMemberService != null) {
            organizationMemberService.syncFromHouseholdMember(
                    household.getOrganization(), user, HouseholdRole.MEMBER, MemberStatus.ACTIVE, now, null
            );
        }

        invitation.setStatus(InvitationStatus.ACCEPTED);
        invitation.setRespondedAt(now);
        invitationRepository.save(invitation);

        return household.getId();
    }

    @Transactional(noRollbackFor = BusinessRuleException.class)
    public void declineInvitation(String userEmail, Long invitationId) {
        HouseholdInvitation invitation = invitationRepository.findWithDetailsById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lời mời tham gia hộ gia đình."));

        verifyRecipient(userEmail, invitation);

        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BusinessRuleException("Lời mời này không còn ở trạng thái chờ phản hồi.");
        }

        Instant now = Instant.now();
        if (invitation.isExpiredAt(now)) {
            invitation.setStatus(InvitationStatus.EXPIRED);
            invitationRepository.save(invitation);
            throw new BusinessRuleException("Lời mời này đã hết hạn.");
        }

        invitation.setStatus(InvitationStatus.DECLINED);
        invitation.setRespondedAt(now);
        invitationRepository.save(invitation);
    }

    @Transactional
    public void cancelInvitation(Long ownerId, Long householdId, Long invitationId) {
        accessGuard.requireOwner(ownerId, householdId);

        HouseholdInvitation invitation = invitationRepository.findWithDetailsById(invitationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lời mời cần hủy."));

        if (!invitation.getHousehold().getId().equals(householdId)) {
            throw new AccessDeniedHouseholdException("Lời mời không thuộc hộ gia đình này.");
        }
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw new BusinessRuleException("Chỉ có thể hủy lời mời đang ở trạng thái chờ phản hồi.");
        }

        invitation.setStatus(InvitationStatus.CANCELLED);
        invitation.setRespondedAt(Instant.now());
        invitationRepository.save(invitation);
    }

    private void verifyRecipient(String userEmail, HouseholdInvitation invitation) {
        if (!normalizeEmail(userEmail).equalsIgnoreCase(invitation.getInvitedEmail())) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền phản hồi lời mời của người khác.");
        }
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
