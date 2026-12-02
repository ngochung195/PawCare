package com.pawcare.user.repository;

import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import org.springframework.data.domain.Page;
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

    long countByRoleAndStatus(SystemRole role, UserStatus status);

    @Query("SELECT u.status FROM User u WHERE u.id = :id")
    Optional<UserStatus> findStatusById(@Param("id") Long id);

    @Query("""
            SELECT u FROM User u
            WHERE (:role IS NULL OR u.role = :role)
              AND (:status IS NULL OR u.status = :status)
              AND (
                    :keyword IS NULL
                    OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                    OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  )
            """)
    Page<User> searchUsers(
            @Param("keyword") String keyword,
            @Param("role") SystemRole role,
            @Param("status") UserStatus status,
            Pageable pageable
    );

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
