package com.pawcare.pet.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.customer.entity.Customer;
import com.pawcare.customer.entity.CustomerStatus;
import com.pawcare.customer.repository.CustomerRepository;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.pet.dto.PetOwnershipDto;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetOwnerType;
import com.pawcare.pet.entity.PetOwnership;
import com.pawcare.pet.repository.PetOwnershipRepository;
import com.pawcare.pet.repository.PetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@Transactional(readOnly = true)
public class PetOwnershipService {

    private final PetOwnershipRepository ownershipRepository;
    private final PetRepository petRepository;
    private final HouseholdRepository householdRepository;
    private final CustomerRepository customerRepository;
    private final OrganizationRepository organizationRepository;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public PetOwnershipService(
            PetOwnershipRepository ownershipRepository,
            PetRepository petRepository,
            HouseholdRepository householdRepository,
            CustomerRepository customerRepository,
            OrganizationRepository organizationRepository,
            AdminAuditLogService auditLogService
    ) {
        this.ownershipRepository = ownershipRepository;
        this.petRepository = petRepository;
        this.householdRepository = householdRepository;
        this.customerRepository = customerRepository;
        this.organizationRepository = organizationRepository;
        this.auditLogService = auditLogService;
    }

    public PetOwnershipService(
            PetOwnershipRepository ownershipRepository,
            PetRepository petRepository,
            HouseholdRepository householdRepository,
            CustomerRepository customerRepository,
            OrganizationRepository organizationRepository
    ) {
        this(ownershipRepository, petRepository, householdRepository, customerRepository, organizationRepository, null);
    }

    public Optional<PetOwnershipDto> getCurrentPrimaryOwner(Long petId) {
        if (petId == null || petId <= 0) {
            return Optional.empty();
        }
        return ownershipRepository.findActivePrimaryByPetId(petId)
                .map(PetOwnershipDto::from);
    }

    public List<PetOwnershipDto> getOwnershipHistory(Long petId) {
        if (petId == null || petId <= 0) {
            return List.of();
        }
        if (!petRepository.existsById(petId)) {
            throw new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng #" + petId + ".");
        }
        return ownershipRepository.findHistoryByPetId(petId)
                .stream()
                .map(PetOwnershipDto::from)
                .toList();
    }

    @Transactional
    public PetOwnershipDto assignInitialOwnership(
            Pet pet,
            PetOwnerType ownerType,
            Household household,
            Customer customer,
            Organization organization
    ) {
        if (pet == null || pet.getId() == null) {
            throw new BusinessRuleException("Hồ sơ thú cưng không hợp lệ để gán quyền sở hữu.");
        }
        validateOwnerTypeAndForeignKeys(ownerType, household, customer, organization);

        if (ownershipRepository.countByPetIdAndPrimaryTrueAndEndAtIsNull(pet.getId()) > 0) {
            throw new BusinessRuleException("Thú cưng này đã có chủ sở hữu chính đang hoạt động. Hãy dùng chức năng chuyển quyền sở hữu.");
        }

        Instant now = Instant.now();
        PetOwnership ownership = new PetOwnership();
        ownership.setPet(pet);
        ownership.setOwnerType(ownerType);
        ownership.setHousehold(household);
        ownership.setCustomer(customer);
        ownership.setOrganization(organization);
        ownership.setPrimary(true);
        ownership.setStartAt(now);
        ownership.setEndAt(null);
        ownership.setCreatedAt(now);

        PetOwnership saved = ownershipRepository.saveAndFlush(ownership);
        return PetOwnershipDto.from(saved);
    }

    @Transactional
    public PetOwnershipDto transferOwnership(Long petId, PetOwnerType newOwnerType, Long targetOwnerId) {
        if (petId == null || petId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng.");
        }
        if (newOwnerType == null || targetOwnerId == null || targetOwnerId <= 0) {
            throw new BusinessRuleException("Thông tin chủ sở hữu mới không hợp lệ.");
        }

        // Lock Pet row to guarantee at most one active Primary Owner during concurrent transfers
        Pet pet = petRepository.findByIdForUpdate(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng #" + petId + "."));

        Household targetHousehold = null;
        Customer targetCustomer = null;
        Organization targetOrganization = null;

        switch (newOwnerType) {
            case HOUSEHOLD -> {
                targetHousehold = householdRepository.findById(targetOwnerId)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hộ gia đình #" + targetOwnerId + "."));
                if (targetHousehold.getStatus() != HouseholdStatus.ACTIVE) {
                    throw new BusinessRuleException("Hộ gia đình nhận quyền sở hữu hiện không ở trạng thái hoạt động.");
                }
            }
            case CUSTOMER -> {
                targetCustomer = customerRepository.findById(targetOwnerId)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng #" + targetOwnerId + "."));
                if (targetCustomer.getStatus() != CustomerStatus.ACTIVE) {
                    throw new BusinessRuleException("Khách hàng nhận quyền sở hữu hiện không ở trạng thái hoạt động.");
                }
                if (targetCustomer.getOrganization().getStatus() != OrganizationStatus.ACTIVE) {
                    throw new BusinessRuleException("Cửa hàng quản lý khách hàng này hiện không ở trạng thái hoạt động.");
                }
            }
            case ORGANIZATION -> {
                targetOrganization = organizationRepository.findById(targetOwnerId)
                        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tổ chức #" + targetOwnerId + "."));
                if (targetOrganization.getStatus() != OrganizationStatus.ACTIVE) {
                    throw new BusinessRuleException("Tổ chức nhận quyền sở hữu hiện không ở trạng thái hoạt động.");
                }
            }
        }

        validateOwnerTypeAndForeignKeys(newOwnerType, targetHousehold, targetCustomer, targetOrganization);

        Instant now = Instant.now();
        List<PetOwnership> activePrimaries = ownershipRepository.findAllActivePrimaryByPetId(pet.getId());
        Map<String, Object> beforeSnap = activePrimaries.isEmpty() ? null : snapshotOwnership(activePrimaries.get(0));
        Long previousOrgId = pet.getOrganization() != null ? pet.getOrganization().getId() : null;
        for (PetOwnership existing : activePrimaries) {
            if (existing.getOwnerType() == newOwnerType && targetOwnerId.equals(existing.resolveOwnerId())) {
                throw new BusinessRuleException("Thú cưng hiện đã thuộc quyền sở hữu của chủ này rồi.");
            }
            // Close previous ownership record without deleting history
            existing.setEndAt(now);
            ownershipRepository.saveAndFlush(existing);
        }

        PetOwnership nextOwnership = new PetOwnership();
        nextOwnership.setPet(pet);
        nextOwnership.setOwnerType(newOwnerType);
        nextOwnership.setHousehold(targetHousehold);
        nextOwnership.setCustomer(targetCustomer);
        nextOwnership.setOrganization(targetOrganization);
        nextOwnership.setPrimary(true);
        nextOwnership.setStartAt(now);
        nextOwnership.setEndAt(null);
        nextOwnership.setCreatedAt(now);
        PetOwnership savedOwnership = ownershipRepository.saveAndFlush(nextOwnership);

        // Sync pet reference columns cleanly without altering Pet ID or historical care/health/expense records
        switch (newOwnerType) {
            case HOUSEHOLD -> {
                pet.setHousehold(targetHousehold);
                pet.setCustomer(null);
                if (targetHousehold.getOrganization() != null) {
                    pet.setOrganization(targetHousehold.getOrganization());
                }
            }
            case CUSTOMER -> {
                pet.setHousehold(null);
                pet.setCustomer(targetCustomer);
                pet.setOrganization(targetCustomer.getOrganization());
            }
            case ORGANIZATION -> {
                pet.setHousehold(null);
                pet.setCustomer(null);
                pet.setOrganization(targetOrganization);
            }
        }
        petRepository.saveAndFlush(pet);

        if (auditLogService != null) {
            Long auditOrgId = pet.getOrganization() != null ? pet.getOrganization().getId() : previousOrgId;
            auditLogService.recordEvent(
                    auditOrgId,
                    null,
                    AuditAction.PET_OWNERSHIP_CHANGED,
                    "PET",
                    pet.getId(),
                    AuditResult.SUCCESS,
                    "Chuyển quyền sở hữu thú cưng " + pet.getName() + " sang " + newOwnerType.name() + " #" + targetOwnerId + ".",
                    beforeSnap,
                    snapshotOwnership(savedOwnership)
            );
        }

        return PetOwnershipDto.from(savedOwnership);
    }

    private Map<String, Object> snapshotOwnership(PetOwnership ownership) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("petId", ownership.getPet() != null ? ownership.getPet().getId() : null);
        snap.put("petName", ownership.getPet() != null ? ownership.getPet().getName() : null);
        snap.put("ownerType", ownership.getOwnerType() != null ? ownership.getOwnerType().name() : null);
        snap.put("ownerId", ownership.resolveOwnerId());
        snap.put("primary", ownership.isPrimary());
        return snap;
    }

    private void validateOwnerTypeAndForeignKeys(
            PetOwnerType ownerType,
            Household household,
            Customer customer,
            Organization organization
    ) {
        if (ownerType == null) {
            throw new BusinessRuleException("Loại chủ sở hữu thú cưng không được để trống.");
        }
        boolean valid = switch (ownerType) {
            case HOUSEHOLD -> household != null && customer == null && organization == null;
            case CUSTOMER -> customer != null && household == null && organization == null;
            case ORGANIZATION -> organization != null && household == null && customer == null;
        };
        if (!valid) {
            throw new BusinessRuleException("Loại chủ sở hữu không khớp với khóa ngoại tương ứng.");
        }
    }
}
