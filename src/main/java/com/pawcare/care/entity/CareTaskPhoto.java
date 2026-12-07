package com.pawcare.care.entity;

import com.pawcare.common.storage.StorageProvider;
import com.pawcare.household.entity.Household;
import com.pawcare.pet.entity.Pet;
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
import java.time.LocalDate;

@Entity
@Table(
        name = "care_task_photos",
        indexes = {
                @Index(name = "idx_ctp_hh_task_occ", columnList = "household_id, care_task_id, occurrence_date, uploaded_at"),
                @Index(name = "idx_ctp_care_log", columnList = "care_log_id"),
                @Index(name = "idx_ctp_pet", columnList = "pet_id, uploaded_at")
        }
)
public class CareTaskPhoto {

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
    @JoinColumn(name = "care_task_step_id")
    private CareTaskStep careTaskStep;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "care_log_id")
    private CareLog careLog;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    private Pet pet;

    @Column(name = "occurrence_date", nullable = false)
    private LocalDate occurrenceDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "image_type", nullable = false, length = 20)
    private CareTaskPhotoType imageType = CareTaskPhotoType.OTHER;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "storage_provider", nullable = false, length = 30)
    private StorageProvider storageProvider = StorageProvider.LOCAL;

    @Column(name = "object_key", nullable = false, length = 255)
    private String objectKey;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Column(name = "caption", length = 255)
    private String caption;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by", nullable = false)
    private User uploadedBy;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private Instant uploadedAt;

    @PrePersist
    private void ensureDefaults() {
        if (this.uploadedAt == null) {
            this.uploadedAt = Instant.now();
        }
        if (this.imageType == null) {
            this.imageType = CareTaskPhotoType.OTHER;
        }
        if (this.storageProvider == null) {
            this.storageProvider = StorageProvider.LOCAL;
        }
        if (this.caption != null) {
            String trimmed = this.caption.trim();
            this.caption = trimmed.isEmpty() ? null : trimmed;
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

    public CareTaskStep getCareTaskStep() {
        return careTaskStep;
    }

    public void setCareTaskStep(CareTaskStep careTaskStep) {
        this.careTaskStep = careTaskStep;
    }

    public CareLog getCareLog() {
        return careLog;
    }

    public void setCareLog(CareLog careLog) {
        this.careLog = careLog;
    }

    public Pet getPet() {
        return pet;
    }

    public void setPet(Pet pet) {
        this.pet = pet;
    }

    public LocalDate getOccurrenceDate() {
        return occurrenceDate;
    }

    public void setOccurrenceDate(LocalDate occurrenceDate) {
        this.occurrenceDate = occurrenceDate;
    }

    public CareTaskPhotoType getImageType() {
        return imageType;
    }

    public void setImageType(CareTaskPhotoType imageType) {
        this.imageType = imageType;
    }

    public StorageProvider getStorageProvider() {
        return storageProvider;
    }

    public void setStorageProvider(StorageProvider storageProvider) {
        this.storageProvider = storageProvider;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public void setObjectKey(String objectKey) {
        this.objectKey = objectKey;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public void setFileSize(Long fileSize) {
        this.fileSize = fileSize;
    }

    public String getCaption() {
        return caption;
    }

    public void setCaption(String caption) {
        this.caption = caption;
    }

    public User getUploadedBy() {
        return uploadedBy;
    }

    public void setUploadedBy(User uploadedBy) {
        this.uploadedBy = uploadedBy;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(Instant uploadedAt) {
        this.uploadedAt = uploadedAt;
    }
}
