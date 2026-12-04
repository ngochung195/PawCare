package com.pawcare.execution.repository;

import com.pawcare.execution.entity.CareStepInstance;
import com.pawcare.execution.entity.CareStepStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CareStepInstanceRepository extends JpaRepository<CareStepInstance, Long> {

    @Query("""
            SELECT s FROM CareStepInstance s
            LEFT JOIN FETCH s.performedBy u
            JOIN FETCH s.appointmentTask t
            WHERE t.appointment.id = :appointmentId
            ORDER BY t.sortOrder ASC, s.stepOrder ASC, s.id ASC
            """)
    List<CareStepInstance> findAllByAppointmentId(@Param("appointmentId") Long appointmentId);

    @Query("""
            SELECT s FROM CareStepInstance s
            LEFT JOIN FETCH s.performedBy u
            WHERE s.appointmentTask.id = :taskId
            ORDER BY s.stepOrder ASC, s.id ASC
            """)
    List<CareStepInstance> findAllByAppointmentTaskId(@Param("taskId") Long taskId);

    @Query("""
            SELECT s FROM CareStepInstance s
            LEFT JOIN FETCH s.performedBy u
            JOIN FETCH s.appointmentTask t
            JOIN FETCH t.appointment a
            WHERE s.id = :stepId
              AND a.organization.id = :organizationId
            """)
    Optional<CareStepInstance> findByIdAndOrganizationId(
            @Param("stepId") Long stepId,
            @Param("organizationId") Long organizationId
    );

    @Query("""
            SELECT COUNT(s) FROM CareStepInstance s
            WHERE s.appointmentTask.appointment.id = :appointmentId
              AND s.required = true
              AND s.status IN :unresolvedStatuses
            """)
    long countUnresolvedRequiredSteps(
            @Param("appointmentId") Long appointmentId,
            @Param("unresolvedStatuses") Collection<CareStepStatus> unresolvedStatuses
    );

    @Query("""
            SELECT COALESCE(MAX(s.stepOrder), 0) FROM CareStepInstance s
            WHERE s.appointmentTask.id = :taskId
            """)
    int findMaxStepOrderByTaskId(@Param("taskId") Long taskId);

    @Query("""
            SELECT s.appointmentTask.appointment.id, s.status, COUNT(s)
            FROM CareStepInstance s
            WHERE s.appointmentTask.appointment.id IN :appointmentIds
            GROUP BY s.appointmentTask.appointment.id, s.status
            """)
    List<Object[]> countStatusByAppointmentIds(@Param("appointmentIds") Collection<Long> appointmentIds);
}
