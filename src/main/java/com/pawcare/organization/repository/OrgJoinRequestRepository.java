package com.pawcare.organization.repository;

import com.pawcare.organization.entity.JoinRequestStatus;
import com.pawcare.organization.entity.OrgJoinRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrgJoinRequestRepository extends JpaRepository<OrgJoinRequest, Long> {

    boolean existsByOrganizationIdAndUserIdAndStatus(Long organizationId, Long userId, JoinRequestStatus status);

    long countByOrganizationIdAndStatus(Long organizationId, JoinRequestStatus status);

    @Query("""
            SELECT r.inviteCode.id FROM OrgJoinRequest r
            WHERE r.id = :id AND r.organization.id = :organizationId
            """)
    Optional<Long> findInviteCodeIdByIdAndOrganizationId(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId
    );

    @Query("""
            SELECT r FROM OrgJoinRequest r
            JOIN FETCH r.organization o
            JOIN FETCH r.inviteCode ic
            JOIN FETCH ic.defaultRole dr
            JOIN FETCH r.user u
            LEFT JOIN FETCH r.reviewedBy rb
            WHERE r.organization.id = :organizationId
            ORDER BY CASE WHEN r.status = com.pawcare.organization.entity.JoinRequestStatus.PENDING THEN 0 ELSE 1 END,
                     r.createdAt DESC, r.id DESC
            """)
    List<OrgJoinRequest> findAllByOrganizationIdWithDetails(@Param("organizationId") Long organizationId);

    @Query("""
            SELECT r FROM OrgJoinRequest r
            JOIN FETCH r.organization o
            JOIN FETCH r.inviteCode ic
            JOIN FETCH ic.defaultRole dr
            JOIN FETCH r.user u
            LEFT JOIN FETCH r.reviewedBy rb
            WHERE r.user.id = :userId
            ORDER BY r.createdAt DESC, r.id DESC
            """)
    List<OrgJoinRequest> findAllByUserIdWithDetails(@Param("userId") Long userId);

    @Query("""
            SELECT r FROM OrgJoinRequest r
            JOIN FETCH r.organization o
            JOIN FETCH r.inviteCode ic
            JOIN FETCH ic.defaultRole dr
            JOIN FETCH r.user u
            LEFT JOIN FETCH r.reviewedBy rb
            WHERE r.id = :id AND r.organization.id = :organizationId
            """)
    Optional<OrgJoinRequest> findWithDetailsByIdAndOrganizationId(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId
    );

    @Query("""
            SELECT r FROM OrgJoinRequest r
            JOIN FETCH r.organization o
            JOIN FETCH r.inviteCode ic
            JOIN FETCH ic.defaultRole dr
            JOIN FETCH r.user u
            LEFT JOIN FETCH r.reviewedBy rb
            WHERE r.id = :id AND r.user.id = :userId
            """)
    Optional<OrgJoinRequest> findWithDetailsByIdAndUserId(
            @Param("id") Long id,
            @Param("userId") Long userId
    );
}
