package com.pawcare.pet.entity;

import com.pawcare.customer.entity.Customer;
import com.pawcare.household.entity.Household;
import com.pawcare.organization.entity.Organization;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "pet_ownerships")
public class PetOwnership {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pet_id", nullable = false)
    private Pet pet;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "owner_type", nullable = false, length = 20)
    private PetOwnerType ownerType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "household_id")
    private Household household;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "organization_id")
    private Organization organization;

    @Column(name = "is_primary", nullable = false)
    private boolean primary = true;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at")
    private Instant endAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (this.startAt == null) {
            this.startAt = now;
        }
        if (this.createdAt == null) {
            this.createdAt = now;
        }
    }

    public boolean isActive() {
        return endAt == null;
    }

    public Long resolveOwnerId() {
        if (ownerType == PetOwnerType.HOUSEHOLD && household != null) {
            return household.getId();
        }
        if (ownerType == PetOwnerType.CUSTOMER && customer != null) {
            return customer.getId();
        }
        if (ownerType == PetOwnerType.ORGANIZATION && organization != null) {
            return organization.getId();
        }
        return null;
    }

    public String resolveOwnerName() {
        if (ownerType == PetOwnerType.HOUSEHOLD && household != null) {
            return household.getName();
        }
        if (ownerType == PetOwnerType.CUSTOMER && customer != null) {
            return customer.getFullName();
        }
        if (ownerType == PetOwnerType.ORGANIZATION && organization != null) {
            return organization.getName();
        }
        return "Không xác định";
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Pet getPet() {
        return pet;
    }

    public void setPet(Pet pet) {
        this.pet = pet;
    }

    public PetOwnerType getOwnerType() {
        return ownerType;
    }

    public void setOwnerType(PetOwnerType ownerType) {
        this.ownerType = ownerType;
    }

    public Household getHousehold() {
        return household;
    }

    public void setHousehold(Household household) {
        this.household = household;
    }

    public Customer getCustomer() {
        return customer;
    }

    public void setCustomer(Customer customer) {
        this.customer = customer;
    }

    public Organization getOrganization() {
        return organization;
    }

    public void setOrganization(Organization organization) {
        this.organization = organization;
    }

    public boolean isPrimary() {
        return primary;
    }

    public void setPrimary(boolean primary) {
        this.primary = primary;
    }

    public Instant getStartAt() {
        return startAt;
    }

    public void setStartAt(Instant startAt) {
        this.startAt = startAt;
    }

    public Instant getEndAt() {
        return endAt;
    }

    public void setEndAt(Instant endAt) {
        this.endAt = endAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
