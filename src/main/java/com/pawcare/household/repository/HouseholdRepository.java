package com.pawcare.household.repository;

import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface HouseholdRepository extends JpaRepository<Household, Long> {

    long countByStatus(HouseholdStatus status);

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
