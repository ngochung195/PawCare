package com.pawcare.care.repository;

import com.pawcare.care.entity.CareTaskItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface CareTaskItemRepository extends JpaRepository<CareTaskItem, Long> {

    @Query("""
            SELECT i FROM CareTaskItem i
            LEFT JOIN FETCH i.catalog c
            WHERE i.careTask.id = :careTaskId
            ORDER BY i.sortOrder ASC, i.id ASC
            """)
    List<CareTaskItem> findByCareTaskIdOrderBySortOrder(@Param("careTaskId") Long careTaskId);

    @Query("""
            SELECT i FROM CareTaskItem i
            WHERE i.careTask.id IN :careTaskIds
            ORDER BY i.careTask.id ASC, i.sortOrder ASC, i.id ASC
            """)
    List<CareTaskItem> findByCareTaskIdIn(@Param("careTaskIds") Collection<Long> careTaskIds);
}
