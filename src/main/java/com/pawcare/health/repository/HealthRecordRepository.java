package com.pawcare.health.repository;

import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.HealthRecordType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HealthRecordRepository extends JpaRepository<HealthRecord, Long> {

        @Query("""
                        SELECT hr FROM HealthRecord hr
                        JOIN FETCH hr.pet p
                        JOIN FETCH hr.household h
                        JOIN FETCH hr.createdBy u
                        WHERE hr.id = :id
                        """)
        Optional<HealthRecord> findByIdWithDetails(@Param("id") Long id);

        @Query("""
                        SELECT hr FROM HealthRecord hr
                        JOIN FETCH hr.createdBy u
                        WHERE hr.pet.id = :petId
                          AND hr.status = :status
                          AND (:recordType IS NULL OR hr.recordType = :recordType)
                          AND (:fromDate IS NULL OR hr.visitDate >= :fromDate)
                          AND (:toDate IS NULL OR hr.visitDate <= :toDate)
                          AND (
                                :keyword IS NULL
                                OR LOWER(hr.title) LIKE LOWER(CONCAT('%', :keyword, '%'))
                                OR LOWER(hr.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
                                OR LOWER(COALESCE(hr.sourceName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                              )
                        ORDER BY hr.visitDate DESC, hr.recordedAt DESC
                        """)
        List<HealthRecord> searchRecords(
                        @Param("petId") Long petId,
                        @Param("status") HealthRecordStatus status,
                        @Param("recordType") HealthRecordType recordType,
                        @Param("fromDate") LocalDate fromDate,
                        @Param("toDate") LocalDate toDate,
                        @Param("keyword") String keyword);

        @Query("""
                        SELECT hr FROM HealthRecord hr
                        JOIN FETCH hr.createdBy u
                        WHERE hr.pet.id = :petId AND hr.status = :status
                        ORDER BY hr.visitDate DESC, hr.recordedAt DESC
                        """)
        List<HealthRecord> findByPetIdAndStatusWithCreator(
                        @Param("petId") Long petId,
                        @Param("status") HealthRecordStatus status);

    @Query("""
            SELECT hr FROM HealthRecord hr
            JOIN FETCH hr.pet p
            JOIN FETCH hr.createdBy u
            WHERE hr.household.id = :householdId
              AND hr.status = com.pawcare.health.entity.HealthRecordStatus.ACTIVE
            ORDER BY hr.visitDate DESC, hr.recordedAt DESC
            """)
    List<HealthRecord> findRecentActiveByHousehold(
            @Param("householdId") Long householdId,
            Pageable pageable
    );
    long countByHouseholdId(Long householdId);
}
