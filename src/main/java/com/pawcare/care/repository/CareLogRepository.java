package com.pawcare.care.repository;

import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTaskStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface CareLogRepository extends JpaRepository<CareLog, Long> {

        boolean existsByCareTaskIdAndOccurrenceDate(Long careTaskId, LocalDate occurrenceDate);

        @Query("""
                        SELECT cl FROM CareLog cl
                        JOIN FETCH cl.pet p
                        JOIN FETCH cl.performedBy pb
                        JOIN FETCH cl.careTask ct
                        WHERE cl.careTask.id = :taskId
                        ORDER BY cl.occurrenceDate DESC, cl.performedAt DESC
                        """)
        List<CareLog> findByCareTaskIdWithDetails(@Param("taskId") Long taskId);

        @Query("""
                        SELECT cl FROM CareLog cl
                        JOIN FETCH cl.pet p
                        JOIN FETCH cl.performedBy pb
                        JOIN FETCH cl.careTask ct
                        WHERE cl.household.id = :householdId
                          AND (:petId IS NULL OR p.id = :petId)
                          AND (:status IS NULL OR cl.status = :status)
                          AND (:fromDate IS NULL OR cl.occurrenceDate >= :fromDate)
                          AND (:toDate IS NULL OR cl.occurrenceDate <= :toDate)
                        ORDER BY cl.performedAt DESC, cl.id DESC
                        """)
        List<CareLog> searchLogs(
                        @Param("householdId") Long householdId,
                        @Param("petId") Long petId,
                        @Param("status") CareTaskStatus status,
                        @Param("fromDate") LocalDate fromDate,
                        @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT cl FROM CareLog cl
            JOIN FETCH cl.pet p
            JOIN FETCH cl.performedBy pb
            JOIN FETCH cl.careTask ct
            WHERE cl.household.id = :householdId
            ORDER BY cl.performedAt DESC, cl.id DESC
            """)
    List<CareLog> findRecentByHousehold(@Param("householdId") Long householdId, Pageable pageable);
}
