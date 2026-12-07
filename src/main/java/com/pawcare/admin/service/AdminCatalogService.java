package com.pawcare.admin.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CareTaskStepTemplate;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.catalog.repository.CareTaskStepTemplateRepository;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * System Admin management of global System Catalogs (organization IS NULL) and their Step Templates.
 * Modifying catalog items or step templates NEVER alters historical AppointmentTask / CareStepInstance snapshots.
 */
@Service
@PreAuthorize("hasRole('ADMIN')")
@Transactional(readOnly = true)
public class AdminCatalogService {

    public record SystemCatalogRowDto(
            Long id,
            String code,
            String name,
            String description,
            Integer defaultDurationMinutes,
            BigDecimal basePrice,
            CatalogAudienceScope audienceScope,
            CatalogItemStatus status,
            long stepCount
    ) {
    }

    public record SystemCatalogDetailDto(
            Long id,
            String code,
            String name,
            String description,
            Integer defaultDurationMinutes,
            BigDecimal basePrice,
            CatalogAudienceScope audienceScope,
            CatalogItemStatus status,
            List<CareTaskStepTemplate> steps
    ) {
    }

    private final CareTaskCatalogRepository catalogRepository;
    private final CareTaskStepTemplateRepository stepTemplateRepository;
    private final AdminAuditLogService auditLogService;

    public AdminCatalogService(
            CareTaskCatalogRepository catalogRepository,
            CareTaskStepTemplateRepository stepTemplateRepository,
            AdminAuditLogService auditLogService
    ) {
        this.catalogRepository = catalogRepository;
        this.stepTemplateRepository = stepTemplateRepository;
        this.auditLogService = auditLogService;
    }

    public List<SystemCatalogRowDto> listSystemCatalogs(
            CatalogAudienceScope audienceScope,
            CatalogItemStatus status,
            String keyword
    ) {
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        return catalogRepository.searchSystemCatalogs(audienceScope, status, normalizedKeyword).stream()
                .map(c -> new SystemCatalogRowDto(
                        c.getId(),
                        c.getCode(),
                        c.getName(),
                        c.getDescription(),
                        c.getDefaultDurationMinutes(),
                        c.getBasePrice(),
                        c.getAudienceScope(),
                        c.getStatus(),
                        stepTemplateRepository.countByCatalogId(c.getId())
                ))
                .toList();
    }

    public SystemCatalogDetailDto getSystemCatalogDetail(Long catalogId) {
        CareTaskCatalog catalog = requireSystemCatalog(catalogId);
        List<CareTaskStepTemplate> steps = stepTemplateRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getId());
        return new SystemCatalogDetailDto(
                catalog.getId(),
                catalog.getCode(),
                catalog.getName(),
                catalog.getDescription(),
                catalog.getDefaultDurationMinutes(),
                catalog.getBasePrice(),
                catalog.getAudienceScope(),
                catalog.getStatus(),
                steps
        );
    }

    @Transactional
    public CareTaskCatalog createSystemCatalog(
            Long adminUserId,
            String rawCode,
            String rawName,
            String description,
            Integer durationMinutes,
            BigDecimal basePrice,
            CatalogAudienceScope audienceScope
    ) {
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase();
        String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (code.isBlank() || name.isBlank()) {
            throw new BusinessRuleException("Mã dịch vụ và tên dịch vụ không được để trống.");
        }
        if (catalogRepository.existsByOrganizationIsNullAndCodeIgnoreCase(code)) {
            throw new BusinessRuleException("Mã dịch vụ hệ thống \"" + code + "\" đã tồn tại.");
        }
        int safeDuration = (durationMinutes == null || durationMinutes <= 0) ? 30 : durationMinutes;
        BigDecimal safePrice = (basePrice == null || basePrice.compareTo(BigDecimal.ZERO) < 0) ? BigDecimal.ZERO : basePrice;

        CareTaskCatalog catalog = new CareTaskCatalog();
        catalog.setOrganization(null);
        catalog.setParentCatalog(null);
        catalog.setCode(code);
        catalog.setName(name);
        catalog.setDescription(description == null || description.isBlank() ? null : description.trim());
        catalog.setDefaultDurationMinutes(safeDuration);
        catalog.setBasePrice(safePrice);
        catalog.setAudienceScope(audienceScope != null ? audienceScope : CatalogAudienceScope.BOTH);
        catalog.setStatus(CatalogItemStatus.ACTIVE);
        CareTaskCatalog saved = catalogRepository.saveAndFlush(catalog);

        auditLogService.recordEvent(
                null,
                adminUserId,
                AuditAction.ADMIN_OTHER,
                "SYSTEM",
                saved.getId(),
                AuditResult.SUCCESS,
                "Tạo dịch vụ hệ thống \"" + saved.getName() + "\" (" + saved.getCode() + ").",
                null,
                snapshotCatalog(saved)
        );
        return saved;
    }

    @Transactional
    public CareTaskCatalog updateSystemCatalog(
            Long adminUserId,
            Long catalogId,
            String rawCode,
            String rawName,
            String description,
            Integer durationMinutes,
            BigDecimal basePrice,
            CatalogAudienceScope audienceScope
    ) {
        CareTaskCatalog catalog = requireSystemCatalog(catalogId);
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase();
        String name = rawName == null ? "" : rawName.trim().replaceAll("\\s+", " ");
        if (code.isBlank() || name.isBlank()) {
            throw new BusinessRuleException("Mã dịch vụ và tên dịch vụ không được để trống.");
        }
        if (catalogRepository.existsByOrganizationIsNullAndCodeIgnoreCaseAndIdNot(code, catalog.getId())) {
            throw new BusinessRuleException("Mã dịch vụ hệ thống \"" + code + "\" đã tồn tại.");
        }
        int safeDuration = (durationMinutes == null || durationMinutes <= 0) ? 30 : durationMinutes;
        BigDecimal safePrice = (basePrice == null || basePrice.compareTo(BigDecimal.ZERO) < 0) ? BigDecimal.ZERO : basePrice;

        Map<String, Object> before = snapshotCatalog(catalog);
        catalog.setCode(code);
        catalog.setName(name);
        catalog.setDescription(description == null || description.isBlank() ? null : description.trim());
        catalog.setDefaultDurationMinutes(safeDuration);
        catalog.setBasePrice(safePrice);
        if (audienceScope != null) {
            catalog.setAudienceScope(audienceScope);
        }
        CareTaskCatalog saved = catalogRepository.saveAndFlush(catalog);

        auditLogService.recordEvent(
                null,
                adminUserId,
                AuditAction.ADMIN_OTHER,
                "SYSTEM",
                saved.getId(),
                AuditResult.SUCCESS,
                "Cập nhật dịch vụ hệ thống \"" + saved.getName() + "\" (" + saved.getCode() + ").",
                before,
                snapshotCatalog(saved)
        );
        return saved;
    }

    @Transactional
    public CareTaskCatalog toggleSystemCatalogStatus(Long adminUserId, Long catalogId) {
        CareTaskCatalog catalog = requireSystemCatalog(catalogId);
        Map<String, Object> before = snapshotCatalog(catalog);
        CatalogItemStatus next = (catalog.getStatus() == CatalogItemStatus.ACTIVE)
                ? CatalogItemStatus.INACTIVE
                : CatalogItemStatus.ACTIVE;
        catalog.setStatus(next);
        CareTaskCatalog saved = catalogRepository.saveAndFlush(catalog);

        auditLogService.recordEvent(
                null,
                adminUserId,
                AuditAction.ADMIN_OTHER,
                "SYSTEM",
                saved.getId(),
                AuditResult.SUCCESS,
                (next == CatalogItemStatus.ACTIVE ? "Kích hoạt" : "Vô hiệu hóa")
                        + " dịch vụ hệ thống \"" + saved.getName() + "\".",
                before,
                snapshotCatalog(saved)
        );
        return saved;
    }

    @Transactional
    public CareTaskStepTemplate addStepTemplate(
            Long catalogId,
            String title,
            String instructions,
            Integer estimatedMinutes,
            boolean requirePhoto
    ) {
        CareTaskCatalog catalog = requireSystemCatalog(catalogId);
        if (title == null || title.isBlank()) {
            throw new BusinessRuleException("Tiêu đề bước không được để trống.");
        }
        List<CareTaskStepTemplate> existing = stepTemplateRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getId());
        int nextOrder = existing.size() + 1;

        CareTaskStepTemplate step = new CareTaskStepTemplate();
        step.setCatalog(catalog);
        step.setStepOrder(nextOrder);
        step.setTitle(title.trim());
        step.setInstructions(instructions == null || instructions.isBlank() ? null : instructions.trim());
        step.setEstimatedMinutes(estimatedMinutes != null && estimatedMinutes > 0 ? estimatedMinutes : 5);
        step.setRequirePhoto(requirePhoto);
        return stepTemplateRepository.saveAndFlush(step);
    }

    @Transactional
    public CareTaskStepTemplate updateStepTemplate(
            Long catalogId,
            Long stepId,
            String title,
            String instructions,
            Integer estimatedMinutes,
            boolean requirePhoto
    ) {
        requireSystemCatalog(catalogId);
        if (title == null || title.isBlank()) {
            throw new BusinessRuleException("Tiêu đề bước không được để trống.");
        }
        CareTaskStepTemplate step = stepTemplateRepository.findByIdAndCatalogId(stepId, catalogId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bước mẫu #" + stepId + "."));
        step.setTitle(title.trim());
        step.setInstructions(instructions == null || instructions.isBlank() ? null : instructions.trim());
        step.setEstimatedMinutes(estimatedMinutes != null && estimatedMinutes > 0 ? estimatedMinutes : 5);
        step.setRequirePhoto(requirePhoto);
        return stepTemplateRepository.saveAndFlush(step);
    }

    @Transactional
    public void moveStepTemplate(Long catalogId, Long stepId, String direction) {
        requireSystemCatalog(catalogId);
        List<CareTaskStepTemplate> steps = stepTemplateRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalogId);
        int idx = -1;
        for (int i = 0; i < steps.size(); i++) {
            if (steps.get(i).getId().equals(stepId)) {
                idx = i;
                break;
            }
        }
        if (idx < 0) {
            throw new ResourceNotFoundException("Không tìm thấy bước mẫu cần sắp xếp.");
        }
        int swapIdx = "UP".equalsIgnoreCase(direction) ? idx - 1 : idx + 1;
        if (swapIdx < 0 || swapIdx >= steps.size()) {
            return;
        }
        CareTaskStepTemplate current = steps.get(idx);
        CareTaskStepTemplate neighbor = steps.get(swapIdx);
        steps.set(idx, neighbor);
        steps.set(swapIdx, current);

        // Two-pass save to avoid unique (catalog_id, step_order) collisions
        for (int i = 0; i < steps.size(); i++) {
            steps.get(i).setStepOrder(1000 + i + 1);
        }
        stepTemplateRepository.saveAllAndFlush(steps);
        for (int i = 0; i < steps.size(); i++) {
            steps.get(i).setStepOrder(i + 1);
        }
        stepTemplateRepository.saveAllAndFlush(steps);
    }

    @Transactional
    public void deleteStepTemplate(Long catalogId, Long stepId) {
        requireSystemCatalog(catalogId);
        CareTaskStepTemplate step = stepTemplateRepository.findByIdAndCatalogId(stepId, catalogId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bước mẫu #" + stepId + "."));
        stepTemplateRepository.delete(step);
        stepTemplateRepository.flush();

        List<CareTaskStepTemplate> remaining = stepTemplateRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalogId);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setStepOrder(1000 + i + 1);
        }
        stepTemplateRepository.saveAllAndFlush(remaining);
        for (int i = 0; i < remaining.size(); i++) {
            remaining.get(i).setStepOrder(i + 1);
        }
        stepTemplateRepository.saveAllAndFlush(remaining);
    }

    @Transactional
    public void deleteSystemCatalog(Long adminUserId, Long catalogId) {
        CareTaskCatalog catalog = requireSystemCatalog(catalogId);
        if (catalogRepository.existsByParentCatalogId(catalog.getId())) {
            throw new BusinessRuleException(
                    "Không thể xóa dịch vụ hệ thống \"" + catalog.getName()
                            + "\" vì đang có cửa hàng tùy chỉnh kế thừa từ dịch vụ này. Hãy dùng chức năng Vô hiệu hóa."
            );
        }
        Map<String, Object> before = snapshotCatalog(catalog);
        String name = catalog.getName();
        String code = catalog.getCode();
        try {
            List<CareTaskStepTemplate> steps = stepTemplateRepository.findByCatalogIdOrderByStepOrderAscIdAsc(catalog.getId());
            if (!steps.isEmpty()) {
                stepTemplateRepository.deleteAll(steps);
                stepTemplateRepository.flush();
            }
            catalogRepository.delete(catalog);
            catalogRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException(
                    "Không thể xóa dịch vụ \"" + name + "\" vì đã được sử dụng trong lịch hẹn hoặc lịch chăm sóc. Vui lòng dùng chức năng Vô hiệu hóa."
            );
        }
        auditLogService.recordEvent(
                null,
                adminUserId,
                AuditAction.ADMIN_OTHER,
                "SYSTEM",
                catalogId,
                AuditResult.SUCCESS,
                "Xóa dịch vụ hệ thống \"" + name + "\" (" + code + ").",
                before,
                null
        );
    }

    private CareTaskCatalog requireSystemCatalog(Long catalogId) {
        if (catalogId == null || catalogId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy dịch vụ hệ thống.");
        }
        return catalogRepository.findSystemCatalogById(catalogId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ hệ thống #" + catalogId + "."));
    }

    private Map<String, Object> snapshotCatalog(CareTaskCatalog c) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", c.getId());
        snap.put("code", c.getCode());
        snap.put("name", c.getName());
        snap.put("totalDurationMinutes", c.getDefaultDurationMinutes());
        snap.put("estimatedTotalPrice", c.getBasePrice());
        snap.put("status", c.getStatus() != null ? c.getStatus().name() : null);
        return snap;
    }
}
