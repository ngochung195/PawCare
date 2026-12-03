package com.pawcare.organization.repository;

import com.pawcare.organization.entity.MembershipStatus;
import com.pawcare.organization.entity.OrganizationMember;
import com.pawcare.organization.entity.OrganizationMemberRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, Long> {

    Optional<OrganizationMember> findByOrganizationIdAndUserId(Long organizationId, Long userId);

    boolean existsByOrganizationIdAndUserIdAndStatus(Long organizationId, Long userId, MembershipStatus status);

    @Query("""
            SELECT om FROM OrganizationMember om
            JOIN FETCH om.organization o
            JOIN FETCH om.user u
            WHERE o.id = :organizationId AND u.id = :userId
            """)
    Optional<OrganizationMember> findWithDetailsByOrganizationIdAndUserId(
            @Param("organizationId") Long organizationId,
            @Param("userId") Long userId
    );

    @Query("""
            SELECT om FROM OrganizationMember om
            JOIN FETCH om.user u
            WHERE om.organization.id = :organizationId
              AND om.status = :status
            ORDER BY CASE WHEN om.memberRole = com.pawcare.organization.entity.OrganizationMemberRole.OWNER THEN 0 ELSE 1 END,
                     om.joinedAt ASC,
                     om.id ASC
            """)
    List<OrganizationMember> findMembersByOrganizationAndStatus(
            @Param("organizationId") Long organizationId,
            @Param("status") MembershipStatus status
    );

    @Query("""
            SELECT om FROM OrganizationMember om
            JOIN FETCH om.organization o
            WHERE om.user.id = :userId
              AND om.status = :status
              AND o.status <> com.pawcare.organization.entity.OrganizationStatus.ARCHIVED
            ORDER BY om.joinedAt DESC, om.id DESC
            """)
    List<OrganizationMember> findUserOrganizationsByStatus(
            @Param("userId") Long userId,
            @Param("status") MembershipStatus status
    );

    @Query("""
            SELECT om FROM OrganizationMember om
            JOIN FETCH om.organization o
            WHERE om.user.id = :userId
              AND om.status = com.pawcare.organization.entity.MembershipStatus.ACTIVE
              AND o.status = com.pawcare.organization.entity.OrganizationStatus.ACTIVE
            ORDER BY om.joinedAt DESC, om.id DESC
            """)
    List<OrganizationMember> findActiveMembershipsInActiveOrganizations(@Param("userId") Long userId);

    long countByOrganizationIdAndMemberRoleAndStatus(
            Long organizationId,
            OrganizationMemberRole memberRole,
            MembershipStatus status
    );

    long countByOrganizationIdAndStatus(Long organizationId, MembershipStatus status);
}
