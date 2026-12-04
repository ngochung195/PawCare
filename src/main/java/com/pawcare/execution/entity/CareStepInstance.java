package com.pawcare.execution.entity;

import com.pawcare.appointment.entity.AppointmentTask;
import com.pawcare.common.entity.BaseAuditEntity;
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
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(
        name = "care_step_instances",
        indexes = {
                @Index(name = "idx_csi_task_order", columnList = "appointment_task_id, step_order"),
                @Index(name = "idx_csi_task_status", columnList = "appointment_task_id, status")
        }
)
public class CareStepInstance extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_task_id", nullable = false)
    private AppointmentTask appointmentTask;

    @Column(name = "step_order", nullable = false)
    private Integer stepOrder;

    @Column(name = "title_snapshot", nullable = false, length = 150)
    private String titleSnapshot;

    @Column(name = "instructions_snapshot", length = 1000)
    private String instructionsSnapshot;

    @Column(name = "require_photo_snapshot", nullable = false)
    private boolean requirePhotoSnapshot = false;

    @Column(name = "is_required", nullable = false)
    private boolean required = true;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private CareStepStatus status = CareStepStatus.PENDING;

    @Column(name = "is_ad_hoc", nullable = false)
    private boolean adHoc = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "performed_by_user_id")
    private User performedBy;

    @Column(name = "performed_at")
    private Instant performedAt;

    @Column(name = "notes", length = 1000)
    private String notes;

    @PrePersist
    private void ensureDefaults() {
        if (this.status == null) {
            this.status = CareStepStatus.PENDING;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public AppointmentTask getAppointmentTask() {
        return appointmentTask;
    }

    public void setAppointmentTask(AppointmentTask appointmentTask) {
        this.appointmentTask = appointmentTask;
    }

    public Integer getStepOrder() {
        return stepOrder;
    }

    public void setStepOrder(Integer stepOrder) {
        this.stepOrder = stepOrder;
    }

    public String getTitleSnapshot() {
        return titleSnapshot;
    }

    public void setTitleSnapshot(String titleSnapshot) {
        this.titleSnapshot = titleSnapshot != null ? titleSnapshot.trim() : null;
    }

    public String getInstructionsSnapshot() {
        return instructionsSnapshot;
    }

    public void setInstructionsSnapshot(String instructionsSnapshot) {
        this.instructionsSnapshot = (instructionsSnapshot == null || instructionsSnapshot.isBlank())
                ? null : instructionsSnapshot.trim();
    }

    public boolean isRequirePhotoSnapshot() {
        return requirePhotoSnapshot;
    }

    public void setRequirePhotoSnapshot(boolean requirePhotoSnapshot) {
        this.requirePhotoSnapshot = requirePhotoSnapshot;
    }

    public boolean isRequired() {
        return required;
    }

    public void setRequired(boolean required) {
        this.required = required;
    }

    public CareStepStatus getStatus() {
        return status;
    }

    public void setStatus(CareStepStatus status) {
        this.status = status;
    }

    public boolean isAdHoc() {
        return adHoc;
    }

    public void setAdHoc(boolean adHoc) {
        this.adHoc = adHoc;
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
        this.notes = (notes == null || notes.isBlank()) ? null : notes.trim();
    }
}
