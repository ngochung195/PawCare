package com.pawcare.organization.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.mapper.OrganizationMapper;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@Transactional(readOnly = true)
public class OrganizationService {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OrganizationRepository organizationRepository;
    private final HouseholdRepository householdRepository;
    private final HouseholdMemberRepository householdMemberRepository;
    private final OrganizationMemberService organizationMemberService;
    private final UserRepository userRepository;
    private final OrganizationMapper organizationMapper;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public OrganizationService(
            OrganizationRepository organizationRepository,
            HouseholdRepository householdRepository,
            HouseholdMemberRepository householdMemberRepository,
            OrganizationMemberService organizationMemberService,
            UserRepository userRepository,
            OrganizationMapper organizationMapper,
            AdminAuditLogService auditLogService
    ) {
        this.organizationRepository = organizationRepository;
        this.householdRepository = householdRepository;
        this.householdMemberRepository = householdMemberRepository;
        this.organizationMemberService = organizationMemberService;
        this.userRepository = userRepository;
        this.organizationMapper = organizationMapper;
        this.auditLogService = auditLogService;
    }

    public OrganizationService(
            OrganizationRepository organizationRepository,
            HouseholdRepository householdRepository,
            HouseholdMemberRepository householdMemberRepository,
            OrganizationMemberService organizationMemberService,
            UserRepository userRepository,
            OrganizationMapper organizationMapper
    ) {
        this(organizationRepository, householdRepository, householdMemberRepository,
                organizationMemberService, userRepository, organizationMapper, null);
    }

    @Transactional
    public OrganizationSummaryDto createOrganization(Long ownerUserId, CreateOrganizationRequest request) {
        if (request == null || request.getType() == null) {
            throw new BusinessRuleException("Loại hình tổ chức không hợp lệ.");
        }
        if (!request.getType().isEnabledInCurrentPhase()) {
            throw new BusinessRuleException("Loại hình tổ chức " + request.getType().getDisplayName()
                    + " chưa được mở triển khai ở giai đoạn hiện tại.");
        }

        User owner = userRepository.findById(ownerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        String normalizedName = normalizeName(request.getName());
        if (normalizedName.isEmpty()) {
            throw new BusinessRuleException("Tên tổ chức không được để trống.");
        }

        validateNoDuplicateForOwner(owner.getId(), request.getType(), normalizedName, null);
        String resolvedCode = resolveAndValidateCode(request.getCode(), request.getType());

        Organization org = new Organization();
        org.setCode(resolvedCode);
        org.setName(normalizedName);
        org.setType(request.getType());
        // PET_SHOP and HOUSEHOLD default to ACTIVE in current phase (PENDING_APPROVAL reserved for future)
        org.setStatus(OrganizationStatus.ACTIVE);
        org.setPhone(blankToNull(request.getPhone()));
        org.setEmail(blankToNull(request.getEmail()));
        org.setAddress(blankToNull(request.getAddress()));
        org.setTimezone(blankToNull(request.getTimezone()) != null ? request.getTimezone().trim() : "Asia/Ho_Chi_Minh");
        org.setOwner(owner);
        Organization savedOrg = organizationRepository.save(org);
        organizationMemberService.ensureOwnerMembership(savedOrg, owner);

        Long householdId = null;
        if (request.getType() == OrganizationType.HOUSEHOLD) {
            Household household = new Household();
            household.setOrganization(savedOrg);
            household.setName(normalizedName);
            household.setDescription(blankToNull(request.getDescription()));
            household.setStatus(HouseholdStatus.ACTIVE);
            household.setCreatedBy(owner);
            Household savedHousehold = householdRepository.save(household);

            HouseholdMember ownerMember = new HouseholdMember();
            ownerMember.setHousehold(savedHousehold);
            ownerMember.setUser(owner);
            ownerMember.setRole(HouseholdRole.OWNER);
            ownerMember.setStatus(MemberStatus.ACTIVE);
            ownerMember.setJoinedAt(Instant.now());
            householdMemberRepository.save(ownerMember);

            householdId = savedHousehold.getId();
        }

        if (auditLogService != null) {
            auditLogService.recordEvent(
                    savedOrg.getId(),
                    ownerUserId,
                    AuditAction.ORGANIZATION_CREATED,
                    "ORGANIZATION",
                    savedOrg.getId(),
                    AuditResult.SUCCESS,
                    "Tạo tổ chức " + savedOrg.getName() + " (" + savedOrg.getCode() + ").",
                    null,
                    snapshotOrganization(savedOrg)
            );
        }

        return organizationMapper.toSummary(savedOrg, householdId);
    }

    @Transactional
    public OrganizationSummaryDto updateOrganization(
            Long organizationId,
            Long actorUserId,
            String name,
            String phone,
            String email,
            String address,
            String timezone
    ) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        Map<String, Object> before = snapshotOrganization(org);

        if (name != null && !name.isBlank()) {
            String normalizedName = normalizeName(name);
            validateNoDuplicateForOwner(org.getOwner().getId(), org.getType(), normalizedName, org.getId());
            org.setName(normalizedName);
        }
        if (phone != null) {
            org.setPhone(blankToNull(phone));
        }
        if (email != null) {
            org.setEmail(blankToNull(email));
        }
        if (address != null) {
            org.setAddress(blankToNull(address));
        }
        if (timezone != null && !timezone.isBlank()) {
            org.setTimezone(timezone.trim());
        }
        Organization saved = organizationRepository.save(org);
        if (saved.getType() == OrganizationType.HOUSEHOLD) {
            householdRepository.findByOrganizationId(saved.getId()).ifPresent(hh -> {
                hh.setName(saved.getName());
                householdRepository.save(hh);
            });
        }

        if (auditLogService != null) {
            auditLogService.recordEvent(
                    saved.getId(),
                    actorUserId,
                    AuditAction.ORGANIZATION_UPDATED,
                    "ORGANIZATION",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Cập nhật thông tin tổ chức " + saved.getName() + ".",
                    before,
                    snapshotOrganization(saved)
            );
        }
        Long householdId = saved.getType() == OrganizationType.HOUSEHOLD
                ? householdRepository.findByOrganizationId(saved.getId()).map(Household::getId).orElse(null)
                : null;
        return organizationMapper.toSummary(saved, householdId);
    }

    @Transactional
    public OrganizationSummaryDto updateOrganizationStatus(
            Long organizationId,
            Long actorUserId,
            OrganizationStatus newStatus,
            String reason
    ) {
        if (newStatus == null) {
            throw new BusinessRuleException("Trạng thái tổ chức không hợp lệ.");
        }
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        Map<String, Object> before = snapshotOrganization(org);
        org.setStatus(newStatus);
        Organization saved = organizationRepository.save(org);
        if (saved.getType() == OrganizationType.HOUSEHOLD) {
            householdRepository.findByOrganizationId(saved.getId()).ifPresent(hh -> {
                hh.setStatus(newStatus == OrganizationStatus.LOCKED ? HouseholdStatus.LOCKED : HouseholdStatus.ACTIVE);
                householdRepository.save(hh);
            });
        }

        if (auditLogService != null) {
            String desc = "Thay đổi trạng thái tổ chức " + saved.getName() + " sang " + newStatus.name()
                    + (reason != null && !reason.isBlank() ? " (" + reason.trim() + ")" : "") + ".";
            auditLogService.recordEvent(
                    saved.getId(),
                    actorUserId,
                    AuditAction.ORGANIZATION_LOCKED,
                    "ORGANIZATION",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    desc,
                    before,
                    snapshotOrganization(saved)
            );
        }
        Long householdId = saved.getType() == OrganizationType.HOUSEHOLD
                ? householdRepository.findByOrganizationId(saved.getId()).map(Household::getId).orElse(null)
                : null;
        return organizationMapper.toSummary(saved, householdId);
    }

    private Map<String, Object> snapshotOrganization(Organization org) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", org.getId());
        snap.put("code", org.getCode());
        snap.put("name", org.getName());
        snap.put("type", org.getType() != null ? org.getType().name() : null);
        snap.put("status", org.getStatus() != null ? org.getStatus().name() : null);
        snap.put("phone", org.getPhone());
        snap.put("email", org.getEmail());
        snap.put("address", org.getAddress());
        snap.put("timezone", org.getTimezone());
        snap.put("ownerId", org.getOwner() != null ? org.getOwner().getId() : null);
        return snap;
    }

    @Transactional
    public Organization createHouseholdOrganization(User owner, String rawName) {
        String normalizedName = normalizeName(rawName);
        if (normalizedName.isEmpty()) {
            throw new BusinessRuleException("Tên hộ gia đình không được để trống.");
        }
        validateNoDuplicateForOwner(owner.getId(), OrganizationType.HOUSEHOLD, normalizedName, null);

        Organization org = new Organization();
        org.setCode(generateUniqueCode(OrganizationType.HOUSEHOLD));
        org.setName(normalizedName);
        org.setType(OrganizationType.HOUSEHOLD);
        org.setStatus(OrganizationStatus.ACTIVE);
        org.setTimezone("Asia/Ho_Chi_Minh");
        org.setOwner(owner);
        Organization savedOrg = organizationRepository.save(org);
        organizationMemberService.ensureOwnerMembership(savedOrg, owner);
        return savedOrg;
    }

    public OrganizationSummaryDto getById(Long organizationId) {
        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + organizationId + "."));
        Long householdId = org.getType() == OrganizationType.HOUSEHOLD
                ? householdRepository.findByOrganizationId(org.getId()).map(Household::getId).orElse(null)
                : null;
        return organizationMapper.toSummary(org, householdId);
    }

    public List<OrganizationSummaryDto> listByOwner(Long ownerUserId) {
        return organizationRepository.findByOwnerIdOrderByIdAsc(ownerUserId).stream()
                .map(org -> {
                    Long hhId = org.getType() == OrganizationType.HOUSEHOLD
                            ? householdRepository.findByOrganizationId(org.getId()).map(Household::getId).orElse(null)
                            : null;
                    return organizationMapper.toSummary(org, hhId);
                })
                .toList();
    }

    public void validateNoDuplicateForOwner(Long ownerId, OrganizationType type, String normalizedName, Long excludeOrgId) {
        boolean duplicate = (excludeOrgId == null)
                ? organizationRepository.existsActiveDuplicateForOwner(ownerId, type, normalizedName)
                : organizationRepository.existsActiveDuplicateForOwnerExcludingId(ownerId, type, normalizedName, excludeOrgId);
        if (duplicate) {
            throw new BusinessRuleException(
                    "Bạn đã có một " + type.getDisplayName().toLowerCase() + " mang tên \"" + normalizedName + "\" rồi."
            );
        }
    }

    public static String normalizeName(String rawName) {
        if (rawName == null) {
            return "";
        }
        return rawName.trim().replaceAll("\\s+", " ");
    }

    public static String generateRandomCode(OrganizationType type) {
        StringBuilder sb = new StringBuilder(type.getCodePrefix()).append('-');
        for (int i = 0; i < 8; i++) {
            sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
        }
        return sb.toString();
    }

    private String resolveAndValidateCode(String requestedCode, OrganizationType type) {
        if (requestedCode == null || requestedCode.isBlank()) {
            return generateUniqueCode(type);
        }
        String normalizedCode = requestedCode.trim().toUpperCase();
        if (organizationRepository.existsByCodeIgnoreCase(normalizedCode)) {
            throw new BusinessRuleException("Mã tổ chức \"" + normalizedCode + "\" đã tồn tại trong hệ thống.");
        }
        return normalizedCode;
    }

    private String generateUniqueCode(OrganizationType type) {
        for (int attempt = 0; attempt < 20; attempt++) {
            String candidate = generateRandomCode(type);
            if (!organizationRepository.existsByCodeIgnoreCase(candidate)) {
                return candidate;
            }
        }
        throw new BusinessRuleException("Không thể sinh mã tổ chức duy nhất. Vui lòng thử lại.");
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
