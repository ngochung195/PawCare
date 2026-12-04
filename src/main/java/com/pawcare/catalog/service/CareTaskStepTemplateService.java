package com.pawcare.catalog.service;

import com.pawcare.catalog.dto.CatalogStepDto;
import com.pawcare.catalog.dto.CatalogStepForm;
import com.pawcare.catalog.dto.CatalogStepSnapshot;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CareTaskStepTemplate;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.catalog.repository.CareTaskStepTemplateRepository;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class CareTaskStepTemplateService {

    private final CareTaskStepTemplateRepository stepRepository;
    private final CareTaskCatalogRepository catalogRepository;
    private final OrganizationAccessGuard organizationAccessGuard;

    public CareTaskStepTemplateService(
            CareTaskStepTemplateRepository stepRepository,
            CareTaskCatalogRepository catalogRepository,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this.stepRepository = stepRepository;
        this.catalogRepository = catalogRepository;
        this.organizationAccessGuard = organizationAccessGuard;
    }

    /**
     * Resolves effective steps for a catalog item visible to the shop:
     * 1. If the catalog has its own steps -> returns them (inherited = false).
     * 2. Otherwise, if it inherits from a parent System Catalog -> returns parent's steps (inherited = true)
     *    WITHOUT duplicating rows in the database!
     */
    public List<CatalogStepDto> getEffectiveSteps(Long actorUserId, Long organizationId, Long catalogId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_VIEW
        );

        CareTaskCatalog catalog = catalogRepository.findVisibleByIdForOrganization(catalogId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ trong danh mục của cửa hàng."));

        List<CareTaskStepTemplate> ownSteps = stepRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getId());
        if (!ownSteps.isEmpty() || catalog.getParentCatalog() == null) {
            return ownSteps.stream().map(s -> CatalogStepDto.from(s, false)).toList();
        }

        List<CareTaskStepTemplate> inheritedSteps =
                stepRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getParentCatalog().getId());
        return inheritedSteps.stream().map(s -> CatalogStepDto.from(s, true)).toList();
    }

    public boolean isInheritingParentSteps(Long organizationId, Long catalogId) {
        CareTaskCatalog catalog = catalogRepository.findVisibleByIdForOrganization(catalogId, organizationId).orElse(null);
        if (catalog == null || catalog.getParentCatalog() == null) {
            return false;
        }
        return !stepRepository.existsByCatalogId(catalog.getId());
    }

    /**
     * Controlled Copy-on-Write: Materializes a shop's own editable copy of inherited parent steps
     * ONLY when the shop explicitly chooses to customize them. Never modifies System Catalog.
     */
    @Transactional
    public List<CatalogStepDto> forkInheritedStepsForCustomization(
            Long actorUserId,
            Long organizationId,
            Long catalogId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        CareTaskCatalog catalog = requireOwnedMutableCatalog(organizationId, catalogId);
        if (catalog.getParentCatalog() == null) {
            throw new BusinessRuleException("Dịch vụ này không kế thừa từ Danh mục hệ thống.");
        }
        if (stepRepository.existsByCatalogId(catalog.getId())) {
            throw new BusinessRuleException("Dịch vụ này đã có bộ bước tùy chỉnh riêng.");
        }

        List<CareTaskStepTemplate> parentSteps =
                stepRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getParentCatalog().getId());
        List<CareTaskStepTemplate> copied = new ArrayList<>();
        int order = 1;
        for (CareTaskStepTemplate p : parentSteps) {
            CareTaskStepTemplate copy = new CareTaskStepTemplate();
            copy.setCatalog(catalog);
            copy.setStepOrder(order++);
            copy.setTitle(p.getTitle());
            copy.setInstructions(p.getInstructions());
            copy.setEstimatedMinutes(p.getEstimatedMinutes());
            copy.setRequirePhoto(p.isRequirePhoto());
            copied.add(stepRepository.saveAndFlush(copy));
        }
        return copied.stream().map(s -> CatalogStepDto.from(s, false)).toList();
    }

    @Transactional
    public CatalogStepDto addStep(
            Long actorUserId,
            Long organizationId,
            Long catalogId,
            CatalogStepForm form
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );
        validateStepForm(form);

        CareTaskCatalog catalog = requireOwnedMutableCatalog(organizationId, catalogId);
        // If this shop catalog is currently inheriting parent steps, materialize them first so adding
        // a step appends cleanly without losing inherited steps or mutating System Catalog.
        ensureOwnStepsMaterializedIfInherited(catalog);

        List<CareTaskStepTemplate> currentSteps = stepRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getId());
        int nextOrder = currentSteps.size() + 1;

        CareTaskStepTemplate step = new CareTaskStepTemplate();
        step.setCatalog(catalog);
        step.setStepOrder(nextOrder);
        step.setTitle(form.getTitle());
        step.setInstructions(form.getInstructions());
        step.setEstimatedMinutes(form.getEstimatedMinutes());
        step.setRequirePhoto(form.isRequirePhoto());

        return CatalogStepDto.from(stepRepository.saveAndFlush(step), false);
    }

    @Transactional
    public CatalogStepDto updateStep(
            Long actorUserId,
            Long organizationId,
            Long catalogId,
            Long stepId,
            CatalogStepForm form
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );
        validateStepForm(form);

        CareTaskCatalog catalog = requireOwnedMutableCatalog(organizationId, catalogId);
        CareTaskStepTemplate step = stepRepository.findByIdAndCatalogId(stepId, catalog.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bước thực hiện thuộc dịch vụ này."));

        step.setTitle(form.getTitle());
        step.setInstructions(form.getInstructions());
        step.setEstimatedMinutes(form.getEstimatedMinutes());
        step.setRequirePhoto(form.isRequirePhoto());

        return CatalogStepDto.from(stepRepository.saveAndFlush(step), false);
    }

    @Transactional
    public void deleteStep(Long actorUserId, Long organizationId, Long catalogId, Long stepId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        CareTaskCatalog catalog = requireOwnedMutableCatalog(organizationId, catalogId);
        CareTaskStepTemplate step = stepRepository.findByIdAndCatalogId(stepId, catalog.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bước thực hiện thuộc dịch vụ này."));

        try {
            stepRepository.delete(step);
            stepRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException("Bước thực hiện này đang được sử dụng nên không thể xóa.");
        }

        // Re-compact remaining step orders (1..N)
        List<CareTaskStepTemplate> remaining = stepRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getId());
        for (int i = 0; i < remaining.size(); i++) {
            CareTaskStepTemplate s = remaining.get(i);
            if (!Integer.valueOf(i + 1).equals(s.getStepOrder())) {
                s.setStepOrder(i + 1);
                stepRepository.saveAndFlush(s);
            }
        }
    }

    @Transactional
    public List<CatalogStepDto> moveStep(
            Long actorUserId,
            Long organizationId,
            Long catalogId,
            Long stepId,
            boolean moveUp
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        CareTaskCatalog catalog = requireOwnedMutableCatalog(organizationId, catalogId);
        List<CareTaskStepTemplate> steps = new ArrayList<>(
                stepRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getId())
        );

        int index = -1;
        for (int i = 0; i < steps.size(); i++) {
            if (steps.get(i).getId().equals(stepId)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            throw new ResourceNotFoundException("Không tìm thấy bước thực hiện cần sắp xếp.");
        }

        int swapIndex = moveUp ? index - 1 : index + 1;
        if (swapIndex >= 0 && swapIndex < steps.size()) {
            CareTaskStepTemplate current = steps.get(index);
            CareTaskStepTemplate target = steps.get(swapIndex);
            steps.set(index, target);
            steps.set(swapIndex, current);

            for (int i = 0; i < steps.size(); i++) {
                steps.get(i).setStepOrder(i + 1);
                stepRepository.saveAndFlush(steps.get(i));
            }
        }

        return steps.stream().map(s -> CatalogStepDto.from(s, false)).toList();
    }

    @Transactional
    public List<CatalogStepDto> reorderSteps(
            Long actorUserId,
            Long organizationId,
            Long catalogId,
            List<Long> orderedStepIds
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );

        CareTaskCatalog catalog = requireOwnedMutableCatalog(organizationId, catalogId);
        List<CareTaskStepTemplate> current = stepRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getId());
        if (orderedStepIds == null || orderedStepIds.size() != current.size()) {
            throw new BusinessRuleException("Danh sách thứ tự bước không khớp với số bước hiện có.");
        }

        Map<Long, CareTaskStepTemplate> byId = new HashMap<>();
        for (CareTaskStepTemplate s : current) {
            byId.put(s.getId(), s);
        }

        List<CareTaskStepTemplate> reordered = new ArrayList<>();
        int order = 1;
        for (Long id : orderedStepIds) {
            CareTaskStepTemplate s = byId.remove(id);
            if (s == null) {
                throw new BusinessRuleException("Danh sách sắp xếp chứa mã bước không hợp lệ hoặc trùng lặp.");
            }
            s.setStepOrder(order++);
            reordered.add(stepRepository.saveAndFlush(s));
        }

        return reordered.stream().map(s -> CatalogStepDto.from(s, false)).toList();
    }

    /**
     * Snapshot producer for Prompt 18 (Appointment Service Execution):
     * Resolves effective steps (own or inherited from parent System Catalog) and returns
     * immutable value snapshots decoupled from future template changes.
     */
    public List<CatalogStepSnapshot> createExecutionSnapshots(Long organizationId, Long catalogId) {
        CareTaskCatalog catalog = catalogRepository.findVisibleByIdForOrganization(catalogId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ trong danh mục của cửa hàng."));

        List<CareTaskStepTemplate> steps = stepRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getId());
        if (steps.isEmpty() && catalog.getParentCatalog() != null) {
            steps = stepRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getParentCatalog().getId());
        }
        return steps.stream().map(CatalogStepSnapshot::from).toList();
    }

    private void ensureOwnStepsMaterializedIfInherited(CareTaskCatalog catalog) {
        if (catalog.getParentCatalog() != null && !stepRepository.existsByCatalogId(catalog.getId())) {
            List<CareTaskStepTemplate> parentSteps =
                    stepRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getParentCatalog().getId());
            int order = 1;
            for (CareTaskStepTemplate p : parentSteps) {
                CareTaskStepTemplate copy = new CareTaskStepTemplate();
                copy.setCatalog(catalog);
                copy.setStepOrder(order++);
                copy.setTitle(p.getTitle());
                copy.setInstructions(p.getInstructions());
                copy.setEstimatedMinutes(p.getEstimatedMinutes());
                copy.setRequirePhoto(p.isRequirePhoto());
                stepRepository.saveAndFlush(copy);
            }
        }
    }

    private CareTaskCatalog requireOwnedMutableCatalog(Long organizationId, Long catalogId) {
        if (catalogId == null || catalogId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy dịch vụ.");
        }
        if (catalogRepository.findSystemCatalogById(catalogId).isPresent()) {
            throw new BusinessRuleException(
                    "Không thể chỉnh sửa các bước của Danh mục hệ thống. Hãy tùy chỉnh dịch vụ cho cửa hàng trước."
            );
        }
        return catalogRepository.findOwnedByIdAndOrganizationId(catalogId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ thuộc cửa hàng hiện tại."));
    }

    private void validateStepForm(CatalogStepForm form) {
        if (form.getTitle() == null || form.getTitle().isBlank()) {
            throw new BusinessRuleException("Vui lòng nhập tên bước thực hiện.");
        }
        if (form.getEstimatedMinutes() == null || form.getEstimatedMinutes() < 0) {
            throw new BusinessRuleException("Thời lượng ước tính của bước không được âm.");
        }
    }
}
