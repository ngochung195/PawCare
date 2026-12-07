package com.pawcare.care.entity;

import com.pawcare.catalog.entity.CareTaskCatalog;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(
        name = "care_task_items",
        indexes = {
                @Index(name = "idx_cti_task_order", columnList = "care_task_id, sort_order")
        }
)
public class CareTaskItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "care_task_id", nullable = false)
    private CareTask careTask;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "catalog_id")
    private CareTaskCatalog catalog;

    @Column(name = "item_name_snapshot", nullable = false, length = 150)
    private String itemNameSnapshot;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "task_type_snapshot", length = 30)
    private CareTaskType taskTypeSnapshot;

    @Column(name = "duration_minutes_snapshot", nullable = false)
    private Integer durationMinutesSnapshot;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    private void ensureDefaults() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.itemNameSnapshot != null) {
            this.itemNameSnapshot = this.itemNameSnapshot.trim();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public CareTask getCareTask() {
        return careTask;
    }

    public void setCareTask(CareTask careTask) {
        this.careTask = careTask;
    }

    public CareTaskCatalog getCatalog() {
        return catalog;
    }

    public void setCatalog(CareTaskCatalog catalog) {
        this.catalog = catalog;
    }

    public String getItemNameSnapshot() {
        return itemNameSnapshot;
    }

    public void setItemNameSnapshot(String itemNameSnapshot) {
        this.itemNameSnapshot = itemNameSnapshot;
    }

    public CareTaskType getTaskTypeSnapshot() {
        return taskTypeSnapshot;
    }

    public void setTaskTypeSnapshot(CareTaskType taskTypeSnapshot) {
        this.taskTypeSnapshot = taskTypeSnapshot;
    }

    public Integer getDurationMinutesSnapshot() {
        return durationMinutesSnapshot;
    }

    public void setDurationMinutesSnapshot(Integer durationMinutesSnapshot) {
        this.durationMinutesSnapshot = durationMinutesSnapshot;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
