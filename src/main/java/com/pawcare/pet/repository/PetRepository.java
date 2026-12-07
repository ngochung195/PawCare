package com.pawcare.pet.repository;

import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PetRepository extends JpaRepository<Pet, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Pet p WHERE p.id = :id")
    Optional<Pet> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT p FROM Pet p
            LEFT JOIN FETCH p.household h
            LEFT JOIN FETCH p.organization o
            LEFT JOIN FETCH p.customer c
            WHERE p.id = :id
            """)
    Optional<Pet> findByIdWithAdminDetails(@Param("id") Long id);

    @Query("""
            SELECT p FROM Pet p
            JOIN FETCH p.household h
            WHERE p.id = :id
            """)
    Optional<Pet> findByIdWithHousehold(@Param("id") Long id);

    @Query(
            value = """
                    SELECT p FROM Pet p
                    LEFT JOIN FETCH p.household h
                    LEFT JOIN FETCH p.organization o
                    WHERE (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
                      AND (:species IS NULL OR p.species = :species)
                      AND (:householdId IS NULL OR h.id = :householdId)
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM Pet p
                    LEFT JOIN p.household h
                    WHERE (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
                      AND (:species IS NULL OR p.species = :species)
                      AND (:householdId IS NULL OR h.id = :householdId)
                    """
    )
    Page<Pet> searchAdminPets(
            @Param("keyword") String keyword,
            @Param("species") PetSpecies species,
            @Param("householdId") Long householdId,
            Pageable pageable
    );

    @Query("""
            SELECT p FROM Pet p
            WHERE p.household.id = :householdId
              AND p.status = :status
              AND (:species IS NULL OR p.species = :species)
              AND (
                    :keyword IS NULL
                    OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(p.breed, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(p.coatColor, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  )
            ORDER BY p.createdAt DESC
            """)
    List<Pet> searchPets(
            @Param("householdId") Long householdId,
            @Param("status") PetStatus status,
            @Param("species") PetSpecies species,
            @Param("keyword") String keyword
    );

    long countByHouseholdIdAndStatus(Long householdId, PetStatus status);

    long countByHouseholdIdIn(Collection<Long> householdIds);

    List<Pet> findByHouseholdIdOrderByIdAsc(Long householdId);

    @Query("""
            SELECT p.household.id AS householdId, COUNT(p) AS totalCount
            FROM Pet p
            WHERE p.household.id IN :householdIds
            GROUP BY p.household.id
            """)
    List<HouseholdPetCountProjection> countByHouseholdIds(
            @Param("householdIds") Collection<Long> householdIds
    );

    long countByStatus(PetStatus status);

    long countByOrganizationId(Long organizationId);

    List<Pet> findByOrganizationIdOrderByIdAsc(Long organizationId);

    @Query("""
            SELECT p.species AS species, COUNT(p) AS petCount
            FROM Pet p
            GROUP BY p.species
            ORDER BY COUNT(p) DESC
            """)
    List<SpeciesCountProjection> countGroupedBySpecies();

    @Query("""
            SELECT p FROM Pet p
            JOIN FETCH p.household h
            ORDER BY p.createdAt DESC, p.id DESC
            """)
    List<Pet> findRecentWithHousehold(Pageable pageable);

    @Query("""
            SELECT p FROM Pet p
            WHERE p.organization.id = :organizationId
              AND p.customer.id = :customerId
            ORDER BY p.createdAt DESC, p.id DESC
            """)
    List<Pet> findByOrganizationIdAndCustomerId(
            @Param("organizationId") Long organizationId,
            @Param("customerId") Long customerId
    );

    Optional<Pet> findByIdAndOrganizationIdAndCustomerId(Long id, Long organizationId, Long customerId);

    @Query("""
            SELECT p.customer.id AS customerId, COUNT(p) AS totalCount
            FROM Pet p
            WHERE p.organization.id = :organizationId
              AND p.customer.id IN :customerIds
            GROUP BY p.customer.id
            """)
    List<CustomerPetCountProjection> countByOrganizationIdAndCustomerIds(
            @Param("organizationId") Long organizationId,
            @Param("customerIds") Collection<Long> customerIds
    );

    long countByOrganizationIdAndCustomerIsNotNull(Long organizationId);

    @Query("""
            SELECT p.species AS species, COUNT(p) AS petCount
            FROM Pet p
            WHERE p.organization.id = :organizationId
              AND p.customer IS NOT NULL
            GROUP BY p.species
            ORDER BY COUNT(p) DESC
            """)
    List<SpeciesCountProjection> countShopPetsGroupedBySpecies(@Param("organizationId") Long organizationId);

    interface SpeciesCountProjection {
        PetSpecies getSpecies();
        long getPetCount();
    }

    interface HouseholdPetCountProjection {
        Long getHouseholdId();
        long getTotalCount();
    }

    interface CustomerPetCountProjection {
        Long getCustomerId();
        long getTotalCount();
    }
}
