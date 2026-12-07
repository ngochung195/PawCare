package com.pawcare.care.repository;

import com.pawcare.care.entity.CareTaskStep;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CareTaskStepRepository extends JpaRepository<CareTaskStep, Long> {

    @Query("""
            SELECT s FROM CareTaskStep s
            LEFT JOIN FETCH s.performedBy pb
            WHERE s.careTask.id = :careTaskId
              AND s.occurrenceDate = :occurrenceDate
            ORDER BY s.stepOrder ASC, s.id ASC
            """)
    List<CareTaskStep> findByTaskAndOccurrenceDate(
            @Param("careTaskId") Long careTaskId,
            @Param("occurrenceDate") LocalDate occurrenceDate
    );

    @Query("""
            SELECT s FROM CareTaskStep s
            LEFT JOIN FETCH s.performedBy pb
            WHERE s.careLog.id IN :careLogIds
            ORDER BY s.careLog.id ASC, s.stepOrder ASC, s.id ASC
            """)
    List<CareTaskStep> findByCareLogIdIn(@Param("careLogIds") Collection<Long> careLogIds);

    @Query("""
            SELECT s FROM CareTaskStep s
            JOIN FETCH s.careTask ct
            JOIN FETCH s.household h
            LEFT JOIN FETCH s.performedBy pb
            WHERE s.id = :stepId
              AND h.id = :householdId
            """)
    Optional<CareTaskStep> findByIdAndHouseholdId(
            @Param("stepId") Long stepId,
            @Param("householdId") Long householdId
    );

    @Query("""
            SELECT s.careLog.id AS careLogId,
                   COUNT(s) AS totalCount,
                   SUM(CASE WHEN s.status = com.pawcare.care.entity.CareTaskStepStatus.COMPLETED THEN 1 ELSE 0 END) AS completedCount,
                   SUM(CASE WHEN s.status = com.pawcare.care.entity.CareTaskStepStatus.SKIPPED THEN 1 ELSE 0 END) AS skippedCount
            FROM CareTaskStep s
            WHERE s.careLog.id IN :careLogIds
            GROUP BY s.careLog.id
            """)
    List<CareLogStepCountProjection> countStepStatsByCareLogIds(@Param("careLogIds") Collection<Long> careLogIds);

    interface CareLogStepCountProjection {
        Long getCareLogId();
        long getTotalCount();
        long getCompletedCount();
        long getSkippedCount();
    }

    boolean existsByCareTaskIdAndOccurrenceDate(Long careTaskId, LocalDate occurrenceDate);

    List<CareTaskStep> findByCareTaskId(Long careTaskId);

    void deleteByCareTaskIdAndOccurrenceDateAndCareLogIsNull(Long careTaskId, LocalDate occurrenceDate);
}
