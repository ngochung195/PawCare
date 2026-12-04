package com.pawcare.execution.repository;

import com.pawcare.execution.entity.CarePhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CarePhotoRepository extends JpaRepository<CarePhoto, Long> {

    @Query("""
            SELECT p.appointment.id, p.imageType, COUNT(p)
            FROM CarePhoto p
            WHERE p.organization.id = :organizationId
              AND p.appointment.id IN :appointmentIds
            GROUP BY p.appointment.id, p.imageType
            """)
    List<Object[]> countByAppointmentIdsAndImageType(
            @Param("organizationId") Long organizationId,
            @Param("appointmentIds") Collection<Long> appointmentIds
    );

    @Query("""
            SELECT p FROM CarePhoto p
            JOIN FETCH p.uploadedBy u
            LEFT JOIN FETCH p.appointmentTask t
            LEFT JOIN FETCH p.careStepInstance s
            WHERE p.organization.id = :organizationId
              AND p.appointment.id = :appointmentId
            ORDER BY p.uploadedAt DESC, p.id DESC
            """)
    List<CarePhoto> findByOrganizationIdAndAppointmentId(
            @Param("organizationId") Long organizationId,
            @Param("appointmentId") Long appointmentId
    );

    @Query("""
            SELECT p FROM CarePhoto p
            JOIN FETCH p.organization o
            JOIN FETCH p.appointment a
            JOIN FETCH p.uploadedBy u
            WHERE p.id = :photoId
              AND o.id = :organizationId
            """)
    Optional<CarePhoto> findByIdAndOrganizationId(
            @Param("photoId") Long photoId,
            @Param("organizationId") Long organizationId
    );
}
