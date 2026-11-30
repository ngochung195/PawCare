package com.pawcare.pet.repository;

import com.pawcare.config.JpaAuditingConfig;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Import(JpaAuditingConfig.class)
@ActiveProfiles("test")
class PetRepositoryTest {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private PetRepository petRepository;

    @Test
    void shouldSearchAndFilterPetsStrictlyWithinHousehold() {
        User owner = new User();
        owner.setEmail("owner@petrepo.test");
        owner.setFullName("Owner");
        owner.setPasswordHash("hashed");
        owner.setRole(SystemRole.USER);
        owner.setStatus(UserStatus.ACTIVE);
        owner = userRepository.saveAndFlush(owner);

        Household hhA = createHousehold("Nhà A", owner);
        Household hhB = createHousehold("Nhà B", owner);

        savePet(hhA, "Milo", PetSpecies.DOG, "Corgi", "Vàng", PetStatus.ACTIVE);
        savePet(hhA, "Luna", PetSpecies.CAT, "Anh lông ngắn", "Xám", PetStatus.ACTIVE);
        savePet(hhA, "Oldie", PetSpecies.DOG, "Poodle", "Trắng", PetStatus.ARCHIVED);
        savePet(hhB, "Milo B", PetSpecies.DOG, "Corgi", "Vàng", PetStatus.ACTIVE);

        List<Pet> activeInA = petRepository.searchPets(hhA.getId(), PetStatus.ACTIVE, null, null);
        assertThat(activeInA).extracting(Pet::getName).containsExactlyInAnyOrder("Milo", "Luna");

        List<Pet> dogsMatchingCorgiInA = petRepository.searchPets(hhA.getId(), PetStatus.ACTIVE, PetSpecies.DOG, "corgi");
        assertThat(dogsMatchingCorgiInA).extracting(Pet::getName).containsExactly("Milo");

        List<Pet> archivedInA = petRepository.searchPets(hhA.getId(), PetStatus.ARCHIVED, null, null);
        assertThat(archivedInA).extracting(Pet::getName).containsExactly("Oldie");
    }

    private Household createHousehold(String name, User owner) {
        Household h = new Household();
        h.setName(name);
        h.setStatus(HouseholdStatus.ACTIVE);
        h.setCreatedBy(owner);
        return householdRepository.saveAndFlush(h);
    }

    private void savePet(Household h, String name, PetSpecies species, String breed, String color, PetStatus status) {
        Pet p = new Pet();
        p.setHousehold(h);
        p.setName(name);
        p.setSpecies(species);
        p.setBreed(breed);
        p.setGender(PetGender.MALE);
        p.setCoatColor(color);
        p.setWeightKg(new BigDecimal("6.50"));
        p.setStatus(status);
        petRepository.saveAndFlush(p);
    }
}
