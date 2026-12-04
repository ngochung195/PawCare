package com.pawcare.pet.service;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.pet.dto.PetDetailDto;
import com.pawcare.pet.dto.PetForm;
import com.pawcare.pet.dto.PetSummaryDto;
import com.pawcare.pet.entity.OrganizationPetRelationType;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetAccessScope;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetOwnerType;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.HouseholdAccessGuard;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class PetService {

    private final PetRepository petRepository;
    private final HouseholdAccessGuard accessGuard;
    private final PetOwnershipService petOwnershipService;
    private final OrganizationPetLinkService organizationPetLinkService;

    @Autowired
    public PetService(
            PetRepository petRepository,
            HouseholdAccessGuard accessGuard,
            PetOwnershipService petOwnershipService,
            OrganizationPetLinkService organizationPetLinkService
    ) {
        this.petRepository = petRepository;
        this.accessGuard = accessGuard;
        this.petOwnershipService = petOwnershipService;
        this.organizationPetLinkService = organizationPetLinkService;
    }

    public PetService(PetRepository petRepository, HouseholdAccessGuard accessGuard) {
        this(petRepository, accessGuard, null, null);
    }

    public List<PetSummaryDto> listPets(
            Long userId,
            Long householdId,
            PetStatus status,
            PetSpecies species,
            String keyword
    ) {
        accessGuard.requireActiveMember(userId, householdId);
        PetStatus effectiveStatus = status == null ? PetStatus.ACTIVE : status;
        String effectiveKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        return petRepository.searchPets(householdId, effectiveStatus, species, effectiveKeyword)
                .stream()
                .map(PetSummaryDto::from)
                .toList();
    }

    public boolean isHouseholdOwner(Long userId, Long householdId) {
        HouseholdMember member = accessGuard.requireActiveMember(userId, householdId);
        return member.getRole() == HouseholdRole.OWNER;
    }

    public void requireOwnerForHousehold(Long userId, Long householdId) {
        accessGuard.requireOwner(userId, householdId);
    }

    public PetDetailDto getPetDetail(Long userId, Long petId) {
        Pet pet = findPetOrThrow(petId);
        HouseholdMember member = accessGuard.requireActiveMember(userId, pet.getHousehold().getId());
        return PetDetailDto.from(pet, member.getRole() == HouseholdRole.OWNER);
    }

    @Transactional
    public PetDetailDto createPet(Long userId, Long householdId, PetForm form) {
        HouseholdMember owner = accessGuard.requireOwner(userId, householdId);

        Pet pet = new Pet();
        pet.setHousehold(owner.getHousehold());
        applyFormToEntity(form, pet);
        pet.setStatus(PetStatus.ACTIVE);

        Pet saved = petRepository.save(pet);
        if (petOwnershipService != null && saved.getId() != null) {
            petOwnershipService.assignInitialOwnership(saved, PetOwnerType.HOUSEHOLD, owner.getHousehold(), null, null);
        }
        if (organizationPetLinkService != null && saved.getId() != null && owner.getHousehold().getOrganization() != null) {
            organizationPetLinkService.ensureInitialLink(
                    saved,
                    owner.getHousehold().getOrganization(),
                    OrganizationPetRelationType.MANAGED_BY_HOUSEHOLD,
                    PetAccessScope.FULL
            );
        }
        return PetDetailDto.from(saved, true);
    }

    @Transactional
    public PetDetailDto updatePet(Long userId, Long petId, PetForm form) {
        Pet pet = findPetOrThrow(petId);
        accessGuard.requireOwner(userId, pet.getHousehold().getId());

        if (pet.getStatus() == PetStatus.ARCHIVED) {
            throw new BusinessRuleException("Không thể chỉnh sửa hồ sơ thú cưng đang ở trạng thái lưu trữ. Hãy khôi phục trước.");
        }

        applyFormToEntity(form, pet);
        Pet saved = petRepository.save(pet);
        return PetDetailDto.from(saved, true);
    }

    @Transactional
    public void archivePet(Long userId, Long petId) {
        Pet pet = findPetOrThrow(petId);
        accessGuard.requireOwner(userId, pet.getHousehold().getId());

        if (pet.getStatus() == PetStatus.ARCHIVED) {
            throw new BusinessRuleException("Hồ sơ thú cưng này đã được lưu trữ trước đó.");
        }

        pet.setStatus(PetStatus.ARCHIVED);
        pet.setArchivedAt(Instant.now());
        petRepository.save(pet);
    }

    @Transactional
    public void restorePet(Long userId, Long petId) {
        Pet pet = findPetOrThrow(petId);
        accessGuard.requireOwner(userId, pet.getHousehold().getId());

        if (pet.getStatus() == PetStatus.ACTIVE) {
            throw new BusinessRuleException("Hồ sơ thú cưng này hiện đang hoạt động.");
        }

        pet.setStatus(PetStatus.ACTIVE);
        pet.setArchivedAt(null);
        petRepository.save(pet);
    }

    private Pet findPetOrThrow(Long petId) {
        return petRepository.findByIdWithHousehold(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng."));
    }

    private void applyFormToEntity(PetForm form, Pet pet) {
        pet.setName(form.getName().trim());
        pet.setSpecies(form.getSpecies());
        pet.setBreed(form.getBreed());
        pet.setGender(form.getGender() == null ? PetGender.UNKNOWN : form.getGender());
        pet.setBirthDate(form.getBirthDate());
        pet.setWeightKg(form.getWeightKg());
        pet.setCoatColor(form.getCoatColor());
        pet.setDescription(form.getDescription());
        pet.setNotes(form.getNotes());
        pet.setAvatarUrl(form.getAvatarUrl());
    }
}
