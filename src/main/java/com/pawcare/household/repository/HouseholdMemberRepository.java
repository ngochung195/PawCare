package com.pawcare.household.repository;

import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface HouseholdMemberRepository extends JpaRepository<HouseholdMember, Long> {

    Optional<HouseholdMember> findByHouseholdIdAndUserId(Long householdId, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT hm FROM HouseholdMember hm
            WHERE hm.household.id = :householdId
              AND hm.user.id = :userId
            """)
    Optional<HouseholdMember> findByHouseholdIdAndUserIdForUpdate(
            @Param("householdId") Long householdId,
            @Param("userId") Long userId
    );

    @Query("""
            SELECT hm FROM HouseholdMember hm
            JOIN FETCH hm.household h
            JOIN FETCH hm.user u
            WHERE h.id = :householdId AND u.id = :userId AND hm.status = :status
            """)
    Optional<HouseholdMember> findActiveMembership(
            @Param("householdId") Long householdId,
            @Param("userId") Long userId,
            @Param("status") MemberStatus status
    );

    @Query("""
            SELECT hm FROM HouseholdMember hm
            JOIN FETCH hm.household h
            WHERE hm.user.id = :userId AND hm.status = :memberStatus AND h.status = :householdStatus
            ORDER BY hm.joinedAt DESC
            """)
    List<HouseholdMember> findUserHouseholds(
            @Param("userId") Long userId,
            @Param("memberStatus") MemberStatus memberStatus,
            @Param("householdStatus") HouseholdStatus householdStatus
    );

    @Query("""
            SELECT hm FROM HouseholdMember hm
            JOIN FETCH hm.household h
            WHERE hm.user.id = :userId AND hm.status = :memberStatus AND h.status IN :householdStatuses
            ORDER BY CASE WHEN h.status = com.pawcare.household.entity.HouseholdStatus.ACTIVE THEN 0 ELSE 1 END,
                     hm.joinedAt DESC
            """)
    List<HouseholdMember> findUserHouseholdsByStatuses(
            @Param("userId") Long userId,
            @Param("memberStatus") MemberStatus memberStatus,
            @Param("householdStatuses") Collection<HouseholdStatus> householdStatuses
    );

    @Query("""
            SELECT hm FROM HouseholdMember hm
            JOIN FETCH hm.user u
            WHERE hm.household.id = :householdId AND hm.status = :status
            ORDER BY CASE WHEN hm.role = com.pawcare.household.entity.HouseholdRole.OWNER THEN 0 ELSE 1 END,
                     hm.joinedAt ASC
            """)
    List<HouseholdMember> findMembersByHouseholdAndStatus(
            @Param("householdId") Long householdId,
            @Param("status") MemberStatus status
    );

    long countByHouseholdIdAndStatus(Long householdId, MemberStatus status);

    @Query("""
            SELECT CASE WHEN COUNT(hm) > 0 THEN true ELSE false END
            FROM HouseholdMember hm
            WHERE hm.household.id = :householdId
              AND LOWER(hm.user.email) = LOWER(:email)
              AND hm.status = :status
            """)
    boolean existsByHouseholdIdAndUserEmailIgnoreCaseAndStatus(
            @Param("householdId") Long householdId,
            @Param("email") String email,
            @Param("status") MemberStatus status
    );

    @Query("""
            SELECT hm.household.id AS householdId, COUNT(hm) AS totalCount
            FROM HouseholdMember hm
            WHERE hm.household.id IN :householdIds
              AND hm.status = com.pawcare.household.entity.MemberStatus.ACTIVE
            GROUP BY hm.household.id
            """)
    List<HouseholdCountProjection> countActiveMembersByHouseholdIds(
            @Param("householdIds") Collection<Long> householdIds
    );

    @Query("""
            SELECT hm FROM HouseholdMember hm
            JOIN FETCH hm.user u
            WHERE hm.household.id IN :householdIds
              AND hm.role = com.pawcare.household.entity.HouseholdRole.OWNER
              AND hm.status = com.pawcare.household.entity.MemberStatus.ACTIVE
            """)
    List<HouseholdMember> findActiveOwnersByHouseholdIds(
            @Param("householdIds") Collection<Long> householdIds
    );

    interface HouseholdCountProjection {
        Long getHouseholdId();
        long getTotalCount();
    }
}
