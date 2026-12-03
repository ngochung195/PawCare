package com.pawcare.rbac.repository;

import com.pawcare.rbac.entity.Permission;
import com.pawcare.rbac.entity.PermissionModuleGroup;
import com.pawcare.rbac.entity.RoleScope;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PermissionRepository extends JpaRepository<Permission, Long> {

    Optional<Permission> findByCodeIgnoreCase(String code);

    List<Permission> findByCodeIn(Collection<String> codes);

    List<Permission> findByScopeOrderByModuleGroupAscCodeAsc(RoleScope scope);

    List<Permission> findByModuleGroupOrderByCodeAsc(PermissionModuleGroup moduleGroup);
}
