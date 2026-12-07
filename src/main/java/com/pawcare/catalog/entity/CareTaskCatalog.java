package com.pawcare.catalog.entity;

import com.pawcare.common.entity.BaseAuditEntity;
import com.pawcare.organization.entity.Organization;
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

import java.math.BigDecimal;
import java.util.Locale;

@Entity
@Table(
        name = "care_task_catalog",
        indexes = {
                @Index(name = "idx_catalog_org_status", columnList = "organization_id, status"),
                @Index(name = "idx_catalog_parent", columnList = "parent_catalog_id")
        }
)
public class CareTaskCatalog extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_catalog_id")
    private CareTaskCatalog parentCatalog;

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "default_duration_minutes", nullable = false)
    private Integer defaultDurationMinutes;

    @Column(name = "base_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal basePrice = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private CatalogItemStatus status = CatalogItemStatus.ACTIVE;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "audience_scope", nullable = false, length = 20)
    private CatalogAudienceScope audienceScope = CatalogAudienceScope.PET_SHOP;

    public static String normalizeCode(String rawCode) {
        if (rawCode == null) {
            return "";
        }
        return rawCode.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
    }

    @PrePersist
    @PreUpdate
    private void normalize() {
        this.code = normalizeCode(this.code);
        if (this.name != null) {
            this.name = this.name.trim().replaceAll("\\s+", " ");
        }
        if (this.description != null) {
            String trimmed = this.description.trim();
            this.description = trimmed.isEmpty() ? null : trimmed;
        }
        if (this.basePrice == null) {
            this.basePrice = BigDecimal.ZERO;
        }
        if (this.status == null) {
            this.status = CatalogItemStatus.ACTIVE;
        }
        if (this.audienceScope == null) {
            this.audienceScope = CatalogAudienceScope.PET_SHOP;
        }
    }

    public boolean isSystemCatalog() {
        return this.organization == null;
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

    public CareTaskCatalog getParentCatalog() {
        return parentCatalog;
    }

    public void setParentCatalog(CareTaskCatalog parentCatalog) {
        this.parentCatalog = parentCatalog;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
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

    public Integer getDefaultDurationMinutes() {
        return defaultDurationMinutes;
    }

    public void setDefaultDurationMinutes(Integer defaultDurationMinutes) {
        this.defaultDurationMinutes = defaultDurationMinutes;
    }

    public BigDecimal getBasePrice() {
        return basePrice;
    }

    public void setBasePrice(BigDecimal basePrice) {
        this.basePrice = basePrice;
    }

    public CatalogItemStatus getStatus() {
        return status;
    }

    public void setStatus(CatalogItemStatus status) {
        this.status = status;
    }

    public CatalogAudienceScope getAudienceScope() {
        return audienceScope;
    }

    public void setAudienceScope(CatalogAudienceScope audienceScope) {
        this.audienceScope = audienceScope;
    }
}
