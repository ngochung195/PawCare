package com.pawcare.shift.repository;

import com.pawcare.shift.entity.ShiftAssignment;
import com.pawcare.shift.entity.ShiftAssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ShiftAssignmentRepository extends JpaRepository<ShiftAssignment, Long> {

    @Query("""
            SELECT sa FROM ShiftAssignment sa
            JOIN FETCH sa.shift s
            JOIN FETCH sa.employee e
            JOIN FETCH sa.createdBy u
            WHERE sa.id = :id
              AND sa.organization.id = :organizationId
            """)
    Optional<ShiftAssignment> findWithDetailsByIdAndOrganizationId(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId
    );

    @Query("""
            SELECT sa FROM ShiftAssignment sa
            JOIN FETCH sa.shift s
            JOIN FETCH sa.employee e
            JOIN FETCH sa.createdBy u
            WHERE sa.organization.id = :organizationId
              AND sa.workDate BETWEEN :fromDate AND :toDate
              AND (:employeeId IS NULL OR e.id = :employeeId)
            ORDER BY sa.workDate ASC, sa.startAt ASC, e.employeeCode ASC
            """)
    List<ShiftAssignment> findScheduleRange(
            @Param("organizationId") Long organizationId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("employeeId") Long employeeId
    );

    /**
     * Exact overlap check: existing.start_at < new.end_at AND existing.end_at > new.start_at
     * across active/blocking statuses (SCHEDULED, WORKING, COMPLETED).
     */
    @Query("""
            SELECT COUNT(sa) > 0 FROM ShiftAssignment sa
            WHERE sa.employee.id = :employeeId
              AND sa.status IN :blockingStatuses
              AND (:excludeId IS NULL OR sa.id <> :excludeId)
              AND sa.startAt < :newEndAt
              AND sa.endAt > :newStartAt
            """)
    boolean existsOverlappingShift(
            @Param("employeeId") Long employeeId,
            @Param("newStartAt") LocalDateTime newStartAt,
            @Param("newEndAt") LocalDateTime newEndAt,
            @Param("blockingStatuses") Collection<ShiftAssignmentStatus> blockingStatuses,
            @Param("excludeId") Long excludeId
    );

    /**
     * Checks whether an employee has an active working/scheduled shift covering [apptStart, apptEnd].
     * Automatically excludes OFF, ABSENT, and COMPLETED shifts.
     */
    @Query("""
            SELECT COUNT(sa) > 0 FROM ShiftAssignment sa
            WHERE sa.organization.id = :organizationId
              AND sa.employee.id = :employeeId
              AND sa.status IN :availableStatuses
              AND sa.startAt <= :apptStart
              AND sa.endAt >= :apptEnd
            """)
    boolean existsAvailableShiftCovering(
            @Param("organizationId") Long organizationId,
            @Param("employeeId") Long employeeId,
            @Param("apptStart") LocalDateTime apptStart,
            @Param("apptEnd") LocalDateTime apptEnd,
            @Param("availableStatuses") Collection<ShiftAssignmentStatus> availableStatuses
    );

    @Query("""
            SELECT sa FROM ShiftAssignment sa
            WHERE sa.organization.id = :organizationId
              AND sa.employee.id = :employeeId
              AND sa.status = com.pawcare.shift.entity.ShiftAssignmentStatus.SCHEDULED
              AND sa.startAt >= :fromTime
            """)
    List<ShiftAssignment> findFutureScheduledByEmployee(
            @Param("organizationId") Long organizationId,
            @Param("employeeId") Long employeeId,
            @Param("fromTime") LocalDateTime fromTime
    );
}
