package com.pawcare.employee.repository;

import com.pawcare.employee.entity.EmployeeProfile;
import com.pawcare.employee.entity.EmploymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EmployeeProfileRepository extends JpaRepository<EmployeeProfile, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM EmployeeProfile e WHERE e.id = :id")
    Optional<EmployeeProfile> findByIdForUpdate(@Param("id") Long id);

    @Query("""
            SELECT e FROM EmployeeProfile e
            LEFT JOIN FETCH e.user u
            LEFT JOIN FETCH e.organizationMember om
            WHERE e.id = :id
              AND e.organization.id = :organizationId
            """)
    Optional<EmployeeProfile> findByIdAndOrganizationId(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId
    );

    @Query("""
            SELECT e FROM EmployeeProfile e
            LEFT JOIN FETCH e.user u
            LEFT JOIN FETCH e.organizationMember om
            WHERE e.organization.id = :organizationId
              AND (:status IS NULL OR e.employmentStatus = :status)
              AND (
                    :keyword IS NULL
                    OR LOWER(e.employeeCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(e.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(e.phone, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(e.email, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(e.jobTitle, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  )
            ORDER BY e.employeeCode ASC, e.id ASC
            """)
    List<EmployeeProfile> searchByOrganization(
            @Param("organizationId") Long organizationId,
            @Param("status") EmploymentStatus status,
            @Param("keyword") String keyword
    );

    boolean existsByOrganizationIdAndEmployeeCode(Long organizationId, String employeeCode);

    boolean existsByOrganizationIdAndEmployeeCodeAndIdNot(Long organizationId, String employeeCode, Long id);

    boolean existsByOrganizationIdAndUserId(Long organizationId, Long userId);

    boolean existsByOrganizationIdAndUserIdAndIdNot(Long organizationId, Long userId, Long id);

    List<EmployeeProfile> findByUserIdOrderByCreatedAtDesc(Long userId);

    long countByOrganizationIdAndEmploymentStatus(Long organizationId, EmploymentStatus status);
}
