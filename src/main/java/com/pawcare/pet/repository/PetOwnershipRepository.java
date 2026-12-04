package com.pawcare.pet.repository;

import com.pawcare.pet.entity.PetOwnership;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PetOwnershipRepository extends JpaRepository<PetOwnership, Long> {

    @Query("""
            SELECT po FROM PetOwnership po
            LEFT JOIN FETCH po.household h
            LEFT JOIN FETCH po.customer c
            LEFT JOIN FETCH po.organization o
            WHERE po.pet.id = :petId
              AND po.primary = true
              AND po.endAt IS NULL
            """)
    Optional<PetOwnership> findActivePrimaryByPetId(@Param("petId") Long petId);

    @Query("""
            SELECT po FROM PetOwnership po
            LEFT JOIN FETCH po.household h
            LEFT JOIN FETCH po.customer c
            LEFT JOIN FETCH po.organization o
            WHERE po.pet.id = :petId
              AND po.primary = true
              AND po.endAt IS NULL
            """)
    List<PetOwnership> findAllActivePrimaryByPetId(@Param("petId") Long petId);

    @Query("""
            SELECT po FROM PetOwnership po
            LEFT JOIN FETCH po.household h
            LEFT JOIN FETCH po.customer c
            LEFT JOIN FETCH po.organization o
            WHERE po.pet.id = :petId
            ORDER BY CASE WHEN po.endAt IS NULL THEN 0 ELSE 1 END,
                     po.startAt DESC, po.id DESC
            """)
    List<PetOwnership> findHistoryByPetId(@Param("petId") Long petId);

    long countByPetIdAndPrimaryTrueAndEndAtIsNull(Long petId);
}
