package com.pawcare.pet.service;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.pet.dto.OrganizationPetLinkDto;
import com.pawcare.pet.dto.ServiceBasicPetDto;
import com.pawcare.pet.entity.OrganizationPetLink;
import com.pawcare.pet.entity.OrganizationPetLinkStatus;
import com.pawcare.pet.entity.OrganizationPetRelationType;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetAccessScope;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.OrganizationPetLinkRepository;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.security.OrganizationAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class OrganizationPetLinkService {

    private final OrganizationPetLinkRepository linkRepository;
    private final PetRepository petRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final HouseholdAccessGuard householdAccessGuard;

    public OrganizationPetLinkService(
            OrganizationPetLinkRepository linkRepository,
            PetRepository petRepository,
            OrganizationRepository organizationRepository,
            OrganizationAccessGuard organizationAccessGuard,
            HouseholdAccessGuard householdAccessGuard
    ) {
        this.linkRepository = linkRepository;
        this.petRepository = petRepository;
        this.organizationRepository = organizationRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.householdAccessGuard = householdAccessGuard;
    }

    /**
     * Ensures an initial ACTIVE organization_pet_link exists when a Pet is created.
     * Idempotent: does not create a duplicate if an active link already exists.
     */
    @Transactional
    public OrganizationPetLink ensureInitialLink(
            Pet pet,
            Organization organization,
            OrganizationPetRelationType relationType,
            PetAccessScope accessScope
    ) {
        if (pet == null || pet.getId() == null || organization == null || organization.getId() == null) {
            return null;
        }
        return linkRepository.findActiveByOrganizationIdAndPetId(organization.getId(), pet.getId())
                .orElseGet(() -> {
                    OrganizationPetLink link = new OrganizationPetLink();
                    link.setOrganization(organization);
                    link.setPet(pet);
                    link.setRelationType(relationType);
                    link.setAccessScope(accessScope);
                    link.setStatus(OrganizationPetLinkStatus.ACTIVE);
                    link.setShareVaccinations(accessScope == PetAccessScope.FULL);
                    return linkRepository.saveAndFlush(link);
                });
    }

    /**
     * Links an existing Pet (from a Household or Customer) to a Pet Shop for service delivery
     * WITHOUT duplicating the Pet record. Always enforces SERVICE_BASIC privacy scope.
     */
    @Transactional
    public ServiceBasicPetDto linkExistingPetToShop(
            Long actorUserId,
            Long shopOrganizationId,
            Long petId,
            String sharedAllergies,
            String sharedCareNotes
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, shopOrganizationId, OrganizationType.PET_SHOP, PermissionMatrix.PET_MANAGE
        );

        Organization shop = organizationRepository.findById(shopOrganizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy cửa hàng #" + shopOrganizationId + "."));
        if (shop.getType() != OrganizationType.PET_SHOP) {
            throw new BusinessRuleException("Chỉ cửa hàng thú cưng (PET_SHOP) mới có thể tiếp nhận liên kết dịch vụ.");
        }

        Pet pet = petRepository.findByIdForUpdate(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng #" + petId + "."));
        if (pet.getStatus() != PetStatus.ACTIVE) {
            throw new BusinessRuleException("Không thể liên kết thú cưng đang ở trạng thái lưu trữ.");
        }

        // Prevent duplicate active link for the same (organization, pet)
        if (linkRepository.existsByOrganizationIdAndPetIdAndStatus(
                shopOrganizationId, pet.getId(), OrganizationPetLinkStatus.ACTIVE)) {
            throw new BusinessRuleException("Thú cưng này đã được liên kết đang hoạt động với cửa hàng.");
        }

        OrganizationPetLink link = new OrganizationPetLink();
        link.setOrganization(shop);
        link.setPet(pet);
        link.setRelationType(OrganizationPetRelationType.SERVICED_BY_SHOP);
        link.setAccessScope(PetAccessScope.SERVICE_BASIC);
        link.setStatus(OrganizationPetLinkStatus.ACTIVE);
        link.setSharedAllergies(sharedAllergies);
        link.setSharedCareNotes(sharedCareNotes);
        link.setShareVaccinations(false);

        OrganizationPetLink saved = linkRepository.saveAndFlush(link);
        return ServiceBasicPetDto.from(saved);
    }

    /**
     * Lists Pets linked to the given Pet Shop, returning ONLY privacy-safe SERVICE_BASIC projections.
     */
    public List<ServiceBasicPetDto> listServicedPetsForShop(
            Long actorUserId,
            Long shopOrganizationId,
            boolean includeInactive
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, shopOrganizationId, OrganizationType.PET_SHOP, PermissionMatrix.PET_VIEW
        );

        OrganizationPetLinkStatus filterStatus = includeInactive ? null : OrganizationPetLinkStatus.ACTIVE;
        return linkRepository.findByOrganizationIdAndStatus(shopOrganizationId, filterStatus)
                .stream()
                .map(ServiceBasicPetDto::from)
                .toList();
    }

    /**
     * Fetches the privacy-safe SERVICE_BASIC profile of a Pet actively linked to the given Pet Shop.
     * Strictly enforces tenant isolation (Shop A cannot access Shop B's linked pets).
     */
    public ServiceBasicPetDto getServicedPetBasicProfile(
            Long actorUserId,
            Long shopOrganizationId,
            Long petId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, shopOrganizationId, OrganizationType.PET_SHOP, PermissionMatrix.PET_VIEW
        );

        OrganizationPetLink link = linkRepository.findActiveByOrganizationIdAndPetId(shopOrganizationId, petId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Thú cưng không được liên kết đang hoạt động với cửa hàng hiện tại."
                ));
        return ServiceBasicPetDto.from(link);
    }

    /**
     * Soft-ends a Shop-Pet link when service is no longer provided.
     * Preserves the link record and all Pet/service history (never hard-deletes).
     */
    @Transactional
    public ServiceBasicPetDto unlinkPetFromShop(
            Long actorUserId,
            Long shopOrganizationId,
            Long linkId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, shopOrganizationId, OrganizationType.PET_SHOP, PermissionMatrix.PET_MANAGE
        );

        OrganizationPetLink link = linkRepository.findByIdAndOrganizationId(linkId, shopOrganizationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy liên kết thú cưng thuộc cửa hàng hiện tại."
                ));
        if (link.getRelationType() == OrganizationPetRelationType.MANAGED_BY_HOUSEHOLD) {
            throw new BusinessRuleException("Không thể ngừng liên kết quản lý gốc của hộ gia đình từ cửa hàng.");
        }
        if (link.getStatus() == OrganizationPetLinkStatus.INACTIVE) {
            throw new BusinessRuleException("Liên kết thú cưng này đã ngừng hoạt động trước đó.");
        }

        link.setStatus(OrganizationPetLinkStatus.INACTIVE);
        link.setEndedAt(Instant.now());
        OrganizationPetLink saved = linkRepository.saveAndFlush(link);
        return ServiceBasicPetDto.from(saved);
    }

    /**
     * Controlled Privacy Sharing: Only the Household OWNER can update which allergies,
     * care notes, and vaccination visibility are shared with a linked Pet Shop.
     */
    @Transactional
    public OrganizationPetLinkDto updateSharedPrivacySettings(
            Long actorUserId,
            Long petId,
            Long linkId,
            String sharedAllergies,
            String sharedCareNotes,
            boolean shareVaccinations
    ) {
        Pet pet = petRepository.findByIdWithHousehold(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng thuộc hộ gia đình."));
        householdAccessGuard.requireOwner(actorUserId, pet.getHousehold().getId());

        OrganizationPetLink link = linkRepository.findById(linkId)
                .filter(l -> l.getPet().getId().equals(petId))
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy liên kết cửa hàng của thú cưng này."));

        if (link.getRelationType() != OrganizationPetRelationType.SERVICED_BY_SHOP) {
            throw new BusinessRuleException("Chỉ cấu hình phạm vi chia sẻ cho liên kết dịch vụ của Pet Shop.");
        }
        if (link.getStatus() != OrganizationPetLinkStatus.ACTIVE) {
            throw new BusinessRuleException("Liên kết này đã ngừng hoạt động, không thể cập nhật chia sẻ.");
        }

        link.setSharedAllergies(sharedAllergies);
        link.setSharedCareNotes(sharedCareNotes);
        link.setShareVaccinations(shareVaccinations);
        OrganizationPetLink saved = linkRepository.saveAndFlush(link);
        return OrganizationPetLinkDto.from(saved);
    }

    /**
     * Allows active Household members to inspect all organization links (active & historical) for their Pet.
     */
    public List<OrganizationPetLinkDto> getLinksForHouseholdPet(Long actorUserId, Long petId) {
        Pet pet = petRepository.findByIdWithHousehold(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng thuộc hộ gia đình."));
        householdAccessGuard.requireActiveMember(actorUserId, pet.getHousehold().getId());

        return linkRepository.findAllByPetId(petId)
                .stream()
                .map(OrganizationPetLinkDto::from)
                .toList();
    }
}
