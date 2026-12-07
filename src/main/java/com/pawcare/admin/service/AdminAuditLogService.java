package com.pawcare.admin.service;

import com.pawcare.admin.dto.AdminAuditLogDto;
import com.pawcare.admin.entity.AdminAuditLog;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.repository.AdminAuditLogRepository;
import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.rbac.service.PermissionCheckService;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class AdminAuditLogService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    // Redact accidental sensitive key=value pairs AND standalone sensitive tokens/hashes/URLs
    private static final Pattern SENSITIVE_PATTERN = Pattern.compile(
            "(?i)(password\\w*\\s*[:=]\\s*[^\\s,;]+|passwd\\s*[:=]\\s*[^\\s,;]+|secret\\w*\\s*[:=]\\s*[^\\s,;]+|token\\w*\\s*[:=]\\s*[^\\s,;]+|jwt\\s*[:=]\\s*[^\\s,;]+|bearer\\s+[\\w.-]+|jsessionid\\s*=\\s*[^\\s;]+|api[_-]?key\\s*[:=]\\s*[^\\s,;]+|jdbc:[^\\s]+|\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53}|password\\w*|passwd|secret|token|jwt)"
    );

    private final AdminAuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final PermissionCheckService permissionCheckService;

    public AdminAuditLogService(
            AdminAuditLogRepository auditLogRepository,
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            PermissionCheckService permissionCheckService
    ) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.permissionCheckService = permissionCheckService;
    }

    /**
     * Backward-compatible recording method for System Admin & legacy callers (organizationId = null).
     * Append-only: audit logs cannot be modified or deleted via this service.
     */
    @Transactional
    public AdminAuditLog record(
            Long actorId,
            AuditAction action,
            String targetType,
            Long targetId,
            AuditResult result,
            String description
    ) {
        return recordEvent(null, actorId, action, targetType, targetId, result, description, null, null);
    }

    /**
     * Records a Multi-Organization (or System-level if organizationId is null) immutable audit event
     * with sanitized before/after JSON snapshots.
     */
    @Transactional
    public AdminAuditLog recordEvent(
            Long organizationId,
            Long actorId,
            AuditAction action,
            String targetType,
            Long targetId,
            AuditResult result,
            String description,
            Object beforeSnapshot,
            Object afterSnapshot
    ) {
        Long effectiveActorId = actorId != null ? actorId : resolveCurrentSecurityActorId();
        String actorName = "Hệ thống";
        String actorEmail = "system@pawcare.local";
        Long resolvedActorId = null;

        if (effectiveActorId != null) {
            User actor = userRepository.findById(effectiveActorId).orElse(null);
            if (actor != null) {
                resolvedActorId = actor.getId();
                actorName = actor.getFullName();
                actorEmail = actor.getEmail();
            }
        }

        AdminAuditLog log = new AdminAuditLog();
        log.setOrganizationId(organizationId);
        log.setActorId(resolvedActorId);
        log.setActorName(actorName);
        log.setActorEmail(actorEmail);
        log.setAction(action == null ? AuditAction.ADMIN_OTHER : action);
        log.setTargetType(targetType == null || targetType.isBlank() ? "SYSTEM" : targetType.trim().toUpperCase());
        log.setTargetId(targetId);
        log.setResult(result == null ? AuditResult.SUCCESS : result);
        log.setDescription(sanitizeDescription(description));
        log.setBeforeSnapshot(AuditSnapshotSanitizer.toSafeJson(beforeSnapshot));
        log.setAfterSnapshot(AuditSnapshotSanitizer.toSafeJson(afterSnapshot));
        return auditLogRepository.save(log);
    }

    /**
     * Legacy System Admin search signature preserved for backward compatibility.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public Page<AdminAuditLogDto> searchLogs(
            String actorKeyword,
            AuditAction action,
            AuditResult result,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int size
    ) {
        return searchMultiOrgLogs(null, false, actorKeyword, action, null, result, fromDate, toDate, page, size);
    }

    /**
     * System Admin Multi-Organization search across the entire system with optional organization & entity filters.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public Page<AdminAuditLogDto> searchMultiOrgLogs(
            Long organizationId,
            boolean systemOnly,
            String actorKeyword,
            AuditAction action,
            String targetType,
            AuditResult result,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int size
    ) {
        Pageable pageable = buildPageable(page, size);
        String normalizedActor = normalizeText(actorKeyword);
        String normalizedTarget = normalizeText(targetType);
        ZoneId zone = ZoneId.systemDefault();
        Instant fromInstant = fromDate == null ? null : fromDate.atStartOfDay(zone).toInstant();
        Instant toInstant = toDate == null ? null : toDate.plusDays(1).atStartOfDay(zone).toInstant();

        Page<AdminAuditLog> rawPage = auditLogRepository.searchMultiOrgAuditLogs(
                systemOnly ? null : organizationId,
                systemOnly,
                normalizedActor,
                action,
                normalizedTarget,
                result,
                fromInstant,
                toInstant,
                pageable
        );
        return mapPageWithOrgNames(rawPage);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminAuditLogDto getLogDetail(Long id) {
        if (id == null || id <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy bản ghi nhật ký.");
        }
        AdminAuditLog log = auditLogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bản ghi nhật ký #" + id + "."));
        String orgName = resolveOrganizationName(log.getOrganizationId());
        return AdminAuditLogDto.from(log, orgName);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<String> listDistinctTargetTypes() {
        return auditLogRepository.findDistinctTargetTypes();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public List<Organization> listOrganizationsForFilter() {
        return organizationRepository.findAll(Sort.by(Sort.Direction.ASC, "name"));
    }

    /**
     * Organization-scoped search: ONLY returns logs belonging to the given organizationId,
     * and strictly requires AUDIT_VIEW permission on that organization.
     */
    @Transactional(readOnly = true)
    public Page<AdminAuditLogDto> searchOrganizationLogs(
            Long actorUserId,
            Long organizationId,
            String actorKeyword,
            AuditAction action,
            String targetType,
            AuditResult result,
            LocalDate fromDate,
            LocalDate toDate,
            int page,
            int size
    ) {
        requireOrganizationAuditView(actorUserId, organizationId);

        Pageable pageable = buildPageable(page, size);
        String normalizedActor = normalizeText(actorKeyword);
        String normalizedTarget = normalizeText(targetType);
        ZoneId zone = ZoneId.systemDefault();
        Instant fromInstant = fromDate == null ? null : fromDate.atStartOfDay(zone).toInstant();
        Instant toInstant = toDate == null ? null : toDate.plusDays(1).atStartOfDay(zone).toInstant();

        Page<AdminAuditLog> rawPage = auditLogRepository.searchOrganizationAuditLogs(
                organizationId,
                normalizedActor,
                action,
                normalizedTarget,
                result,
                fromInstant,
                toInstant,
                pageable
        );
        String orgName = resolveOrganizationName(organizationId);
        return rawPage.map(entity -> AdminAuditLogDto.from(entity, orgName));
    }

    /**
     * Organization-scoped detail lookup: strictly rejects cross-organization or system-level log IDs.
     */
    @Transactional(readOnly = true)
    public AdminAuditLogDto getOrganizationLogDetail(Long actorUserId, Long organizationId, Long logId) {
        requireOrganizationAuditView(actorUserId, organizationId);
        if (logId == null || logId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy bản ghi nhật ký trong tổ chức.");
        }
        AdminAuditLog log = auditLogRepository.findByIdAndOrganizationId(logId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy bản ghi nhật ký #" + logId + " trong tổ chức hiện tại."
                ));
        String orgName = resolveOrganizationName(organizationId);
        return AdminAuditLogDto.from(log, orgName);
    }

    @Transactional(readOnly = true)
    public List<String> listOrganizationTargetTypes(Long actorUserId, Long organizationId) {
        requireOrganizationAuditView(actorUserId, organizationId);
        return auditLogRepository.findDistinctTargetTypesByOrganizationId(organizationId);
    }

    private void requireOrganizationAuditView(Long actorUserId, Long organizationId) {
        if (actorUserId == null || organizationId == null || organizationId <= 0) {
            throw new AccessDeniedOrganizationException("Bạn không có quyền xem nhật ký hoạt động của tổ chức này.");
        }
        // Allow viewing audit logs even when an organization is locked, as long as the user holds AUDIT_VIEW
        if (!permissionCheckService.hasPermissionAllowLocked(actorUserId, organizationId, PermissionMatrix.AUDIT_VIEW)) {
            throw new AccessDeniedOrganizationException(
                    "Bạn không có quyền xem nhật ký hoạt động của tổ chức (yêu cầu quyền AUDIT_VIEW)."
            );
        }
    }

    private Page<AdminAuditLogDto> mapPageWithOrgNames(Page<AdminAuditLog> page) {
        Set<Long> orgIds = page.getContent().stream()
                .map(AdminAuditLog::getOrganizationId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> orgNameMap = new HashMap<>();
        if (!orgIds.isEmpty()) {
            for (Organization org : organizationRepository.findAllById(orgIds)) {
                orgNameMap.put(org.getId(), org.getName());
            }
        }
        return page.map(entity -> AdminAuditLogDto.from(
                entity,
                entity.getOrganizationId() == null ? null : orgNameMap.get(entity.getOrganizationId())
        ));
    }

    private String resolveOrganizationName(Long organizationId) {
        if (organizationId == null) {
            return null;
        }
        return organizationRepository.findById(organizationId)
                .map(Organization::getName)
                .orElse(null);
    }

    private Pageable buildPageable(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        return PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))
        );
    }

    private String normalizeText(String raw) {
        return (raw == null || raw.isBlank()) ? null : raw.trim();
    }

    private Long resolveCurrentSecurityActorId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CustomUserDetails details) {
            return details.getUserId();
        }
        return null;
    }

    public static String sanitizeDescription(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String sanitized = SENSITIVE_PATTERN.matcher(raw.trim()).replaceAll("[REDACTED]");
        if (sanitized.length() > MAX_DESCRIPTION_LENGTH) {
            return sanitized.substring(0, MAX_DESCRIPTION_LENGTH);
        }
        return sanitized;
    }
}
