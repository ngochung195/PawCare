package com.pawcare.care.repository;

import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface CareTaskRepository extends JpaRepository<CareTask, Long> {

    @Query("""
            SELECT ct FROM CareTask ct
            JOIN FETCH ct.household h
            JOIN FETCH ct.pet p
            JOIN FETCH ct.createdBy cb
            LEFT JOIN FETCH ct.assignedTo at
            WHERE ct.id = :id
            """)
    Optional<CareTask> findByIdWithDetails(@Param("id") Long id);

    @Query("""
            SELECT ct FROM CareTask ct
            JOIN FETCH ct.pet p
            JOIN FETCH ct.createdBy cb
            LEFT JOIN FETCH ct.assignedTo at
            WHERE ct.household.id = :householdId
              AND (:petId IS NULL OR p.id = :petId)
              AND (:status IS NULL OR ct.status = :status)
              AND (:taskType IS NULL OR ct.taskType = :taskType)
              AND (:assignedToId IS NULL OR at.id = :assignedToId)
            ORDER BY CASE WHEN ct.status = com.pawcare.care.entity.CareTaskStatus.PENDING THEN 0 ELSE 1 END,
                     ct.nextOccurrenceDate ASC,
                     ct.scheduledTime ASC,
                     ct.id DESC
            """)
    List<CareTask> searchTasks(
            @Param("householdId") Long householdId,
            @Param("petId") Long petId,
            @Param("status") CareTaskStatus status,
            @Param("taskType") CareTaskType taskType,
            @Param("assignedToId") Long assignedToId
    );

    @Query("""
            SELECT ct FROM CareTask ct
            JOIN FETCH ct.pet p
            JOIN FETCH ct.createdBy cb
            LEFT JOIN FETCH ct.assignedTo at
            WHERE ct.household.id = :householdId
              AND ct.status = com.pawcare.care.entity.CareTaskStatus.PENDING
              AND ct.nextOccurrenceDate IS NOT NULL
              AND ct.nextOccurrenceDate <= :rangeEnd
              AND (:petId IS NULL OR p.id = :petId)
            ORDER BY ct.nextOccurrenceDate ASC, ct.scheduledTime ASC
            """)
    List<CareTask> findPendingTasksUpToDate(
            @Param("householdId") Long householdId,
            @Param("rangeEnd") LocalDate rangeEnd,
            @Param("petId") Long petId
    );
    @Query("""
            SELECT ct FROM CareTask ct
            JOIN FETCH ct.pet p
            JOIN FETCH ct.assignedTo at
            WHERE ct.household.id = :householdId
              AND ct.status = com.pawcare.care.entity.CareTaskStatus.PENDING
              AND ct.assignedTo IS NOT NULL
              AND (:assignedToUserId IS NULL OR at.id = :assignedToUserId)
              AND ct.nextOccurrenceDate IS NOT NULL
              AND ct.nextOccurrenceDate <= :rangeEnd
              AND (ct.endDate IS NULL OR ct.endDate >= :rangeStart)
              AND (:excludeTaskId IS NULL OR ct.id <> :excludeTaskId)
            ORDER BY ct.nextOccurrenceDate ASC, ct.scheduledTime ASC, ct.id ASC
            """)
    List<CareTask> findPendingAssignedTasksForAvailability(
            @Param("householdId") Long householdId,
            @Param("assignedToUserId") Long assignedToUserId,
            @Param("rangeStart") LocalDate rangeStart,
            @Param("rangeEnd") LocalDate rangeEnd,
            @Param("excludeTaskId") Long excludeTaskId
    );

    @Query("""
            SELECT ct FROM CareTask ct
            JOIN FETCH ct.pet p
            WHERE ct.household.id = :householdId
              AND ct.status = com.pawcare.care.entity.CareTaskStatus.PENDING
              AND ct.assignedTo.id = :assignedToUserId
              AND ct.nextOccurrenceDate IS NOT NULL
              AND (:excludeTaskId IS NULL OR ct.id <> :excludeTaskId)
            ORDER BY ct.nextOccurrenceDate ASC, ct.scheduledTime ASC, ct.id ASC
            """)
    List<CareTask> findPendingAssignedTasksForConflictCheck(
            @Param("householdId") Long householdId,
            @Param("assignedToUserId") Long assignedToUserId,
            @Param("excludeTaskId") Long excludeTaskId
    );

    long countByHouseholdId(Long householdId);
}
