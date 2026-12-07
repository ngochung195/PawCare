package com.pawcare.catalog.repository;

import com.pawcare.catalog.entity.CareTaskStepTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CareTaskStepTemplateRepository extends JpaRepository<CareTaskStepTemplate, Long> {

    List<CareTaskStepTemplate> findByCatalogIdOrderByStepOrderAscIdAsc(Long catalogId);

    List<CareTaskStepTemplate> findByCatalogIdInOrderByCatalogIdAscStepOrderAscIdAsc(Collection<Long> catalogIds);

    Optional<CareTaskStepTemplate> findByIdAndCatalogId(Long id, Long catalogId);

    boolean existsByCatalogId(Long catalogId);

    long countByCatalogId(Long catalogId);
}
