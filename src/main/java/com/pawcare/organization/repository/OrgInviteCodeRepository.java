package com.pawcare.organization.repository;

import com.pawcare.organization.entity.InviteCodeStatus;
import com.pawcare.organization.entity.OrgInviteCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrgInviteCodeRepository extends JpaRepository<OrgInviteCode, Long> {

    boolean existsByCodeIgnoreCase(String code);

    long countByOrganizationIdAndStatus(Long organizationId, InviteCodeStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM OrgInviteCode c WHERE c.id = :id")
    Optional<OrgInviteCode> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT c FROM OrgInviteCode c
            JOIN FETCH c.organization o
            JOIN FETCH c.defaultRole r
            JOIN FETCH c.createdBy u
            WHERE UPPER(c.code) = UPPER(:code)
            """)
    Optional<OrgInviteCode> findWithDetailsByCodeIgnoreCase(@Param("code") String code);

    @Query("""
            SELECT c FROM OrgInviteCode c
            JOIN FETCH c.defaultRole r
            JOIN FETCH c.createdBy u
            WHERE c.organization.id = :organizationId
            ORDER BY c.createdAt DESC, c.id DESC
            """)
    List<OrgInviteCode> findAllByOrganizationIdOrderByCreatedAtDesc(@Param("organizationId") Long organizationId);

    @Query("""
            SELECT c FROM OrgInviteCode c
            JOIN FETCH c.organization o
            JOIN FETCH c.defaultRole r
            WHERE c.id = :id AND c.organization.id = :organizationId
            """)
    Optional<OrgInviteCode> findByIdAndOrganizationId(@Param("id") Long id, @Param("organizationId") Long organizationId);
}
