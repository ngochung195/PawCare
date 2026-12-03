package com.pawcare.household.repository;

import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface HouseholdRepository extends JpaRepository<Household, Long> {

    long countByStatus(HouseholdStatus status);

    Optional<Household> findByOrganizationId(Long organizationId);

    @Query("""
            SELECT h FROM Household h
            JOIN FETCH h.createdBy cb
            WHERE h.id = :id
            """)
    Optional<Household> findByIdWithCreator(@Param("id") Long id);

    @Query(
            value = """
                    SELECT h FROM Household h
                    JOIN FETCH h.createdBy cb
                    WHERE (:keyword IS NULL OR LOWER(h.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
                      AND (:status IS NULL OR h.status = :status)
                      AND (
                            :ownerId IS NULL
                            OR cb.id = :ownerId
                            OR EXISTS (
                                SELECT 1 FROM HouseholdMember hm
                                WHERE hm.household.id = h.id
                                  AND hm.user.id = :ownerId
                                  AND hm.role = com.pawcare.household.entity.HouseholdRole.OWNER
                                  AND hm.status = com.pawcare.household.entity.MemberStatus.ACTIVE
                            )
                          )
                    """,
            countQuery = """
                    SELECT COUNT(h) FROM Household h
                    WHERE (:keyword IS NULL OR LOWER(h.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
                      AND (:status IS NULL OR h.status = :status)
                      AND (
                            :ownerId IS NULL
                            OR h.createdBy.id = :ownerId
                            OR EXISTS (
                                SELECT 1 FROM HouseholdMember hm
                                WHERE hm.household.id = h.id
                                  AND hm.user.id = :ownerId
                                  AND hm.role = com.pawcare.household.entity.HouseholdRole.OWNER
                                  AND hm.status = com.pawcare.household.entity.MemberStatus.ACTIVE
                            )
                          )
                    """
    )
    Page<Household> searchHouseholds(
            @Param("keyword") String keyword,
            @Param("ownerId") Long ownerId,
            @Param("status") HouseholdStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT DISTINCT u FROM User u
            WHERE u.id IN (SELECT h.createdBy.id FROM Household h)
               OR u.id IN (
                   SELECT hm.user.id FROM HouseholdMember hm
                   WHERE hm.role = com.pawcare.household.entity.HouseholdRole.OWNER
                     AND hm.status = com.pawcare.household.entity.MemberStatus.ACTIVE
               )
            ORDER BY u.fullName ASC, u.id ASC
            """)
    List<User> findDistinctOwners();

    @Query("""
            SELECT MONTH(h.createdAt) AS monthNumber, COUNT(h) AS totalCount
            FROM Household h
            WHERE h.createdAt >= :start AND h.createdAt < :end
            GROUP BY MONTH(h.createdAt)
            ORDER BY MONTH(h.createdAt) ASC
            """)
    List<MonthlyCountProjection> countCreatedByMonth(
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    @Query("""
            SELECT h FROM Household h
            JOIN FETCH h.createdBy cb
            ORDER BY h.createdAt DESC, h.id DESC
            """)
    List<Household> findRecentWithCreator(Pageable pageable);

    interface MonthlyCountProjection {
        int getMonthNumber();
        long getTotalCount();
    }
}
