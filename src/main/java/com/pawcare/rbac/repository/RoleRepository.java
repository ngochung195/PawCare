package com.pawcare.rbac.repository;

import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.rbac.entity.Role;
import com.pawcare.rbac.entity.RoleScope;
import com.pawcare.rbac.entity.RoleStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {

    Optional<Role> findByCodeIgnoreCaseAndOrganizationIsNullAndScope(String code, RoleScope scope);

    boolean existsByCodeIgnoreCaseAndOrganizationIsNullAndScope(String code, RoleScope scope);

    boolean existsByCodeIgnoreCaseAndOrganizationIdAndScope(String code, Long organizationId, RoleScope scope);

    @Query("""
            SELECT r FROM Role r
            LEFT JOIN FETCH r.permissions
            WHERE r.id = :id
            """)
    Optional<Role> findByIdWithPermissions(@Param("id") Long id);

    @Query("""
            SELECT r FROM Role r
            WHERE r.scope = com.pawcare.rbac.entity.RoleScope.ORGANIZATION
              AND r.status = :status
              AND (
                    (r.organization IS NULL AND (r.orgType IS NULL OR r.orgType = :orgType))
                    OR r.organization.id = :organizationId
                  )
            ORDER BY r.systemProtected DESC, r.name ASC
            """)
    List<Role> findAvailableRolesForOrganization(
            @Param("organizationId") Long organizationId,
            @Param("orgType") OrganizationType orgType,
            @Param("status") RoleStatus status
    );
}
