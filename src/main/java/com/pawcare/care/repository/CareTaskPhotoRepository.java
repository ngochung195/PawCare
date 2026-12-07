package com.pawcare.care.repository;

import com.pawcare.care.entity.CareTaskPhoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CareTaskPhotoRepository extends JpaRepository<CareTaskPhoto, Long> {

    @Query("""
            SELECT p FROM CareTaskPhoto p
            JOIN FETCH p.uploadedBy ub
            WHERE p.household.id = :householdId
              AND p.careTask.id = :careTaskId
              AND p.occurrenceDate = :occurrenceDate
            ORDER BY p.uploadedAt ASC, p.id ASC
            """)
    List<CareTaskPhoto> findByHouseholdTaskAndOccurrence(
            @Param("householdId") Long householdId,
            @Param("careTaskId") Long careTaskId,
            @Param("occurrenceDate") LocalDate occurrenceDate
    );

    @Query("""
            SELECT p FROM CareTaskPhoto p
            JOIN FETCH p.uploadedBy ub
            WHERE p.careLog.id IN :careLogIds
            ORDER BY p.careLog.id ASC, p.uploadedAt ASC, p.id ASC
            """)
    List<CareTaskPhoto> findByCareLogIdIn(@Param("careLogIds") Collection<Long> careLogIds);

    @Query("""
            SELECT p.careLog.id AS careLogId,
                   COUNT(p) AS totalCount,
                   SUM(CASE WHEN p.imageType = com.pawcare.care.entity.CareTaskPhotoType.BEFORE THEN 1 ELSE 0 END) AS beforeCount,
                   SUM(CASE WHEN p.imageType = com.pawcare.care.entity.CareTaskPhotoType.AFTER THEN 1 ELSE 0 END) AS afterCount,
                   COALESCE(
                       MAX(CASE WHEN p.imageType = com.pawcare.care.entity.CareTaskPhotoType.AFTER THEN p.id ELSE NULL END),
                       MIN(p.id)
                   ) AS coverPhotoId
            FROM CareTaskPhoto p
            WHERE p.careLog.id IN :careLogIds
            GROUP BY p.careLog.id
            """)
    List<CareLogPhotoCountProjection> countPhotoStatsByCareLogIds(@Param("careLogIds") Collection<Long> careLogIds);

    interface CareLogPhotoCountProjection {
        Long getCareLogId();
        long getTotalCount();
        long getBeforeCount();
        long getAfterCount();
        Long getCoverPhotoId();
    }

    @Query("""
            SELECT p FROM CareTaskPhoto p
            JOIN FETCH p.household h
            JOIN FETCH p.careTask ct
            JOIN FETCH p.uploadedBy ub
            WHERE p.id = :photoId
              AND h.id = :householdId
            """)
    Optional<CareTaskPhoto> findByIdAndHouseholdId(
            @Param("photoId") Long photoId,
            @Param("householdId") Long householdId
    );

    @Query("""
            SELECT p FROM CareTaskPhoto p
            JOIN FETCH p.household h
            JOIN FETCH p.careTask ct
            JOIN FETCH p.uploadedBy ub
            WHERE p.id = :photoId
            """)
    Optional<CareTaskPhoto> findByIdWithHousehold(@Param("photoId") Long photoId);
}
