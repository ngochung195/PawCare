package com.pawcare.health.repository;

import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.Vaccination;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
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
                        @Param("status") HealthRecordStatus status);

    @Query("""
            SELECT v FROM Vaccination v
            JOIN FETCH v.pet p
            JOIN FETCH v.createdBy u
            WHERE v.household.id = :householdId
              AND v.status = com.pawcare.health.entity.HealthRecordStatus.ACTIVE
              AND v.nextDueDate IS NOT NULL
              AND v.nextDueDate <= :untilDate
            ORDER BY v.nextDueDate ASC
            """)
    List<Vaccination> findDueOrUpcomingByHousehold(
            @Param("householdId") Long householdId,
            @Param("untilDate") LocalDate untilDate,
            Pageable pageable
    );
}
