package com.pawcare.customer.repository;

import com.pawcare.customer.entity.Customer;
import com.pawcare.customer.entity.CustomerStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Multi-tenant Customer repository.
 * Every operational query MUST filter by organizationId; never use raw findById().
 */
public interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Query("""
            SELECT c FROM Customer c
            LEFT JOIN FETCH c.user u
            JOIN FETCH c.createdBy cb
            WHERE c.id = :id AND c.organization.id = :organizationId
            """)
    Optional<Customer> findByIdAndOrganizationId(
            @Param("id") Long id,
            @Param("organizationId") Long organizationId
    );

    boolean existsByOrganizationIdAndPhone(Long organizationId, String phone);

    boolean existsByOrganizationIdAndPhoneAndIdNot(Long organizationId, String phone, Long excludeId);

    @Query("""
            SELECT c FROM Customer c
            LEFT JOIN FETCH c.user u
            JOIN FETCH c.createdBy cb
            WHERE c.organization.id = :organizationId
              AND (:status IS NULL OR c.status = :status)
              AND (
                    :keyword IS NULL
                    OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(c.phone) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(COALESCE(c.email, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  )
            ORDER BY c.createdAt DESC, c.id DESC
            """)
    List<Customer> searchByOrganization(
            @Param("organizationId") Long organizationId,
            @Param("status") CustomerStatus status,
            @Param("keyword") String keyword
    );

    long countByOrganizationIdAndStatus(Long organizationId, CustomerStatus status);
}
