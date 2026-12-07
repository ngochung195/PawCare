package com.pawcare.admin.service;

import com.pawcare.admin.dto.AdminAuditLogDto;
import com.pawcare.admin.dto.AdminOrganizationDetailDto;
import com.pawcare.admin.dto.AdminOrganizationListItemDto;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.appointment.repository.AppointmentRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.expense.repository.ExpenseRepository;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.household.entity.Household;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationMemberRepository;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@PreAuthorize("hasRole('ADMIN')")
@Transactional(readOnly = true)
public class AdminOrganizationService {

    private static final int MAX_PAGE_SIZE = 50;

    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository memberRepository;
    private final PetRepository petRepository;
    private final AppointmentRepository appointmentRepository;
    private final OrganizationService organizationService;
    private final AdminAuditLogService auditLogService;
    private final UserRepository userRepository;
    private final HouseholdRepository householdRepository;
    private final CareTaskRepository careTaskRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final ExpenseRepository expenseRepository;

    @Autowired
    public AdminOrganizationService(
            OrganizationRepository organizationRepository,
            OrganizationMemberRepository memberRepository,
            PetRepository petRepository,
            AppointmentRepository appointmentRepository,
            OrganizationService organizationService,
            AdminAuditLogService auditLogService,
            UserRepository userRepository,
            HouseholdRepository householdRepository,
            CareTaskRepository careTaskRepository,
            HealthRecordRepository healthRecordRepository,
            ExpenseRepository expenseRepository
    ) {
        this.organizationRepository = organizationRepository;
        this.memberRepository = memberRepository;
        this.petRepository = petRepository;
        this.appointmentRepository = appointmentRepository;
        this.organizationService = organizationService;
        this.auditLogService = auditLogService;
        this.userRepository = userRepository;
        this.householdRepository = householdRepository;
        this.careTaskRepository = careTaskRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.expenseRepository = expenseRepository;
    }

    public Page<AdminOrganizationListItemDto> searchOrganizations(
            String keyword,
            OrganizationType type,
            OrganizationStatus status,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "id"));

        return organizationRepository.searchAdminOrganizations(normalizedKeyword, type, status, pageable)
                .map(org -> new AdminOrganizationListItemDto(
                        org.getId(),
                        org.getCode(),
                        org.getName(),
                        org.getType(),
                        org.getStatus(),
                        org.getOwner() != null ? org.getOwner().getId() : null,
                        org.getOwner() != null ? org.getOwner().getFullName() : "—",
                        org.getOwner() != null ? org.getOwner().getEmail() : "—",
                        memberRepository.countByOrganizationIdAndStatus(org.getId(), MembershipStatus.ACTIVE),
                        petRepository.countByOrganizationId(org.getId()),
                        appointmentRepository.countByOrganizationId(org.getId()),
                        org.getCreatedAt()
                ));
    }

    public AdminOrganizationDetailDto getOrganizationDetail(Long organizationId) {
        if (organizationId == null || organizationId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy tổ chức.");
        }
        Organization org = organizationRepository.findWithOwnerById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));

        List<OrganizationMember> activeMembers = memberRepository.findMembersByOrganizationAndStatus(
                org.getId(), MembershipStatus.ACTIVE
        );
        List<AdminOrganizationDetailDto.MemberRow> memberRows = activeMembers.stream()
                .map(m -> new AdminOrganizationDetailDto.MemberRow(
                        m.getUser().getId(),
                        m.getUser().getFullName(),
                        m.getUser().getEmail(),
                        m.getMemberRole(),
                        m.getStatus(),
                        m.getJoinedAt()
                ))
                .toList();

        List<AdminOrganizationDetailDto.PetRow> petRows = petRepository.findByOrganizationIdOrderByIdAsc(org.getId())
                .stream()
                .map(p -> new AdminOrganizationDetailDto.PetRow(
                        p.getId(), p.getName(), p.getSpecies(), p.getBreed(), p.getStatus()
                ))
                .toList();

        long petCount = petRows.size();
        long appointmentCount = appointmentRepository.countByOrganizationId(org.getId());
        long careTaskCount = 0L;
        long healthRecordCount = 0L;
        BigDecimal totalExpenseAmount = BigDecimal.ZERO;

        if (org.getType() == OrganizationType.HOUSEHOLD) {
            Household hh = householdRepository.findByOrganizationId(org.getId()).orElse(null);
            if (hh != null) {
                careTaskCount = careTaskRepository.countByHouseholdId(hh.getId());
                healthRecordCount = healthRecordRepository.countByHouseholdId(hh.getId());
                BigDecimal sum = expenseRepository.sumAllActiveAmountByHousehold(hh.getId());
                totalExpenseAmount = sum != null ? sum : BigDecimal.ZERO;
            }
        }

        List<AdminAuditLogDto> recentLogs = auditLogService.searchMultiOrgLogs(
                org.getId(), false, null, null, null, null, null, null, 0, 10
        ).getContent();

        return new AdminOrganizationDetailDto(
                org.getId(),
                org.getCode(),
                org.getName(),
                org.getType(),
                org.getStatus(),
                org.getPhone(),
                org.getEmail(),
                org.getAddress(),
                org.getTimezone(),
                org.getOwner() != null ? org.getOwner().getId() : null,
                org.getOwner() != null ? org.getOwner().getFullName() : "—",
                org.getOwner() != null ? org.getOwner().getEmail() : "—",
                memberRows.size(),
                petCount,
                appointmentCount,
                careTaskCount,
                healthRecordCount,
                totalExpenseAmount,
                org.getCreatedAt(),
                memberRows,
                petRows,
                recentLogs
        );
    }

    @Transactional
    public void lockOrganization(Long organizationId, Long adminUserId, String reason) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        if (org.getStatus() == OrganizationStatus.LOCKED) {
            throw new BusinessRuleException("Tổ chức này hiện đã bị khóa.");
        }
        if (org.getStatus() == OrganizationStatus.ARCHIVED) {
            throw new BusinessRuleException("Tổ chức đã lưu trữ, không thể khóa.");
        }
        organizationService.updateOrganizationStatus(organizationId, adminUserId, OrganizationStatus.LOCKED, reason);
    }

    @Transactional
    public void unlockOrganization(Long organizationId, Long adminUserId, String reason) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        if (org.getStatus() == OrganizationStatus.ACTIVE) {
            throw new BusinessRuleException("Tổ chức này hiện đang hoạt động.");
        }
        if (org.getStatus() == OrganizationStatus.ARCHIVED) {
            throw new BusinessRuleException("Tổ chức đã lưu trữ, không thể mở khóa trực tiếp.");
        }
        organizationService.updateOrganizationStatus(organizationId, adminUserId, OrganizationStatus.ACTIVE, reason);
    }

    public List<User> listActiveUsersForOwner() {
        return userRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .toList();
    }

    @Transactional
    public OrganizationSummaryDto createOrganization(
            Long ownerUserId,
            String name,
            String code,
            OrganizationType type,
            String phone,
            String email,
            String address
    ) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setCode(code);
        req.setType(type != null ? type : OrganizationType.PET_SHOP);
        req.setPhone(phone);
        req.setEmail(email);
        req.setAddress(address);
        return organizationService.createOrganization(ownerUserId, req);
    }

    @Transactional
    public OrganizationSummaryDto updateOrganization(
            Long organizationId,
            Long adminUserId,
            String name,
            String phone,
            String email,
            String address,
            String timezone
    ) {
        return organizationService.updateOrganization(organizationId, adminUserId, name, phone, email, address, timezone);
    }

    @Transactional
    public void deleteOrganization(Long organizationId, Long adminUserId) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        long petCount = petRepository.countByOrganizationId(org.getId());
        long apptCount = appointmentRepository.countByOrganizationId(org.getId());
        if (petCount > 0 || apptCount > 0) {
            throw new BusinessRuleException(
                    "Không thể xóa vĩnh viễn tổ chức đang có " + petCount + " thú cưng hoặc " + apptCount
                            + " lịch hẹn liên kết. Vui lòng sử dụng chức năng Khóa tổ chức để bảo toàn dữ liệu lịch sử."
            );
        }
        String orgName = org.getName();
        String orgCode = org.getCode();
        try {
            organizationRepository.delete(org);
            organizationRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException(
                    "Tổ chức \"" + orgName + "\" đang có dữ liệu liên kết (thành viên, hộ gia đình, khách hàng hoặc nhân viên) nên không thể xóa vĩnh viễn. Vui lòng dùng chức năng Khóa tổ chức."
            );
        }
        auditLogService.recordEvent(
                null,
                adminUserId,
                AuditAction.ADMIN_OTHER,
                "ORGANIZATION",
                organizationId,
                AuditResult.SUCCESS,
                "Xóa tổ chức " + orgName + " (" + orgCode + ").",
                null,
                null
        );
    }
}
