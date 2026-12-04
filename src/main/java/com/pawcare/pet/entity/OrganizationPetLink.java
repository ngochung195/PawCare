package com.pawcare.pet.entity;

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

import java.time.Instant;

@Entity
@Table(
        name = "organization_pet_links",
        indexes = {
                @Index(name = "idx_opl_org_status", columnList = "organization_id, status"),
                @Index(name = "idx_opl_pet_status", columnList = "pet_id, status")
        }
)
public class OrganizationPetLink extends BaseAuditEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    private Pet pet;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "relation_type", nullable = false, length = 30)
    private OrganizationPetRelationType relationType;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "access_scope", nullable = false, length = 20)
    private PetAccessScope accessScope;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private OrganizationPetLinkStatus status = OrganizationPetLinkStatus.ACTIVE;

    @Column(name = "shared_allergies", length = 500)
    private String sharedAllergies;

    @Column(name = "shared_care_notes", length = 1000)
    private String sharedCareNotes;

    @Column(name = "share_vaccinations", nullable = false)
    private boolean shareVaccinations = false;

    @Column(name = "ended_at")
    private Instant endedAt;

    @PrePersist
    @PreUpdate
    private void normalize() {
        this.sharedAllergies = blankToNull(this.sharedAllergies);
        this.sharedCareNotes = blankToNull(this.sharedCareNotes);
        if (this.status == null) {
            this.status = OrganizationPetLinkStatus.ACTIVE;
        }
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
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

    public Pet getPet() {
        return pet;
    }

    public void setPet(Pet pet) {
        this.pet = pet;
    }

    public OrganizationPetRelationType getRelationType() {
        return relationType;
    }

    public void setRelationType(OrganizationPetRelationType relationType) {
        this.relationType = relationType;
    }

    public PetAccessScope getAccessScope() {
        return accessScope;
    }

    public void setAccessScope(PetAccessScope accessScope) {
        this.accessScope = accessScope;
    }

    public OrganizationPetLinkStatus getStatus() {
        return status;
    }

    public void setStatus(OrganizationPetLinkStatus status) {
        this.status = status;
    }

    public String getSharedAllergies() {
        return sharedAllergies;
    }

    public void setSharedAllergies(String sharedAllergies) {
        this.sharedAllergies = sharedAllergies;
    }

    public String getSharedCareNotes() {
        return sharedCareNotes;
    }

    public void setSharedCareNotes(String sharedCareNotes) {
        this.sharedCareNotes = sharedCareNotes;
    }

    public boolean isShareVaccinations() {
        return shareVaccinations;
    }

    public void setShareVaccinations(boolean shareVaccinations) {
        this.shareVaccinations = shareVaccinations;
    }

    public Instant getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(Instant endedAt) {
        this.endedAt = endedAt;
    }
}
