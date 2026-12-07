package com.pawcare.admin.service;

import com.pawcare.admin.dto.AdminHouseholdOptionDto;
import com.pawcare.admin.dto.AdminPetDetailDto;
import com.pawcare.admin.dto.AdminPetListItemDto;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.entity.Household;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.pet.entity.OrganizationPetLinkStatus;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetOwnership;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.OrganizationPetLinkRepository;
import com.pawcare.pet.repository.PetOwnershipRepository;
import com.pawcare.pet.repository.PetRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminPetService {

    private static final int MAX_PAGE_SIZE = 50;

    private final PetRepository petRepository;
    private final HouseholdRepository householdRepository;
    private final PetOwnershipRepository petOwnershipRepository;
    private final OrganizationPetLinkRepository organizationPetLinkRepository;

    @Autowired
    public AdminPetService(
            PetRepository petRepository,
            HouseholdRepository householdRepository,
            PetOwnershipRepository petOwnershipRepository,
            OrganizationPetLinkRepository organizationPetLinkRepository
    ) {
        this.petRepository = petRepository;
        this.householdRepository = householdRepository;
        this.petOwnershipRepository = petOwnershipRepository;
        this.organizationPetLinkRepository = organizationPetLinkRepository;
    }

    public AdminPetService(PetRepository petRepository, HouseholdRepository householdRepository) {
        this(petRepository, householdRepository, null, null);
    }

    @Transactional(readOnly = true)
    public Page<AdminPetListItemDto> searchPets(
            String keyword,
            PetSpecies species,
            Long householdId,
            String sortKey,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        Pageable pageable = PageRequest.of(safePage, safeSize, resolveSort(sortKey));
        return petRepository.searchAdminPets(normalizedKeyword, species, householdId, pageable)
                .map(p -> new AdminPetListItemDto(
                        p.getId(),
                        p.getName(),
                        p.getAvatarUrl(),
                        p.getSpecies(),
                        p.getBreed(),
                        p.getGender(),
                        p.getStatus(),
                        p.getHousehold() != null ? p.getHousehold().getId() : null,
                        p.getHousehold() != null
                                ? p.getHousehold().getName()
                                : (p.getOrganization() != null ? p.getOrganization().getName() : "—"),
                        p.getCreatedAt()
                ));
    }

    @Transactional(readOnly = true)
    public List<AdminHouseholdOptionDto> listHouseholdOptions() {
        return householdRepository.findAll(Sort.by(Sort.Direction.ASC, "name", "id")).stream()
                .map(h -> new AdminHouseholdOptionDto(h.getId(), h.getName()))
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminPetDetailDto getPetDetail(Long petId) {
        if (petId == null || petId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy thú cưng.");
        }

        Pet pet = petRepository.findByIdWithAdminDetails(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thú cưng #" + petId + "."));

        String ownerSummary = resolveOwnerSummary(pet);
        List<AdminPetDetailDto.ServicingOrgItem> servicingOrgs = organizationPetLinkRepository == null
                ? List.of()
                : organizationPetLinkRepository.findAllByPetId(pet.getId()).stream()
                .filter(l -> l.getStatus() == OrganizationPetLinkStatus.ACTIVE)
                .map(l -> new AdminPetDetailDto.ServicingOrgItem(
                        l.getOrganization().getId(),
                        l.getOrganization().getCode(),
                        l.getOrganization().getName(),
                        l.getOrganization().getType(),
                        l.getRelationType()
                ))
                .toList();

        return new AdminPetDetailDto(
                pet.getId(),
                pet.getName(),
                pet.getAvatarUrl(),
                pet.getSpecies(),
                pet.getBreed(),
                pet.getGender(),
                pet.getBirthDate(),
                pet.getWeightKg(),
                pet.getCoatColor(),
                pet.getDescription(),
                pet.getStatus(),
                pet.getCreatedAt(),
                pet.getArchivedAt(),
                pet.getHousehold() != null ? pet.getHousehold().getId() : null,
                pet.getHousehold() != null ? pet.getHousehold().getName() : null,
                pet.getHousehold() != null ? pet.getHousehold().getStatus() : null,
                ownerSummary,
                pet.getOrganization() != null ? pet.getOrganization().getId() : null,
                pet.getOrganization() != null ? pet.getOrganization().getName() : null,
                pet.getOrganization() != null ? pet.getOrganization().getType() : null,
                servicingOrgs
        );
    }

    private String resolveOwnerSummary(Pet pet) {
        if (petOwnershipRepository != null) {
            Optional<PetOwnership> primaryOpt = petOwnershipRepository.findActivePrimaryByPetId(pet.getId());
            if (primaryOpt.isPresent()) {
                PetOwnership po = primaryOpt.get();
                return switch (po.getOwnerType()) {
                    case HOUSEHOLD -> "Hộ gia đình: " + (po.getHousehold() != null ? po.getHousehold().getName() : "—");
                    case CUSTOMER -> "Khách hàng: " + (po.getCustomer() != null ? po.getCustomer().getFullName() : "—");
                    case ORGANIZATION -> "Tổ chức: " + (po.getOrganization() != null ? po.getOrganization().getName() : "—");
                };
            }
        }
        if (pet.getHousehold() != null) {
            return "Hộ gia đình: " + pet.getHousehold().getName();
        }
        if (pet.getCustomer() != null) {
            return "Khách hàng: " + pet.getCustomer().getFullName();
        }
        if (pet.getOrganization() != null) {
            return "Tổ chức: " + pet.getOrganization().getName();
        }
        return "Chưa xác định";
    }

    @Transactional
    public Pet createPet(
            Long householdId,
            String name,
            PetSpecies species,
            String breed,
            PetGender gender,
            BigDecimal weightKg,
            String coatColor,
            String description
    ) {
        String cleanName = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (cleanName.isBlank()) {
            throw new BusinessRuleException("Tên thú cưng không được để trống.");
        }
        Household household = householdRepository.findById(householdId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hộ gia đình #" + householdId + "."));
        Pet pet = new Pet();
        pet.setHousehold(household);
        pet.setOrganization(household.getOrganization());
        pet.setName(cleanName);
        pet.setSpecies(species != null ? species : PetSpecies.DOG);
        pet.setBreed(breed == null || breed.isBlank() ? null : breed.trim());
        pet.setGender(gender != null ? gender : PetGender.UNKNOWN);
        pet.setWeightKg(weightKg);
        pet.setCoatColor(coatColor == null || coatColor.isBlank() ? null : coatColor.trim());
        pet.setDescription(description == null || description.isBlank() ? null : description.trim());
        pet.setStatus(PetStatus.ACTIVE);
        return petRepository.saveAndFlush(pet);
    }

    @Transactional
    public void updatePet(
            Long petId,
            String name,
            PetSpecies species,
            String breed,
            PetGender gender,
            BigDecimal weightKg,
            String coatColor,
            String description,
            PetStatus status
    ) {
        Pet pet = petRepository.findById(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thú cưng #" + petId + "."));
        String cleanName = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (cleanName.isBlank()) {
            throw new BusinessRuleException("Tên thú cưng không được để trống.");
        }
        pet.setName(cleanName);
        if (species != null) {
            pet.setSpecies(species);
        }
        pet.setBreed(breed == null || breed.isBlank() ? null : breed.trim());
        if (gender != null) {
            pet.setGender(gender);
        }
        pet.setWeightKg(weightKg);
        pet.setCoatColor(coatColor == null || coatColor.isBlank() ? null : coatColor.trim());
        pet.setDescription(description == null || description.isBlank() ? null : description.trim());
        if (status != null) {
            pet.setStatus(status);
            pet.setArchivedAt(status == PetStatus.ARCHIVED ? Instant.now() : null);
        }
        petRepository.saveAndFlush(pet);
    }

    @Transactional
    public void deletePet(Long petId) {
        Pet pet = petRepository.findById(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thú cưng #" + petId + "."));
        try {
            petRepository.delete(pet);
            petRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException(
                    "Thú cưng \"" + pet.getName() + "\" đã có dữ liệu lịch sử chăm sóc / lịch hẹn nên không thể xóa vĩnh viễn. Vui lòng chuyển sang trạng thái Đã lưu trữ."
            );
        }
    }

    private Sort resolveSort(String sortKey) {
        if (sortKey == null) {
            return Sort.by(Sort.Direction.ASC, "id");
        }
        return switch (sortKey) {
            case "id_desc" -> Sort.by(Sort.Direction.DESC, "id");
            case "name_asc" -> Sort.by(Sort.Direction.ASC, "name").and(Sort.by(Sort.Direction.ASC, "id"));
            case "created_desc" -> Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
            case "created_asc" -> Sort.by(Sort.Direction.ASC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"));
            default -> Sort.by(Sort.Direction.ASC, "id");
        };
    }
}
