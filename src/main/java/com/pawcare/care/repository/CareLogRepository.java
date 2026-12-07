package com.pawcare.care.repository;

import com.pawcare.care.entity.CareLog;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface CareLogRepository extends JpaRepository<CareLog, Long> {

        boolean existsByCareTaskIdAndOccurrenceDate(Long careTaskId, LocalDate occurrenceDate);

        @Query("""
                        SELECT cl FROM CareLog cl
                        JOIN FETCH cl.household h
                        JOIN FETCH cl.pet p
                        JOIN FETCH cl.performedBy pb
                        LEFT JOIN FETCH cl.careTask ct
                        WHERE cl.id = :logId
                          AND h.id = :householdId
                        """)
        Optional<CareLog> findByIdAndHouseholdIdWithDetails(
                        @Param("logId") Long logId,
                        @Param("householdId") Long householdId);

        @Query("""
                        SELECT cl FROM CareLog cl
                        JOIN FETCH cl.pet p
                        JOIN FETCH cl.performedBy pb
                        LEFT JOIN FETCH cl.careTask ct
                        WHERE cl.careTask.id = :taskId
                        ORDER BY cl.occurrenceDate DESC, cl.performedAt DESC
                        """)
        List<CareLog> findByCareTaskIdWithDetails(@Param("taskId") Long taskId);

        @Query("""
                        SELECT cl FROM CareLog cl
                        JOIN FETCH cl.pet p
                        JOIN FETCH cl.performedBy pb
                        LEFT JOIN FETCH cl.careTask ct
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
                        LEFT JOIN FETCH cl.careTask ct
                        WHERE cl.household.id = :householdId
                          AND (:petId IS NULL OR p.id = :petId)
                          AND (:status IS NULL OR cl.status = :status)
                          AND (:performedById IS NULL OR pb.id = :performedById)
                          AND (:fromDate IS NULL OR cl.occurrenceDate >= :fromDate)
                          AND (:toDate IS NULL OR cl.occurrenceDate <= :toDate)
                          AND (
                                :keyword IS NULL
                                OR LOWER(cl.taskTitleSnapshot) LIKE LOWER(CONCAT('%', :keyword, '%'))
                                OR LOWER(COALESCE(cl.itemsSummarySnapshot, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                                OR LOWER(COALESCE(cl.notes, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                                OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                              )
                          AND (
                                :onlyWithPhotos = false
                                OR EXISTS (
                                    SELECT 1 FROM CareTaskPhoto ctp
                                    WHERE ctp.careLog.id = cl.id
                                )
                              )
                        ORDER BY cl.occurrenceDate DESC, cl.performedAt DESC, cl.id DESC
                        """)
        List<CareLog> searchJournalLogs(
                        @Param("householdId") Long householdId,
                        @Param("petId") Long petId,
                        @Param("status") CareTaskStatus status,
                        @Param("performedById") Long performedById,
                        @Param("fromDate") LocalDate fromDate,
                        @Param("toDate") LocalDate toDate,
                        @Param("keyword") String keyword,
                        @Param("onlyWithPhotos") boolean onlyWithPhotos);

    @Query(
            value = """
                    SELECT cl FROM CareLog cl
                    JOIN FETCH cl.pet p
                    JOIN FETCH cl.performedBy pb
                    LEFT JOIN FETCH cl.careTask ct
                    WHERE cl.household.id = :householdId
                      AND (:petId IS NULL OR p.id = :petId)
                      AND (:status IS NULL OR cl.status = :status)
                      AND (:taskType IS NULL OR cl.taskTypeSnapshot = :taskType)
                      AND (:performedById IS NULL OR pb.id = :performedById)
                      AND (:fromDate IS NULL OR cl.occurrenceDate >= :fromDate)
                      AND (:toDate IS NULL OR cl.occurrenceDate <= :toDate)
                      AND (
                            :keyword IS NULL
                            OR LOWER(cl.taskTitleSnapshot) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(COALESCE(cl.itemsSummarySnapshot, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(COALESCE(cl.notes, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                          )
                      AND (
                            :onlyWithPhotos = false
                            OR EXISTS (
                                SELECT 1 FROM CareTaskPhoto ctp
                                WHERE ctp.careLog.id = cl.id
                            )
                          )
                    ORDER BY cl.occurrenceDate DESC, cl.performedAt DESC, cl.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(cl) FROM CareLog cl
                    JOIN cl.pet p
                    JOIN cl.performedBy pb
                    WHERE cl.household.id = :householdId
                      AND (:petId IS NULL OR p.id = :petId)
                      AND (:status IS NULL OR cl.status = :status)
                      AND (:taskType IS NULL OR cl.taskTypeSnapshot = :taskType)
                      AND (:performedById IS NULL OR pb.id = :performedById)
                      AND (:fromDate IS NULL OR cl.occurrenceDate >= :fromDate)
                      AND (:toDate IS NULL OR cl.occurrenceDate <= :toDate)
                      AND (
                            :keyword IS NULL
                            OR LOWER(cl.taskTitleSnapshot) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(COALESCE(cl.itemsSummarySnapshot, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(COALESCE(cl.notes, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                            OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                          )
                      AND (
                            :onlyWithPhotos = false
                            OR EXISTS (
                                SELECT 1 FROM CareTaskPhoto ctp
                                WHERE ctp.careLog.id = cl.id
                            )
                          )
                    """
    )
    Page<CareLog> searchJournalLogsPage(
            @Param("householdId") Long householdId,
            @Param("petId") Long petId,
            @Param("status") CareTaskStatus status,
            @Param("taskType") CareTaskType taskType,
            @Param("performedById") Long performedById,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("keyword") String keyword,
            @Param("onlyWithPhotos") boolean onlyWithPhotos,
            Pageable pageable
    );

    long countByHouseholdId(Long householdId);

    @Query("""
            SELECT cl FROM CareLog cl
            JOIN FETCH cl.pet p
            JOIN FETCH cl.performedBy pb
            LEFT JOIN FETCH cl.careTask ct
            WHERE cl.household.id = :householdId
            ORDER BY cl.performedAt DESC, cl.id DESC
            """)
    List<CareLog> findRecentByHousehold(@Param("householdId") Long householdId, Pageable pageable);
}
