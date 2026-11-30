package com.pawcare.household.repository;

import com.pawcare.household.entity.HouseholdInvitation;
import com.pawcare.household.entity.InvitationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface HouseholdInvitationRepository extends JpaRepository<HouseholdInvitation, Long> {

    @Query("""
            SELECT i FROM HouseholdInvitation i
            JOIN FETCH i.household h
            JOIN FETCH i.invitedBy inviter
            WHERE i.id = :id
            """)
    Optional<HouseholdInvitation> findWithDetailsById(@Param("id") Long id);

    @Query("""
            SELECT i FROM HouseholdInvitation i
            JOIN FETCH i.invitedBy inviter
            WHERE i.household.id = :householdId AND i.status = :status
            ORDER BY i.createdAt DESC
            """)
    List<HouseholdInvitation> findByHouseholdIdAndStatusOrderByCreatedAtDesc(
            @Param("householdId") Long householdId,
            @Param("status") InvitationStatus status
    );

    List<HouseholdInvitation> findByHouseholdIdAndInvitedEmailIgnoreCaseAndStatus(
            Long householdId,
            String invitedEmail,
            InvitationStatus status
    );

    @Query("""
            SELECT i FROM HouseholdInvitation i
            JOIN FETCH i.household h
            JOIN FETCH i.invitedBy inviter
            WHERE LOWER(i.invitedEmail) = LOWER(:email) AND i.status = :status
            ORDER BY i.createdAt DESC
            """)
    List<HouseholdInvitation> findByInvitedEmailIgnoreCaseAndStatusWithDetails(
            @Param("email") String email,
            @Param("status") InvitationStatus status
    );
}
