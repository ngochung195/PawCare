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
}
