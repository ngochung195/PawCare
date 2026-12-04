package com.pawcare.pet.repository;

import com.pawcare.pet.entity.OrganizationPetLink;
import com.pawcare.pet.entity.OrganizationPetLinkStatus;
import com.pawcare.pet.entity.OrganizationPetRelationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrganizationPetLinkRepository extends JpaRepository<OrganizationPetLink, Long> {

    @Query("""
            SELECT l FROM OrganizationPetLink l
            JOIN FETCH l.pet p
            JOIN FETCH l.organization o
            WHERE o.id = :organizationId
              AND p.id = :petId
              AND l.status = 'ACTIVE'
            """)
    Optional<OrganizationPetLink> findActiveByOrganizationIdAndPetId(
            @Param("organizationId") Long organizationId,
            @Param("petId") Long petId
    );

    @Query("""
            SELECT l FROM OrganizationPetLink l
            JOIN FETCH l.pet p
            JOIN FETCH l.organization o
            WHERE l.id = :linkId
              AND o.id = :organizationId
            """)
    Optional<OrganizationPetLink> findByIdAndOrganizationId(
            @Param("linkId") Long linkId,
            @Param("organizationId") Long organizationId
    );

    @Query("""
            SELECT l FROM OrganizationPetLink l
            JOIN FETCH l.pet p
            JOIN FETCH l.organization o
            WHERE o.id = :organizationId
              AND (:status IS NULL OR l.status = :status)
            ORDER BY l.createdAt DESC, l.id DESC
            """)
    List<OrganizationPetLink> findByOrganizationIdAndStatus(
            @Param("organizationId") Long organizationId,
            @Param("status") OrganizationPetLinkStatus status
    );

    @Query("""
            SELECT l FROM OrganizationPetLink l
            JOIN FETCH l.pet p
            JOIN FETCH l.organization o
            WHERE p.id = :petId
            ORDER BY l.createdAt DESC, l.id DESC
            """)
    List<OrganizationPetLink> findAllByPetId(@Param("petId") Long petId);

    boolean existsByOrganizationIdAndPetIdAndStatus(
            Long organizationId,
            Long petId,
            OrganizationPetLinkStatus status
    );

    boolean existsByOrganizationIdAndPetIdAndRelationTypeAndStatus(
            Long organizationId,
            Long petId,
            OrganizationPetRelationType relationType,
            OrganizationPetLinkStatus status
    );
}
