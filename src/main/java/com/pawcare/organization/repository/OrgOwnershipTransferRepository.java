package com.pawcare.organization.repository;

import com.pawcare.organization.entity.OrgOwnershipTransfer;
import com.pawcare.organization.entity.OwnershipTransferStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrgOwnershipTransferRepository extends JpaRepository<OrgOwnershipTransfer, Long> {

    @Query("""
            SELECT t FROM OrgOwnershipTransfer t
            JOIN FETCH t.organization o
            JOIN FETCH t.fromUser f
            JOIN FETCH t.toUser u
            WHERE t.organization.id = :organizationId
            ORDER BY t.createdAt DESC, t.id DESC
            """)
    List<OrgOwnershipTransfer> findAllByOrganizationIdWithDetails(@Param("organizationId") Long organizationId);

    @Query("""
            SELECT t FROM OrgOwnershipTransfer t
            JOIN FETCH t.organization o
            JOIN FETCH t.fromUser f
            JOIN FETCH t.toUser u
            WHERE t.organization.id = :organizationId
              AND t.status = :status
            """)
    List<OrgOwnershipTransfer> findByOrganizationIdAndStatus(
            @Param("organizationId") Long organizationId,
            @Param("status") OwnershipTransferStatus status
    );

    @Query("""
            SELECT t FROM OrgOwnershipTransfer t
            JOIN FETCH t.organization o
            JOIN FETCH t.fromUser f
            JOIN FETCH t.toUser u
            WHERE t.toUser.id = :toUserId
              AND t.status = com.pawcare.organization.entity.OwnershipTransferStatus.PENDING
            ORDER BY t.createdAt DESC, t.id DESC
            """)
    List<OrgOwnershipTransfer> findPendingForRecipient(@Param("toUserId") Long toUserId);

    @Query("""
            SELECT t FROM OrgOwnershipTransfer t
            JOIN FETCH t.organization o
            JOIN FETCH t.fromUser f
            JOIN FETCH t.toUser u
            WHERE t.id = :id
            """)
    Optional<OrgOwnershipTransfer> findWithDetailsById(@Param("id") Long id);

    @Query("""
            SELECT t.organization.id FROM OrgOwnershipTransfer t
            WHERE t.id = :id
            """)
    Optional<Long> findOrganizationIdByTransferId(@Param("id") Long id);
}
