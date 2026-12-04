package com.pawcare.appointment.entity;

import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.common.entity.BaseAuditEntity;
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

import java.math.BigDecimal;

@Entity
@Table(
        name = "appointment_tasks",
        indexes = {
                @Index(name = "idx_at_appointment_order", columnList = "appointment_id, sort_order")
        }
)
public class AppointmentTask extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "appointment_id", nullable = false)
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "catalog_id")
    private CareTaskCatalog catalog;

    @Column(name = "task_name_snapshot", nullable = false, length = 150)
    private String taskNameSnapshot;

    @Column(name = "duration_minutes_snapshot", nullable = false)
    private Integer durationMinutesSnapshot;

    @Column(name = "price_snapshot", nullable = false, precision = 12, scale = 2)
    private BigDecimal priceSnapshot = BigDecimal.ZERO;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private AppointmentTaskStatus status = AppointmentTaskStatus.PENDING;

    @PrePersist
    private void ensureDefaults() {
        if (this.priceSnapshot == null) {
            this.priceSnapshot = BigDecimal.ZERO;
        }
        if (this.status == null) {
            this.status = AppointmentTaskStatus.PENDING;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Appointment getAppointment() {
        return appointment;
    }

    public void setAppointment(Appointment appointment) {
        this.appointment = appointment;
    }

    public CareTaskCatalog getCatalog() {
        return catalog;
    }

    public void setCatalog(CareTaskCatalog catalog) {
        this.catalog = catalog;
    }

    public String getTaskNameSnapshot() {
        return taskNameSnapshot;
    }

    public void setTaskNameSnapshot(String taskNameSnapshot) {
        this.taskNameSnapshot = taskNameSnapshot;
    }

    public Integer getDurationMinutesSnapshot() {
        return durationMinutesSnapshot;
    }

    public void setDurationMinutesSnapshot(Integer durationMinutesSnapshot) {
        this.durationMinutesSnapshot = durationMinutesSnapshot;
    }

    public BigDecimal getPriceSnapshot() {
        return priceSnapshot;
    }

    public void setPriceSnapshot(BigDecimal priceSnapshot) {
        this.priceSnapshot = priceSnapshot;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public AppointmentTaskStatus getStatus() {
        return status;
    }

    public void setStatus(AppointmentTaskStatus status) {
        this.status = status;
    }
}
