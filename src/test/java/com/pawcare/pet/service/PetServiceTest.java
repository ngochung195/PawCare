package com.pawcare.pet.service;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.pet.dto.PetDetailDto;
import com.pawcare.pet.dto.PetForm;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.HouseholdAccessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PetServiceTest {

    @Mock
    private PetRepository petRepository;
    @Mock
    private HouseholdAccessGuard accessGuard;

    private PetService petService;

    @BeforeEach
    void setUp() {
        petService = new PetService(petRepository, accessGuard);
    }

    @Test
    void createPetShouldPersistActivePetForOwner() {
        Household h = new Household();
        h.setId(10L);
        h.setName("Nhà Minh");

        HouseholdMember owner = new HouseholdMember();
        owner.setHousehold(h);
        owner.setRole(HouseholdRole.OWNER);

        PetForm form = new PetForm();
        form.setName("Milo");
        form.setSpecies(PetSpecies.DOG);

        when(accessGuard.requireOwner(1L, 10L)).thenReturn(owner);
        when(petRepository.save(any(Pet.class))).thenAnswer(inv -> {
            Pet p = inv.getArgument(0);
            p.setId(5L);
            return p;
        });

        PetDetailDto created = petService.createPet(1L, 10L, form);

        assertThat(created.id()).isEqualTo(5L);
        assertThat(created.name()).isEqualTo("Milo");
        assertThat(created.status()).isEqualTo(PetStatus.ACTIVE);
        assertThat(created.canManage()).isTrue();
    }

    @Test
    void updatePetShouldRejectArchivedPet() {
        Household h = new Household();
        h.setId(10L);
        Pet archivedPet = new Pet();
        archivedPet.setId(5L);
        archivedPet.setHousehold(h);
        archivedPet.setStatus(PetStatus.ARCHIVED);

        PetForm form = new PetForm();
        form.setName("Milo Updated");
        form.setSpecies(PetSpecies.DOG);

        when(petRepository.findByIdWithHousehold(5L)).thenReturn(Optional.of(archivedPet));

        assertThatThrownBy(() -> petService.updatePet(1L, 5L, form))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void archiveAndRestorePetShouldToggleStatus() {
        Household h = new Household();
        h.setId(10L);
        Pet pet = new Pet();
        pet.setId(5L);
        pet.setHousehold(h);
        pet.setStatus(PetStatus.ACTIVE);

        when(petRepository.findByIdWithHousehold(5L)).thenReturn(Optional.of(pet));

        petService.archivePet(1L, 5L);
        assertThat(pet.getStatus()).isEqualTo(PetStatus.ARCHIVED);
        assertThat(pet.getArchivedAt()).isNotNull();

        petService.restorePet(1L, 5L);
        assertThat(pet.getStatus()).isEqualTo(PetStatus.ACTIVE);
        assertThat(pet.getArchivedAt()).isNull();
        verify(petRepository, org.mockito.Mockito.times(2)).save(pet);
    }
}
