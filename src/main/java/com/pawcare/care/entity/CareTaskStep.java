package com.pawcare.care.entity;

import com.pawcare.common.entity.BaseAuditEntity;
import com.pawcare.household.entity.Household;
import com.pawcare.user.entity.User;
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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "care_task_steps",
        indexes = {
                @Index(name = "idx_cts_task_occ_order", columnList = "care_task_id, occurrence_date, step_order"),
                @Index(name = "idx_cts_care_log", columnList = "care_log_id"),
                @Index(name = "idx_cts_household", columnList = "household_id")
        }
)
public class CareTaskStep extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "household_id", nullable = false)
    private Household household;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "care_task_id", nullable = false)
    private CareTask careTask;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "care_task_item_id")
    private CareTaskItem careTaskItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "care_log_id")
    private CareLog careLog;

    @Column(name = "occurrence_date", nullable = false)
    private LocalDate occurrenceDate;

    @Column(name = "step_order", nullable = false)
    private Integer stepOrder;

    @Column(name = "item_name_snapshot", length = 150)
    private String itemNameSnapshot;

    @Column(name = "title_snapshot", nullable = false, length = 150)
    private String titleSnapshot;

    @Column(name = "instructions_snapshot", length = 1000)
    private String instructionsSnapshot;

    @Column(name = "estimated_minutes_snapshot")
    private Integer estimatedMinutesSnapshot;

    @Column(name = "require_photo_snapshot", nullable = false)
    private boolean requirePhotoSnapshot = false;

    @Column(name = "is_ad_hoc", nullable = false)
    private boolean adHoc = false;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private CareTaskStepStatus status = CareTaskStepStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "performed_by_user_id")
    private User performedBy;

    @Column(name = "performed_at")
    private Instant performedAt;

    @Column(name = "notes", length = 1000)
    private String notes;

    @PrePersist
    @PreUpdate
    private void normalize() {
        if (this.titleSnapshot != null) {
            this.titleSnapshot = this.titleSnapshot.trim();
        }
        if (this.itemNameSnapshot != null) {
            this.itemNameSnapshot = this.itemNameSnapshot.trim();
        }
        if (this.instructionsSnapshot != null) {
            String trimmed = this.instructionsSnapshot.trim();
            this.instructionsSnapshot = trimmed.isEmpty() ? null : trimmed;
        }
        if (this.notes != null) {
            String trimmed = this.notes.trim();
            this.notes = trimmed.isEmpty() ? null : trimmed;
        }
        if (this.status == null) {
            this.status = CareTaskStepStatus.PENDING;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Household getHousehold() {
        return household;
    }

    public void setHousehold(Household household) {
        this.household = household;
    }

    public CareTask getCareTask() {
        return careTask;
    }

    public void setCareTask(CareTask careTask) {
        this.careTask = careTask;
    }

    public CareTaskItem getCareTaskItem() {
        return careTaskItem;
    }

    public void setCareTaskItem(CareTaskItem careTaskItem) {
        this.careTaskItem = careTaskItem;
    }

    public CareLog getCareLog() {
        return careLog;
    }

    public void setCareLog(CareLog careLog) {
        this.careLog = careLog;
    }

    public LocalDate getOccurrenceDate() {
        return occurrenceDate;
    }

    public void setOccurrenceDate(LocalDate occurrenceDate) {
        this.occurrenceDate = occurrenceDate;
    }

    public Integer getStepOrder() {
        return stepOrder;
    }

    public void setStepOrder(Integer stepOrder) {
        this.stepOrder = stepOrder;
    }

    public String getItemNameSnapshot() {
        return itemNameSnapshot;
    }

    public void setItemNameSnapshot(String itemNameSnapshot) {
        this.itemNameSnapshot = itemNameSnapshot;
    }

    public String getTitleSnapshot() {
        return titleSnapshot;
    }

    public void setTitleSnapshot(String titleSnapshot) {
        this.titleSnapshot = titleSnapshot;
    }

    public String getInstructionsSnapshot() {
        return instructionsSnapshot;
    }

    public void setInstructionsSnapshot(String instructionsSnapshot) {
        this.instructionsSnapshot = instructionsSnapshot;
    }

    public Integer getEstimatedMinutesSnapshot() {
        return estimatedMinutesSnapshot;
    }

    public void setEstimatedMinutesSnapshot(Integer estimatedMinutesSnapshot) {
        this.estimatedMinutesSnapshot = estimatedMinutesSnapshot;
    }

    public boolean isRequirePhotoSnapshot() {
        return requirePhotoSnapshot;
    }

    public void setRequirePhotoSnapshot(boolean requirePhotoSnapshot) {
        this.requirePhotoSnapshot = requirePhotoSnapshot;
    }

    public boolean isAdHoc() {
        return adHoc;
    }

    public void setAdHoc(boolean adHoc) {
        this.adHoc = adHoc;
    }

    public CareTaskStepStatus getStatus() {
        return status;
    }

    public void setStatus(CareTaskStepStatus status) {
        this.status = status;
    }

    public User getPerformedBy() {
        return performedBy;
    }

    public void setPerformedBy(User performedBy) {
        this.performedBy = performedBy;
    }

    public Instant getPerformedAt() {
        return performedAt;
    }

    public void setPerformedAt(Instant performedAt) {
        this.performedAt = performedAt;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
