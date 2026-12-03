package com.pawcare.security;

import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.entity.Household;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.organization.repository.OrganizationRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Membership-level multi-tenant authorization guard for Organizations.
 * System ADMIN role does NOT bypass this guard.
 */
@Component
public class OrganizationAccessGuard {

    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository memberRepository;
    private final HouseholdRepository householdRepository;

    public OrganizationAccessGuard(
            OrganizationRepository organizationRepository,
            OrganizationMemberRepository memberRepository,
            HouseholdRepository householdRepository
    ) {
        this.organizationRepository = organizationRepository;
        this.memberRepository = memberRepository;
        this.householdRepository = householdRepository;
    }

    public Organization requireActiveOrganization(Long organizationId) {
        if (organizationId == null || organizationId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy tổ chức hợp lệ.");
        }
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        if (org.getStatus() == OrganizationStatus.ARCHIVED) {
            throw new AccessDeniedOrganizationException("Tổ chức này đã được lưu trữ và không còn khả dụng.");
        }
        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new AccessDeniedOrganizationException("Tổ chức này hiện không ở trạng thái hoạt động.");
        }
        return org;
    }

    public OrganizationContext requireMembership(Long userId, Long organizationId) {
        OrganizationContext context = requireMembershipAllowLocked(userId, organizationId);
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        if (org.getStatus() != OrganizationStatus.ACTIVE) {
            throw new AccessDeniedOrganizationException("Tổ chức này hiện đang bị khóa hoặc chưa được kích hoạt.");
        }
        return context;
    }

    public OrganizationContext requireMembershipAllowLocked(Long userId, Long organizationId) {
        if (userId == null || organizationId == null || organizationId <= 0) {
            throw new AccessDeniedOrganizationException("Bạn không có quyền truy cập tổ chức này.");
        }

        OrganizationMember member = memberRepository
                .findWithDetailsByOrganizationIdAndUserId(organizationId, userId)
                .orElseThrow(() -> new AccessDeniedOrganizationException("Bạn không phải là thành viên của tổ chức này."));

        if (member.getStatus() != MembershipStatus.ACTIVE) {
            throw new AccessDeniedOrganizationException("Tư cách thành viên của bạn tại tổ chức này không còn hiệu lực.");
        }

        Organization org = member.getOrganization();
        if (org.getStatus() == OrganizationStatus.ARCHIVED) {
            throw new AccessDeniedOrganizationException("Tổ chức này đã được lưu trữ và không còn khả dụng.");
        }

        return buildContext(member);
    }

    public boolean hasMembership(Long userId, Long organizationId) {
        if (userId == null || organizationId == null || organizationId <= 0) {
            return false;
        }
        Optional<OrganizationMember> memberOpt = memberRepository
                .findWithDetailsByOrganizationIdAndUserId(organizationId, userId);
        if (memberOpt.isEmpty()) {
            return false;
        }
        OrganizationMember member = memberOpt.get();
        return member.getStatus() == MembershipStatus.ACTIVE
                && member.getOrganization().getStatus() == OrganizationStatus.ACTIVE;
    }

    public OrganizationContext requireOrganizationResource(
            Long userId,
            Long activeOrganizationId,
            Long resourceOrganizationId
    ) {
        OrganizationContext context = requireMembership(userId, activeOrganizationId);
        if (resourceOrganizationId == null || !resourceOrganizationId.equals(activeOrganizationId)) {
            throw new AccessDeniedOrganizationException(
                    "Tài nguyên này không thuộc tổ chức đang làm việc hiện tại."
            );
        }
        return context;
    }

    OrganizationContext buildContext(OrganizationMember member) {
        Organization org = member.getOrganization();
        Long householdId = (org.getType() == OrganizationType.HOUSEHOLD)
                ? householdRepository.findByOrganizationId(org.getId()).map(Household::getId).orElse(null)
                : null;
        return new OrganizationContext(
                org.getId(),
                org.getCode(),
                org.getName(),
                org.getType(),
                member.getUser().getId(),
                member.getId(),
                member.getMemberRole(),
                householdId
        );
    }
}
