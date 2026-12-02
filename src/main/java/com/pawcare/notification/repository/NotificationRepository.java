package com.pawcare.notification.repository;

import com.pawcare.notification.entity.Notification;
import com.pawcare.notification.entity.NotificationStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

        boolean existsByDedupKey(String dedupKey);

        long countByUserIdAndStatus(Long userId, NotificationStatus status);

        @Query("""
                        SELECT n FROM Notification n
                        JOIN FETCH n.user u
                        JOIN FETCH n.household h
                        LEFT JOIN FETCH n.reminder r
                        WHERE n.id = :id
                        """)
        Optional<Notification> findByIdWithDetails(@Param("id") Long id);

        @Query("""
                        SELECT n FROM Notification n
                        JOIN FETCH n.household h
                        WHERE n.user.id = :userId
                          AND (:status IS NULL OR n.status = :status)
                        ORDER BY CASE WHEN n.status = com.pawcare.notification.entity.NotificationStatus.UNREAD THEN 0 ELSE 1 END,
                                 n.createdAt DESC,
                                 n.id DESC
                        """)
        List<Notification> findByUserIdFiltered(
                        @Param("userId") Long userId,
                        @Param("status") NotificationStatus status);

        @Modifying(clearAutomatically = true, flushAutomatically = true)
        @Query("""
                        UPDATE Notification n
                        SET n.status = com.pawcare.notification.entity.NotificationStatus.READ,
                            n.readAt = :readAt,
                            n.updatedAt = :readAt
                        WHERE n.user.id = :userId
                          AND n.status = com.pawcare.notification.entity.NotificationStatus.UNREAD
                        """)
        int markAllAsRead(@Param("userId") Long userId, @Param("readAt") Instant readAt);

    @Query("""
            SELECT n FROM Notification n
            JOIN FETCH n.household h
            WHERE n.user.id = :userId
              AND n.household.id = :householdId
              AND n.status = com.pawcare.notification.entity.NotificationStatus.UNREAD
            ORDER BY n.createdAt DESC, n.id DESC
            """)
    List<Notification> findRecentUnreadByUserAndHousehold(
            @Param("userId") Long userId,
            @Param("householdId") Long householdId,
            Pageable pageable
    );

    long countByUserIdAndHouseholdIdAndStatus(Long userId, Long householdId, NotificationStatus status);
}
