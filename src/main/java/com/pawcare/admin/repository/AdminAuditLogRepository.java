package com.pawcare.admin.repository;

import com.pawcare.admin.entity.AdminAuditLog;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AdminAuditLogRepository extends JpaRepository<AdminAuditLog, Long> {

    @Query("""
            SELECT a FROM AdminAuditLog a
            WHERE (
                    :actorKeyword IS NULL
                    OR LOWER(a.actorName) LIKE LOWER(CONCAT('%', :actorKeyword, '%'))
                    OR LOWER(a.actorEmail) LIKE LOWER(CONCAT('%', :actorKeyword, '%'))
                  )
              AND (:action IS NULL OR a.action = :action)
              AND (:result IS NULL OR a.result = :result)
              AND (:fromInstant IS NULL OR a.createdAt >= :fromInstant)
              AND (:toInstant IS NULL OR a.createdAt < :toInstant)
            """)
    Page<AdminAuditLog> searchAuditLogs(
            @Param("actorKeyword") String actorKeyword,
            @Param("action") AuditAction action,
            @Param("result") AuditResult result,
            @Param("fromInstant") Instant fromInstant,
            @Param("toInstant") Instant toInstant,
            Pageable pageable
    );

    @Query("""
            SELECT a FROM AdminAuditLog a
            WHERE (:organizationId IS NULL OR a.organizationId = :organizationId)
              AND (:systemOnly = false OR a.organizationId IS NULL)
              AND (
                    :actorKeyword IS NULL
                    OR LOWER(a.actorName) LIKE LOWER(CONCAT('%', :actorKeyword, '%'))
                    OR LOWER(a.actorEmail) LIKE LOWER(CONCAT('%', :actorKeyword, '%'))
                  )
              AND (:action IS NULL OR a.action = :action)
              AND (:targetType IS NULL OR UPPER(a.targetType) = UPPER(:targetType))
              AND (:result IS NULL OR a.result = :result)
              AND (:fromInstant IS NULL OR a.createdAt >= :fromInstant)
              AND (:toInstant IS NULL OR a.createdAt < :toInstant)
            """)
    Page<AdminAuditLog> searchMultiOrgAuditLogs(
            @Param("organizationId") Long organizationId,
            @Param("systemOnly") boolean systemOnly,
            @Param("actorKeyword") String actorKeyword,
            @Param("action") AuditAction action,
            @Param("targetType") String targetType,
            @Param("result") AuditResult result,
            @Param("fromInstant") Instant fromInstant,
            @Param("toInstant") Instant toInstant,
            Pageable pageable
    );

    @Query("""
            SELECT a FROM AdminAuditLog a
            WHERE a.organizationId = :organizationId
              AND (
                    :actorKeyword IS NULL
                    OR LOWER(a.actorName) LIKE LOWER(CONCAT('%', :actorKeyword, '%'))
                    OR LOWER(a.actorEmail) LIKE LOWER(CONCAT('%', :actorKeyword, '%'))
                  )
              AND (:action IS NULL OR a.action = :action)
              AND (:targetType IS NULL OR UPPER(a.targetType) = UPPER(:targetType))
              AND (:result IS NULL OR a.result = :result)
              AND (:fromInstant IS NULL OR a.createdAt >= :fromInstant)
              AND (:toInstant IS NULL OR a.createdAt < :toInstant)
            """)
    Page<AdminAuditLog> searchOrganizationAuditLogs(
            @Param("organizationId") Long organizationId,
            @Param("actorKeyword") String actorKeyword,
            @Param("action") AuditAction action,
            @Param("targetType") String targetType,
            @Param("result") AuditResult result,
            @Param("fromInstant") Instant fromInstant,
            @Param("toInstant") Instant toInstant,
            Pageable pageable
    );

    Optional<AdminAuditLog> findByIdAndOrganizationId(Long id, Long organizationId);

    @Query("SELECT DISTINCT a.targetType FROM AdminAuditLog a ORDER BY a.targetType ASC")
    List<String> findDistinctTargetTypes();

    @Query("SELECT DISTINCT a.targetType FROM AdminAuditLog a WHERE a.organizationId = :organizationId ORDER BY a.targetType ASC")
    List<String> findDistinctTargetTypesByOrganizationId(@Param("organizationId") Long organizationId);
}
