package com.pawcare.admin.service;

import com.pawcare.admin.dto.AdminAuditLogDto;
import com.pawcare.admin.entity.AdminAuditLog;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.repository.AdminAuditLogRepository;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.regex.Pattern;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminAuditLogService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    // Redact accidental sensitive patterns (passwords, hashes, JWTs, session IDs, API keys, JDBC URLs)
    private static final Pattern SENSITIVE_PATTERN = Pattern.compile(
            "(?i)(password\\w*|passwd|secret|token|jwt|bearer\\s+[\\w.-]+|jsessionid\\s*=\\s*[^\\s;]+|api[_-]?key\\s*[:=]\\s*[^\\s]+|jdbc:[^\\s]+|\\$2[aby]\\$\\d{2}\\$[./A-Za-z0-9]{53})"
    );

    private final AdminAuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    public AdminAuditLogService(
            AdminAuditLogRepository auditLogRepository,
            UserRepository userRepository
    ) {
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public AdminAuditLog record(
            Long actorId,
            AuditAction action,
            String targetType,
            Long targetId,
            AuditResult result,
            String description
    ) {
        String actorName = "Hệ thống";
        String actorEmail = "system@pawcare.local";
        Long resolvedActorId = null;

        if (actorId != null) {
            User actor = userRepository.findById(actorId).orElse(null);
            if (actor != null) {
                resolvedActorId = actor.getId();
                actorName = actor.getFullName();
                actorEmail = actor.getEmail();
            }
        }

        AdminAuditLog log = new AdminAuditLog();
        log.setActorId(resolvedActorId);
        log.setActorName(actorName);
        log.setActorEmail(actorEmail);
        log.setAction(action == null ? AuditAction.ADMIN_OTHER : action);
        log.setTargetType(targetType == null || targetType.isBlank() ? "SYSTEM" : targetType.trim().toUpperCase());
        log.setTargetId(targetId);
        log.setResult(result == null ? AuditResult.SUCCESS : result);
        log.setDescription(sanitizeDescription(description));
        return auditLogRepository.save(log);
    }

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
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String normalizedActor = (actorKeyword == null || actorKeyword.isBlank()) ? null : actorKeyword.trim();

        ZoneId zone = ZoneId.systemDefault();
        Instant fromInstant = fromDate == null ? null : fromDate.atStartOfDay(zone).toInstant();
        Instant toInstant = toDate == null ? null : toDate.plusDays(1).atStartOfDay(zone).toInstant();

        Pageable pageable = PageRequest.of(
                safePage,
                safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))
        );

        return auditLogRepository.searchAuditLogs(
                normalizedActor, action, result, fromInstant, toInstant, pageable
        ).map(AdminAuditLogDto::from);
    }

    @Transactional(readOnly = true)
    public AdminAuditLogDto getLogDetail(Long id) {
        if (id == null || id <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy bản ghi nhật ký.");
        }
        AdminAuditLog log = auditLogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bản ghi nhật ký #" + id + "."));
        return AdminAuditLogDto.from(log);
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
