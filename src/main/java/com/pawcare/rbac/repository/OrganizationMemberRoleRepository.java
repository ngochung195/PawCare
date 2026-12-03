package com.pawcare.rbac.repository;

import com.pawcare.rbac.entity.OrganizationMemberRoleAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Set;

public interface OrganizationMemberRoleRepository extends JpaRepository<OrganizationMemberRoleAssignment, Long> {

    boolean existsByMemberIdAndRoleId(Long memberId, Long roleId);

    @Query("""
            SELECT omr FROM OrganizationMemberRoleAssignment omr
            JOIN FETCH omr.role r
            WHERE omr.member.id = :memberId
            ORDER BY r.name ASC
            """)
    List<OrganizationMemberRoleAssignment> findByMemberIdWithRole(@Param("memberId") Long memberId);

    @Query("""
            SELECT DISTINCT p.code
            FROM OrganizationMemberRoleAssignment omr
            JOIN omr.role r
            JOIN r.permissions p
            WHERE omr.member.id = :memberId
              AND r.status = com.pawcare.rbac.entity.RoleStatus.ACTIVE
              AND r.scope = com.pawcare.rbac.entity.RoleScope.ORGANIZATION
              AND p.scope = com.pawcare.rbac.entity.RoleScope.ORGANIZATION
            """)
    Set<String> findEffectivePermissionCodesByMemberId(@Param("memberId") Long memberId);

    long countByRoleId(Long roleId);
}
