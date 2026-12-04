package com.pawcare.customer.repository;

import com.pawcare.customer.entity.CustomerDeactivationRequest;
import com.pawcare.customer.entity.CustomerDeactivationRequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CustomerDeactivationRequestRepository extends JpaRepository<CustomerDeactivationRequest, Long> {

    @Query("""
            SELECT r FROM CustomerDeactivationRequest r
            JOIN FETCH r.customer c
            JOIN FETCH r.requestedBy u
            LEFT JOIN FETCH r.reviewedBy rev
            WHERE r.organization.id = :organizationId
              AND r.status = :status
            ORDER BY r.createdAt DESC, r.id DESC
            """)
    List<CustomerDeactivationRequest> findByOrganizationIdAndStatus(
            @Param("organizationId") Long organizationId,
            @Param("status") CustomerDeactivationRequestStatus status
    );

    @Query("""
            SELECT r FROM CustomerDeactivationRequest r
            JOIN FETCH r.customer c
            JOIN FETCH r.requestedBy u
            LEFT JOIN FETCH r.reviewedBy rev
            WHERE r.organization.id = :organizationId
              AND c.id = :customerId
              AND r.status = com.pawcare.customer.entity.CustomerDeactivationRequestStatus.PENDING
            """)
    Optional<CustomerDeactivationRequest> findPendingByOrganizationIdAndCustomerId(
            @Param("organizationId") Long organizationId,
            @Param("customerId") Long customerId
    );

    @Query("""
            SELECT r FROM CustomerDeactivationRequest r
            JOIN FETCH r.customer c
            JOIN FETCH r.requestedBy u
            WHERE r.id = :id
              AND r.organization.id = :organizationId
            """)
    Optional<CustomerDeactivationRequest> findByIdAndOrganizationId(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId
    );

    boolean existsByOrganizationIdAndCustomerIdAndStatus(
            Long organizationId,
            Long customerId,
            CustomerDeactivationRequestStatus status
    );

    @Query("""
            SELECT r.customer.id FROM CustomerDeactivationRequest r
            WHERE r.organization.id = :organizationId
              AND r.status = com.pawcare.customer.entity.CustomerDeactivationRequestStatus.PENDING
            """)
    List<Long> findPendingCustomerIdsByOrganizationId(@Param("organizationId") Long organizationId);

    void deleteByOrganizationIdAndCustomerId(Long organizationId, Long customerId);
}
