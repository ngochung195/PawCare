package com.pawcare.notification.repository;

import com.pawcare.notification.entity.Reminder;
import com.pawcare.notification.entity.ReminderSourceType;
import com.pawcare.notification.entity.ReminderStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ReminderRepository extends JpaRepository<Reminder, Long> {

        boolean existsByDedupKey(String dedupKey);

        @Query("""
                        SELECT r FROM Reminder r
                        JOIN FETCH r.household h
                        JOIN FETCH r.recipient rec
                        JOIN FETCH r.createdBy cb
                        LEFT JOIN FETCH r.pet p
                        WHERE r.id = :id
                        """)
        Optional<Reminder> findByIdWithDetails(@Param("id") Long id);

        @Query("""
                        SELECT r FROM Reminder r
                        JOIN FETCH r.recipient rec
                        JOIN FETCH r.createdBy cb
                        LEFT JOIN FETCH r.pet p
                        WHERE r.household.id = :householdId
                          AND (:status IS NULL OR r.status = :status)
                          AND (:sourceType IS NULL OR r.sourceType = :sourceType)
                        ORDER BY CASE WHEN r.status = com.pawcare.notification.entity.ReminderStatus.PENDING THEN 0 ELSE 1 END,
                                 r.triggerAt ASC,
                                 r.id DESC
                        """)
        List<Reminder> searchReminders(
                        @Param("householdId") Long householdId,
                        @Param("status") ReminderStatus status,
                        @Param("sourceType") ReminderSourceType sourceType);

        @Query("""
                        SELECT r.id FROM Reminder r
                        WHERE r.status = com.pawcare.notification.entity.ReminderStatus.PENDING
                          AND r.triggerAt <= :now
                        ORDER BY r.triggerAt ASC
                        """)
        List<Long> findDuePendingReminderIds(@Param("now") Instant now);

        @Modifying(clearAutomatically = true, flushAutomatically = true)
        @Query("""
                        UPDATE Reminder r
                        SET r.status = com.pawcare.notification.entity.ReminderStatus.PROCESSING,
                            r.updatedAt = :now
                        WHERE r.id = :id
                          AND r.status = com.pawcare.notification.entity.ReminderStatus.PENDING
                          AND r.triggerAt <= :now
                        """)
        int claimForProcessing(@Param("id") Long id, @Param("now") Instant now);

        @Modifying(clearAutomatically = true, flushAutomatically = true)
        @Query("""
                        UPDATE Reminder r
                        SET r.status = com.pawcare.notification.entity.ReminderStatus.PENDING,
                            r.updatedAt = :now
                        WHERE r.status = com.pawcare.notification.entity.ReminderStatus.PROCESSING
                          AND r.updatedAt < :staleBefore
                        """)
        int recoverStaleProcessingReminders(@Param("staleBefore") Instant staleBefore, @Param("now") Instant now);

        @Query("""
                        SELECT r FROM Reminder r
                        JOIN FETCH r.recipient rec
                        JOIN FETCH r.createdBy cb
                        LEFT JOIN FETCH r.pet p
                        WHERE r.household.id = :householdId
                          AND r.status = com.pawcare.notification.entity.ReminderStatus.PENDING
                          AND r.triggerAt <= :untilTime
                        ORDER BY r.triggerAt ASC
                        """)
        List<Reminder> findUpcomingPendingByHousehold(
                        @Param("householdId") Long householdId,
                        @Param("untilTime") Instant untilTime,
                        Pageable pageable);
}
