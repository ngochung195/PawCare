package com.pawcare.admin.service;

import com.pawcare.admin.dto.AdminHouseholdOptionDto;
import com.pawcare.admin.dto.AdminPetDetailDto;
import com.pawcare.admin.dto.AdminPetListItemDto;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.repository.PetRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminPetService {

    private static final int MAX_PAGE_SIZE = 50;

    private final PetRepository petRepository;
    private final HouseholdRepository householdRepository;

    public AdminPetService(PetRepository petRepository, HouseholdRepository householdRepository) {
        this.petRepository = petRepository;
        this.householdRepository = householdRepository;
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
                        p.getHousehold().getId(),
                        p.getHousehold().getName(),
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

        Pet pet = petRepository.findByIdWithHousehold(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy thú cưng #" + petId + "."));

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
                pet.getHousehold().getId(),
                pet.getHousehold().getName(),
                pet.getHousehold().getStatus()
        );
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
