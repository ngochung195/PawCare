package com.pawcare.pet.repository;

import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PetRepository extends JpaRepository<Pet, Long> {

    @Query("""
            SELECT p FROM Pet p
            JOIN FETCH p.household h
            WHERE p.id = :id
            """)
    Optional<Pet> findByIdWithHousehold(@Param("id") Long id);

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

    interface SpeciesCountProjection {
        PetSpecies getSpecies();
        long getPetCount();
    }

    interface HouseholdPetCountProjection {
        Long getHouseholdId();
        long getTotalCount();
    }
}
