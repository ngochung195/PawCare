package com.pawcare.catalog.service;

import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.dto.CatalogItemForm;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class CareTaskCatalogService {

    private final CareTaskCatalogRepository catalogRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final OrganizationAccessGuard organizationAccessGuard;

    public CareTaskCatalogService(
            CareTaskCatalogRepository catalogRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this.catalogRepository = catalogRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.organizationAccessGuard = organizationAccessGuard;
    }

    public List<CatalogItemDto> searchCatalog(
            Long actorUserId,
            Long organizationId,
            String rawScope,
            CatalogItemStatus status,
            String rawKeyword
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_VIEW
        );

        String scope = normalizeScope(rawScope);
        String keyword = (rawKeyword == null || rawKeyword.isBlank()) ? null : rawKeyword.trim();
        return catalogRepository.searchForOrganization(organizationId, scope, status, keyword)
                .stream()
                .map(CatalogItemDto::from)
                .toList();
    }

    /**
     * Lists active System Catalog items explicitly allowed for Household Care Schedule
     * (organization_id IS NULL, status = ACTIVE, audience_scope IN ('HOUSEHOLD', 'BOTH')).
     */
    public List<CatalogItemDto> listActiveHouseholdCatalogs() {
        return catalogRepository.findActiveHouseholdCatalogs()
                .stream()
                .map(CatalogItemDto::from)
                .toList();
    }

    public CatalogItemDto getCatalogDetail(Long actorUserId, Long organizationId, Long catalogId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_VIEW
        );
        CareTaskCatalog item = catalogRepository.findVisibleByIdForOrganization(catalogId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ trong danh mục của cửa hàng."));
        return CatalogItemDto.from(item);
    }

    @Transactional
    public CatalogItemDto createOrganizationCatalog(Long actorUserId, Long organizationId, CatalogItemForm form) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );
        validateFormValues(form);

        String code = CareTaskCatalog.normalizeCode(form.getCode());
        if (catalogRepository.existsByOrganizationIdAndCodeIgnoreCase(organizationId, code)) {
            throw new BusinessRuleException("Mã dịch vụ " + code + " đã tồn tại trong danh mục cửa hàng.");
        }

        Organization shop = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy cửa hàng #" + organizationId + "."));

        CareTaskCatalog item = new CareTaskCatalog();
        item.setOrganization(shop);
        item.setParentCatalog(null);
        item.setCode(code);
        item.setName(form.getName());
        item.setDescription(form.getDescription());
        item.setDefaultDurationMinutes(form.getDefaultDurationMinutes());
        item.setBasePrice(form.getBasePrice());
        item.setStatus(CatalogItemStatus.ACTIVE);

        return CatalogItemDto.from(catalogRepository.saveAndFlush(item));
    }

    /**
     * Creates a shop-specific customized service derived from a System Catalog item
     * without altering the platform-managed System Catalog.
     */
    @Transactional
    public CatalogItemDto customizeFromSystemCatalog(
            Long actorUserId,
            Long organizationId,
            Long systemCatalogId,
            CatalogItemForm form
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );
        validateFormValues(form);

        CareTaskCatalog systemItem = catalogRepository.findSystemCatalogById(systemCatalogId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ gốc trong Danh mục hệ thống."));

        String code = CareTaskCatalog.normalizeCode(form.getCode());
        if (catalogRepository.existsByOrganizationIdAndCodeIgnoreCase(organizationId, code)) {
            throw new BusinessRuleException("Mã dịch vụ " + code + " đã tồn tại trong danh mục cửa hàng.");
        }

        Organization shop = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy cửa hàng #" + organizationId + "."));

        CareTaskCatalog custom = new CareTaskCatalog();
        custom.setOrganization(shop);
        custom.setParentCatalog(systemItem);
        custom.setCode(code);
        custom.setName(form.getName());
        custom.setDescription(form.getDescription());
        custom.setDefaultDurationMinutes(form.getDefaultDurationMinutes());
        custom.setBasePrice(form.getBasePrice());
        custom.setStatus(CatalogItemStatus.ACTIVE);

        return CatalogItemDto.from(catalogRepository.saveAndFlush(custom));
    }

    @Transactional
    public CatalogItemDto updateOrganizationCatalog(
            Long actorUserId,
            Long organizationId,
            Long catalogId,
            CatalogItemForm form
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );
        validateFormValues(form);

        CareTaskCatalog item = requireOwnedMutableItem(organizationId, catalogId);
        String code = CareTaskCatalog.normalizeCode(form.getCode());
        if (catalogRepository.existsByOrganizationIdAndCodeIgnoreCaseAndIdNot(organizationId, code, item.getId())) {
            throw new BusinessRuleException("Mã dịch vụ " + code + " đã được sử dụng bởi dịch vụ khác trong cửa hàng.");
        }

        item.setCode(code);
        item.setName(form.getName());
        item.setDescription(form.getDescription());
        item.setDefaultDurationMinutes(form.getDefaultDurationMinutes());
        item.setBasePrice(form.getBasePrice());

        return CatalogItemDto.from(catalogRepository.saveAndFlush(item));
    }

    @Transactional
    public CatalogItemDto toggleOrganizationCatalogStatus(Long actorUserId, Long organizationId, Long catalogId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );
        CareTaskCatalog item = requireOwnedMutableItem(organizationId, catalogId);
        item.setStatus(item.getStatus() == CatalogItemStatus.ACTIVE
                ? CatalogItemStatus.INACTIVE
                : CatalogItemStatus.ACTIVE);
        return CatalogItemDto.from(catalogRepository.saveAndFlush(item));
    }

    @Transactional
    public void deleteOrganizationCatalog(Long actorUserId, Long organizationId, Long catalogId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CATALOG_MANAGE
        );
        CareTaskCatalog item = requireOwnedMutableItem(organizationId, catalogId);
        if (catalogRepository.existsByParentCatalogId(item.getId())) {
            throw new BusinessRuleException("Dịch vụ này đang được tham chiếu nên không thể xóa. Vui lòng dùng chức năng Vô hiệu hóa.");
        }
        try {
            catalogRepository.delete(item);
            catalogRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException("Dịch vụ này đang được sử dụng trong lịch hẹn nên không thể xóa. Vui lòng dùng chức năng Vô hiệu hóa.");
        }
    }

    /**
     * Platform-only System Catalog edit guard (strictly restricted to SystemRole.ADMIN).
     */
    @Transactional
    public CatalogItemDto updateSystemCatalog(Long actorUserId, Long systemCatalogId, CatalogItemForm form) {
        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));
        if (actor.getRole() != SystemRole.ADMIN) {
            throw new BusinessRuleException("Chỉ Quản trị viên nền tảng mới có quyền chỉnh sửa Danh mục hệ thống.");
        }
        validateFormValues(form);

        CareTaskCatalog item = catalogRepository.findSystemCatalogById(systemCatalogId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ trong Danh mục hệ thống."));

        String code = CareTaskCatalog.normalizeCode(form.getCode());
        if (catalogRepository.existsByOrganizationIsNullAndCodeIgnoreCaseAndIdNot(code, item.getId())) {
            throw new BusinessRuleException("Mã dịch vụ hệ thống " + code + " đã tồn tại.");
        }

        item.setCode(code);
        item.setName(form.getName());
        item.setDescription(form.getDescription());
        item.setDefaultDurationMinutes(form.getDefaultDurationMinutes());
        item.setBasePrice(form.getBasePrice());
        return CatalogItemDto.from(catalogRepository.saveAndFlush(item));
    }

    @Transactional
    public void deleteSystemCatalog(Long actorUserId, Long systemCatalogId) {
        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));
        if (actor.getRole() != SystemRole.ADMIN) {
            throw new BusinessRuleException("Chỉ Quản trị viên nền tảng mới có quyền xóa Danh mục hệ thống.");
        }
        CareTaskCatalog item = catalogRepository.findSystemCatalogById(systemCatalogId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy dịch vụ trong Danh mục hệ thống."));
        if (catalogRepository.existsByParentCatalogId(item.getId())) {
            throw new BusinessRuleException("Dịch vụ hệ thống này đang được cửa hàng kế thừa sử dụng nên không thể xóa.");
        }
        try {
            catalogRepository.delete(item);
            catalogRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException("Dịch vụ hệ thống này đang được sử dụng nên không thể xóa.");
        }
    }

    private CareTaskCatalog requireOwnedMutableItem(Long organizationId, Long catalogId) {
        if (catalogId == null || catalogId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy dịch vụ.");
        }
        if (catalogRepository.findSystemCatalogById(catalogId).isPresent()) {
            throw new BusinessRuleException(
                    "Không thể chỉnh sửa hoặc xóa trực tiếp dịch vụ thuộc Danh mục hệ thống. Hãy dùng tính năng Tùy chỉnh cho cửa hàng."
            );
        }
        return catalogRepository.findOwnedByIdAndOrganizationId(catalogId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy dịch vụ thuộc cửa hàng hiện tại."
                ));
    }

    private void validateFormValues(CatalogItemForm form) {
        if (form.getDefaultDurationMinutes() == null || form.getDefaultDurationMinutes() <= 0) {
            throw new BusinessRuleException("Thời lượng dịch vụ phải lớn hơn 0 phút.");
        }
        if (form.getBasePrice() == null || form.getBasePrice().compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessRuleException("Giá cơ bản (ước tính) không được âm.");
        }
    }

    private String normalizeScope(String rawScope) {
        if (rawScope == null || rawScope.isBlank()) {
            return "ALL";
        }
        String upper = rawScope.trim().toUpperCase(Locale.ROOT);
        if ("SYSTEM".equals(upper) || "ORGANIZATION".equals(upper)) {
            return upper;
        }
        return "ALL";
    }
}
