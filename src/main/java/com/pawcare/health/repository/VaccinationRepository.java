package com.pawcare.health.repository;

import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.Vaccination;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface VaccinationRepository extends JpaRepository<Vaccination, Long> {

    @Query("""
            SELECT v FROM Vaccination v
            JOIN FETCH v.pet p
            JOIN FETCH v.household h
            JOIN FETCH v.createdBy u
            WHERE v.id = :id
            """)
    Optional<Vaccination> findByIdWithDetails(@Param("id") Long id);

    @Query("""
            SELECT v FROM Vaccination v
            JOIN FETCH v.createdBy u
            WHERE v.pet.id = :petId AND v.status = :status
            ORDER BY v.vaccinatedDate DESC, v.createdAt DESC
            """)
    List<Vaccination> findByPetIdAndStatusWithCreator(
            @Param("petId") Long petId,
            @Param("status") HealthRecordStatus status
    );
}
