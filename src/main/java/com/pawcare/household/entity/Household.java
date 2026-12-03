package com.pawcare.household.entity;

import com.pawcare.common.entity.BaseAuditEntity;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.user.entity.User;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(
        name = "households",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_households_organization", columnNames = "organization_id")
        },
        indexes = {
                @Index(name = "idx_households_created_by", columnList = "created_by"),
                @Index(name = "idx_households_status", columnList = "status")
        }
)
public class Household extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, cascade = {CascadeType.PERSIST, CascadeType.REMOVE}, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, unique = true)
    private Organization organization;

    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private HouseholdStatus status = HouseholdStatus.ACTIVE;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @PrePersist
    @PreUpdate
    private void normalize() {
        if (this.name != null) {
            this.name = this.name.trim().replaceAll("\\s+", " ");
        }
        if (this.description != null) {
            String trimmed = this.description.trim();
            this.description = trimmed.isEmpty() ? null : trimmed;
        }
        if (this.organization != null && this.organization.getId() == null) {
            if (this.name != null && !this.name.isBlank()) {
                this.organization.setName(this.name);
            }
            this.organization.setStatus(mapToOrganizationStatus(this.status));
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Organization getOrganization() {
        return organization;
    }

    public void setOrganization(Organization organization) {
        this.organization = organization;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public HouseholdStatus getStatus() {
        return status;
    }

    public void setStatus(HouseholdStatus status) {
        this.status = status;
    }

    public User getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(User createdBy) {
        this.createdBy = createdBy;
        if (this.organization == null && createdBy != null) {
            Organization org = new Organization();
            org.setCode(OrganizationService.generateRandomCode(OrganizationType.HOUSEHOLD));
            org.setName(this.name != null && !this.name.isBlank() ? this.name : "Household");
            org.setType(OrganizationType.HOUSEHOLD);
            org.setStatus(mapToOrganizationStatus(this.status));
            org.setTimezone("Asia/Ho_Chi_Minh");
            org.setOwner(createdBy);
            this.organization = org;
        }
    }

    public static OrganizationStatus mapToOrganizationStatus(HouseholdStatus hhStatus) {
        if (hhStatus == null) {
            return OrganizationStatus.ACTIVE;
        }
        return switch (hhStatus) {
            case ACTIVE -> OrganizationStatus.ACTIVE;
            case LOCKED -> OrganizationStatus.LOCKED;
            case DELETED -> OrganizationStatus.ARCHIVED;
        };
    }

    public Instant getArchivedAt() {
        return archivedAt;
    }

    public void setArchivedAt(Instant archivedAt) {
        this.archivedAt = archivedAt;
    }
}
