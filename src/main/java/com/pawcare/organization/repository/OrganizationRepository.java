package com.pawcare.organization.repository;

import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrganizationRepository extends JpaRepository<Organization, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Organization o WHERE o.id = :id")
    Optional<Organization> findByIdForUpdate(@Param("id") Long id);

    Optional<Organization> findByCodeIgnoreCase(String code);

    boolean existsByCodeIgnoreCase(String code);

    @Query("""
            SELECT CASE WHEN COUNT(o) > 0 THEN true ELSE false END
            FROM Organization o
            WHERE o.owner.id = :ownerId
              AND o.type = :type
              AND LOWER(o.name) = LOWER(:normalizedName)
              AND o.status <> com.pawcare.organization.entity.OrganizationStatus.ARCHIVED
            """)
    boolean existsActiveDuplicateForOwner(
            @Param("ownerId") Long ownerId,
            @Param("type") OrganizationType type,
            @Param("normalizedName") String normalizedName
    );

    @Query("""
            SELECT CASE WHEN COUNT(o) > 0 THEN true ELSE false END
            FROM Organization o
            WHERE o.owner.id = :ownerId
              AND o.type = :type
              AND LOWER(o.name) = LOWER(:normalizedName)
              AND o.status <> com.pawcare.organization.entity.OrganizationStatus.ARCHIVED
              AND o.id <> :excludeId
            """)
    boolean existsActiveDuplicateForOwnerExcludingId(
            @Param("ownerId") Long ownerId,
            @Param("type") OrganizationType type,
            @Param("normalizedName") String normalizedName,
            @Param("excludeId") Long excludeId
    );

    List<Organization> findByOwnerIdOrderByIdAsc(Long ownerId);

    long countByType(OrganizationType type);

    long countByStatus(OrganizationStatus status);
}
