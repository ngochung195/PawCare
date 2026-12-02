package com.pawcare.user.repository;

import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    long countByStatus(UserStatus status);

    @Query("""
            SELECT MONTH(u.createdAt) AS monthNumber, COUNT(u) AS totalCount
            FROM User u
            WHERE u.createdAt >= :start AND u.createdAt < :end
            GROUP BY MONTH(u.createdAt)
            ORDER BY MONTH(u.createdAt) ASC
            """)
    List<MonthlyCountProjection> countRegisteredByMonth(
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    @Query("""
            SELECT u FROM User u
            ORDER BY u.createdAt DESC, u.id DESC
            """)
    List<User> findRecentUsers(Pageable pageable);

    interface MonthlyCountProjection {
        int getMonthNumber();
        long getTotalCount();
    }
}
