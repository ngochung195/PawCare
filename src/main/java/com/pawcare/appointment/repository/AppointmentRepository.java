package com.pawcare.appointment.repository;

import com.pawcare.appointment.entity.Appointment;
import com.pawcare.appointment.entity.AppointmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    @Query("""
            SELECT DISTINCT a FROM Appointment a
            JOIN FETCH a.customer c
            JOIN FETCH a.pet p
            JOIN FETCH a.createdBy cb
            JOIN FETCH a.updatedBy ub
            LEFT JOIN FETCH a.tasks t
            WHERE a.id = :id
              AND a.organization.id = :organizationId
            """)
    Optional<Appointment> findWithDetailsByIdAndOrganizationId(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId
    );

    @Query("""
            SELECT DISTINCT a FROM Appointment a
            JOIN FETCH a.customer c
            JOIN FETCH a.pet p
            LEFT JOIN FETCH a.tasks t
            WHERE a.organization.id = :organizationId
              AND (:fromTime IS NULL OR a.startAt >= :fromTime)
              AND (:toTime IS NULL OR a.startAt < :toTime)
              AND (:status IS NULL OR a.status = :status)
              AND (
                    :keyword IS NULL
                    OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(c.phone) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  )
            ORDER BY a.startAt DESC, a.id DESC
            """)
    List<Appointment> searchByOrganization(
            @Param("organizationId") Long organizationId,
            @Param("fromTime") LocalDateTime fromTime,
            @Param("toTime") LocalDateTime toTime,
            @Param("status") AppointmentStatus status,
            @Param("keyword") String keyword
    );

    /**
     * Overlap check on Pet: existing.start_at < new.end_at AND existing.end_at > new.start_at
     * across busy Appointment statuses (PENDING, CONFIRMED, IN_PROGRESS).
     */
    @Query("""
            SELECT COUNT(a) > 0 FROM Appointment a
            WHERE a.pet.id = :petId
              AND a.status IN :busyStatuses
              AND (:excludeAppointmentId IS NULL OR a.id <> :excludeAppointmentId)
              AND a.startAt < :newEndAt
              AND a.endAt > :newStartAt
            """)
    boolean existsOverlappingPetAppointment(
            @Param("petId") Long petId,
            @Param("newStartAt") LocalDateTime newStartAt,
            @Param("newEndAt") LocalDateTime newEndAt,
            @Param("busyStatuses") Collection<AppointmentStatus> busyStatuses,
            @Param("excludeAppointmentId") Long excludeAppointmentId
    );

    long countByOrganizationId(Long organizationId);
}
