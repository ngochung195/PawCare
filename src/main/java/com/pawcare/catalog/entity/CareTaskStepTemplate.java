package com.pawcare.catalog.entity;

import com.pawcare.common.entity.BaseAuditEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

@Entity
@Table(
        name = "care_task_step_templates",
        indexes = {
                @Index(name = "idx_step_catalog_order", columnList = "catalog_id, step_order")
        }
)
public class CareTaskStepTemplate extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "catalog_id", nullable = false)
    private CareTaskCatalog catalog;

    @Column(name = "step_order", nullable = false)
    private Integer stepOrder;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "instructions", length = 1000)
    private String instructions;

    @Column(name = "estimated_minutes", nullable = false)
    private Integer estimatedMinutes = 5;

    @Column(name = "require_photo", nullable = false)
    private boolean requirePhoto = false;

    @PrePersist
    @PreUpdate
    private void normalize() {
        if (this.title != null) {
            this.title = this.title.trim().replaceAll("\\s+", " ");
        }
        if (this.instructions != null) {
            String trimmed = this.instructions.trim();
            this.instructions = trimmed.isEmpty() ? null : trimmed;
        }
        if (this.estimatedMinutes == null || this.estimatedMinutes < 0) {
            this.estimatedMinutes = 0;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public CareTaskCatalog getCatalog() {
        return catalog;
    }

    public void setCatalog(CareTaskCatalog catalog) {
        this.catalog = catalog;
    }

    public Integer getStepOrder() {
        return stepOrder;
    }

    public void setStepOrder(Integer stepOrder) {
        this.stepOrder = stepOrder;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getInstructions() {
        return instructions;
    }

    public void setInstructions(String instructions) {
        this.instructions = instructions;
    }

    public Integer getEstimatedMinutes() {
        return estimatedMinutes;
    }

    public void setEstimatedMinutes(Integer estimatedMinutes) {
        this.estimatedMinutes = estimatedMinutes;
    }

    public boolean isRequirePhoto() {
        return requirePhoto;
    }

    public void setRequirePhoto(boolean requirePhoto) {
        this.requirePhoto = requirePhoto;
    }
}
