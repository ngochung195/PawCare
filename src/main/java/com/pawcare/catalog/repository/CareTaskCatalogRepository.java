package com.pawcare.catalog.repository;

import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogItemStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CareTaskCatalogRepository extends JpaRepository<CareTaskCatalog, Long> {

    @Query("""
            SELECT c FROM CareTaskCatalog c
            LEFT JOIN FETCH c.parentCatalog p
            WHERE (
                    (:scope = 'ALL' AND (c.organization IS NULL OR c.organization.id = :organizationId))
                    OR (:scope = 'SYSTEM' AND c.organization IS NULL)
                    OR (:scope = 'ORGANIZATION' AND c.organization.id = :organizationId)
                  )
              AND c.audienceScope IN (
                    com.pawcare.catalog.entity.CatalogAudienceScope.PET_SHOP,
                    com.pawcare.catalog.entity.CatalogAudienceScope.BOTH
                  )
              AND (:status IS NULL OR c.status = :status)
              AND (
                    :keyword IS NULL
                    OR LOWER(c.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(c.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(c.description, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  )
            ORDER BY CASE WHEN c.organization IS NULL THEN 0 ELSE 1 END,
                     c.code ASC,
                     c.id ASC
            """)
    List<CareTaskCatalog> searchForOrganization(
            @Param("organizationId") Long organizationId,
            @Param("scope") String scope,
            @Param("status") CatalogItemStatus status,
            @Param("keyword") String keyword
    );

    @Query("""
            SELECT c FROM CareTaskCatalog c
            LEFT JOIN FETCH c.parentCatalog p
            WHERE c.id = :id
              AND (c.organization IS NULL OR c.organization.id = :organizationId)
              AND c.audienceScope IN (
                    com.pawcare.catalog.entity.CatalogAudienceScope.PET_SHOP,
                    com.pawcare.catalog.entity.CatalogAudienceScope.BOTH
                  )
            """)
    Optional<CareTaskCatalog> findVisibleByIdForOrganization(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId
    );

    @Query("""
            SELECT c FROM CareTaskCatalog c
            LEFT JOIN FETCH c.parentCatalog p
            WHERE c.id = :id
              AND c.organization.id = :organizationId
            """)
    Optional<CareTaskCatalog> findOwnedByIdAndOrganizationId(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId
    );

    @Query("""
            SELECT c FROM CareTaskCatalog c
            WHERE c.id = :id
              AND c.organization IS NULL
            """)
    Optional<CareTaskCatalog> findSystemCatalogById(@Param("id") Long id);

    boolean existsByOrganizationIdAndCodeIgnoreCase(Long organizationId, String code);

    boolean existsByOrganizationIdAndCodeIgnoreCaseAndIdNot(Long organizationId, String code, Long id);

    boolean existsByOrganizationIsNullAndCodeIgnoreCase(String code);

    boolean existsByOrganizationIsNullAndCodeIgnoreCaseAndIdNot(String code, Long id);

    boolean existsByParentCatalogId(Long parentCatalogId);

    boolean existsByOrganizationIdAndParentCatalogId(Long organizationId, Long parentCatalogId);

    @Query("""
            SELECT c FROM CareTaskCatalog c
            WHERE c.organization IS NULL
              AND c.status = com.pawcare.catalog.entity.CatalogItemStatus.ACTIVE
              AND c.audienceScope IN (
                    com.pawcare.catalog.entity.CatalogAudienceScope.HOUSEHOLD,
                    com.pawcare.catalog.entity.CatalogAudienceScope.BOTH
                  )
            ORDER BY CASE WHEN c.audienceScope = com.pawcare.catalog.entity.CatalogAudienceScope.HOUSEHOLD THEN 0 ELSE 1 END,
                     c.code ASC,
                     c.id ASC
            """)
    List<CareTaskCatalog> findActiveHouseholdCatalogs();

    @Query("""
            SELECT c FROM CareTaskCatalog c
            WHERE c.organization IS NULL
              AND (:audienceScope IS NULL OR c.audienceScope = :audienceScope)
              AND (:status IS NULL OR c.status = :status)
              AND (
                    :keyword IS NULL
                    OR LOWER(c.code) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(c.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(c.description, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  )
            ORDER BY c.id ASC
            """)
    List<CareTaskCatalog> searchSystemCatalogs(
            @Param("audienceScope") com.pawcare.catalog.entity.CatalogAudienceScope audienceScope,
            @Param("status") CatalogItemStatus status,
            @Param("keyword") String keyword
    );
}
