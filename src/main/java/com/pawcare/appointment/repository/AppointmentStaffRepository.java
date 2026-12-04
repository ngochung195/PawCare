package com.pawcare.appointment.repository;

import com.pawcare.appointment.entity.AppointmentStaff;
import com.pawcare.appointment.entity.AppointmentStaffStatus;
import com.pawcare.appointment.entity.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AppointmentStaffRepository extends JpaRepository<AppointmentStaff, Long> {

    @Query("""
            SELECT ast FROM AppointmentStaff ast
            JOIN FETCH ast.employee e
            JOIN FETCH ast.assignedBy u
            WHERE ast.appointment.id = :appointmentId
            ORDER BY CASE WHEN ast.status = com.pawcare.appointment.entity.AppointmentStaffStatus.ACTIVE THEN 0 ELSE 1 END,
                     CASE WHEN ast.assignmentRole = com.pawcare.appointment.entity.StaffAssignmentRole.PRIMARY THEN 0 ELSE 1 END,
                     ast.assignedAt DESC,
                     ast.id DESC
            """)
    List<AppointmentStaff> findAllByAppointmentIdWithDetails(@Param("appointmentId") Long appointmentId);

    @Query("""
            SELECT ast FROM AppointmentStaff ast
            JOIN FETCH ast.appointment a
            JOIN FETCH ast.employee e
            WHERE ast.id = :id
              AND a.organization.id = :organizationId
            """)
    Optional<AppointmentStaff> findByIdAndOrganizationId(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId
    );

    boolean existsByAppointmentIdAndEmployeeIdAndStatus(
            Long appointmentId,
            Long employeeId,
            AppointmentStaffStatus status
    );

    /**
     * Checks whether the employee already has an ACTIVE assignment on any busy Appointment
     * overlapping [newStartAt, newEndAt]: existing.start_at < new.end_at AND existing.end_at > new.start_at.
     */
    @Query("""
            SELECT COUNT(ast) > 0 FROM AppointmentStaff ast
            JOIN ast.appointment a
            WHERE ast.employee.id = :employeeId
              AND ast.status = com.pawcare.appointment.entity.AppointmentStaffStatus.ACTIVE
              AND a.status IN :busyStatuses
              AND (:excludeAppointmentId IS NULL OR a.id <> :excludeAppointmentId)
              AND a.startAt < :newEndAt
              AND a.endAt > :newStartAt
            """)
    boolean existsOverlappingBusyAppointment(
            @Param("employeeId") Long employeeId,
            @Param("newStartAt") LocalDateTime newStartAt,
            @Param("newEndAt") LocalDateTime newEndAt,
            @Param("busyStatuses") Collection<AppointmentStatus> busyStatuses,
            @Param("excludeAppointmentId") Long excludeAppointmentId
    );

    @Query("""
            SELECT COUNT(ast) > 0 FROM AppointmentStaff ast
            JOIN ast.appointment a
            JOIN ast.employee e
            WHERE a.id = :appointmentId
              AND a.organization.id = :organizationId
              AND e.user.id = :userId
              AND ast.status = com.pawcare.appointment.entity.AppointmentStaffStatus.ACTIVE
            """)
    boolean existsActiveAssignmentForUser(
            @Param("organizationId") Long organizationId,
            @Param("appointmentId") Long appointmentId,
            @Param("userId") Long userId
    );

    @Query("""
            SELECT DISTINCT ast.appointment.id FROM AppointmentStaff ast
            JOIN ast.employee e
            WHERE ast.appointment.organization.id = :organizationId
              AND e.user.id = :userId
              AND ast.status = com.pawcare.appointment.entity.AppointmentStaffStatus.ACTIVE
            """)
    List<Long> findAssignedAppointmentIdsForUser(
            @Param("organizationId") Long organizationId,
            @Param("userId") Long userId
    );

    @Query("""
            SELECT ast FROM AppointmentStaff ast
            JOIN FETCH ast.employee e
            WHERE ast.appointment.id IN :appointmentIds
              AND ast.status = com.pawcare.appointment.entity.AppointmentStaffStatus.ACTIVE
            ORDER BY CASE WHEN ast.assignmentRole = com.pawcare.appointment.entity.StaffAssignmentRole.PRIMARY THEN 0 ELSE 1 END,
                     ast.id ASC
            """)
    List<AppointmentStaff> findActiveByAppointmentIds(@Param("appointmentIds") Collection<Long> appointmentIds);
}
