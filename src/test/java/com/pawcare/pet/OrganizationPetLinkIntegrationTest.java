package com.pawcare.pet;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.customer.dto.CustomerDetailDto;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.dto.CustomerPetDto;
import com.pawcare.customer.dto.CustomerPetForm;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.expense.service.ExpenseService;
import com.pawcare.health.service.HealthRecordService;
import com.pawcare.health.service.VaccinationService;
import com.pawcare.household.dto.HouseholdForm;
import com.pawcare.household.dto.HouseholdSummaryDto;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.pet.dto.OrganizationPetLinkDto;
import com.pawcare.pet.dto.PetDetailDto;
import com.pawcare.pet.dto.PetForm;
import com.pawcare.pet.dto.ServiceBasicPetDto;
import com.pawcare.pet.entity.OrganizationPetLink;
import com.pawcare.pet.entity.OrganizationPetLinkStatus;
import com.pawcare.pet.entity.OrganizationPetRelationType;
import com.pawcare.pet.entity.PetAccessScope;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.repository.OrganizationPetLinkRepository;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.pet.service.OrganizationPetLinkService;
import com.pawcare.pet.service.PetService;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OrganizationPetLinkIntegrationTest {

    @Autowired
    private OrganizationPetLinkService linkService;
    @Autowired
    private OrganizationPetLinkRepository linkRepository;
    @Autowired
    private PetService petService;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private HouseholdService householdService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private CustomerService customerService;
    @Autowired
    private HealthRecordService healthRecordService;
    @Autowired
    private VaccinationService vaccinationService;
    @Autowired
    private ExpenseService expenseService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User householdOwner;
    private User shopAOwner;
    private User shopBOwner;

    @BeforeEach
    void setUp() {
        householdOwner = createUser("opl-hh@test.local", "Chủ Hộ Gia Đình");
        shopAOwner = createUser("opl-shopa@test.local", "Chủ Shop A");
        shopBOwner = createUser("opl-shopb@test.local", "Chủ Shop B");
    }

    @Test
    void householdPetCanBeServicedByShopWithoutDuplicatingPetAndEnforcesPrivacyBoundary() {
        // 1. Household creates Pet (auto-linked as MANAGED_BY_HOUSEHOLD + FULL)
        HouseholdSummaryDto household = createHousehold(householdOwner.getId(), "Nhà Bông");
        PetForm pf = new PetForm();
        pf.setName("Milo");
        pf.setSpecies(PetSpecies.DOG);
        pf.setBreed("Corgi");
        pf.setGender(PetGender.MALE);
        pf.setBirthDate(LocalDate.now().minusYears(2).minusMonths(3));
        pf.setWeightKg(new BigDecimal("10.50"));
        pf.setNotes("Ghi chú riêng tư gia đình: không chia sẻ ra ngoài");
        PetDetailDto pet = petService.createPet(householdOwner.getId(), household.id(), pf);
        long petCountBeforeLink = petRepository.count();

        // Household has MANAGED_BY_HOUSEHOLD + FULL link
        List<OrganizationPetLinkDto> initialLinks = linkService.getLinksForHouseholdPet(householdOwner.getId(), pet.id());
        assertThat(initialLinks).hasSize(1);
        assertThat(initialLinks.get(0).relationType()).isEqualTo(OrganizationPetRelationType.MANAGED_BY_HOUSEHOLD);
        assertThat(initialLinks.get(0).accessScope()).isEqualTo(PetAccessScope.FULL);

        // 2. Shop A receives Household Pet for service (NO duplicate Pet created!)
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Spa A");
        ServiceBasicPetDto shopLink = linkService.linkExistingPetToShop(
                shopAOwner.getId(), shopA.id(), pet.id(),
                "Dị ứng xà phòng bạc hà",
                "Sấy gió ấm nhẹ, bé sợ tiếng máy sấy to"
        );

        assertThat(petRepository.count()).isEqualTo(petCountBeforeLink);
        assertThat(shopLink.petId()).isEqualTo(pet.id());
        assertThat(shopLink.relationType()).isEqualTo(OrganizationPetRelationType.SERVICED_BY_SHOP);
        assertThat(shopLink.accessScope()).isEqualTo(PetAccessScope.SERVICE_BASIC);
        assertThat(shopLink.name()).isEqualTo("Milo");
        assertThat(shopLink.breed()).isEqualTo("Corgi");
        assertThat(shopLink.weightKg()).isEqualByComparingTo("10.50");
        assertThat(shopLink.sharedAllergies()).isEqualTo("Dị ứng xà phòng bạc hà");
        assertThat(shopLink.sharedCareNotes()).isEqualTo("Sấy gió ấm nhẹ, bé sợ tiếng máy sấy to");
        assertThat(shopLink.shareVaccinations()).isFalse();

        // Duplicate active link for same (Shop A, Pet) is blocked
        assertThatThrownBy(() -> linkService.linkExistingPetToShop(
                shopAOwner.getId(), shopA.id(), pet.id(), null, null))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đã được liên kết");

        // 3. Privacy boundary: Shop A owner CANNOT access Household private modules
        assertThatThrownBy(() -> healthRecordService.searchRecords(shopAOwner.getId(), pet.id(), null, null, null, null, null))
                .isInstanceOf(AccessDeniedHouseholdException.class);
        assertThatThrownBy(() -> vaccinationService.listVaccinations(shopAOwner.getId(), pet.id(), null))
                .isInstanceOf(AccessDeniedHouseholdException.class);
        assertThatThrownBy(() -> expenseService.searchExpenses(shopAOwner.getId(), household.id(), null, null, null, null, null, null))
                .isInstanceOf(AccessDeniedHouseholdException.class);
        assertThatThrownBy(() -> householdService.getHouseholdDetail(shopAOwner.getId(), household.id()))
                .isInstanceOf(AccessDeniedHouseholdException.class);

        // 4. Household owner controls shared allergies & care notes explicitly
        OrganizationPetLinkDto updatedSharing = linkService.updateSharedPrivacySettings(
                householdOwner.getId(), pet.id(), shopLink.linkId(),
                "Dị ứng tinh dầu tràm",
                "Chỉ dùng dầu tắm dịu nhẹ cho da nhạy cảm",
                true
        );
        assertThat(updatedSharing.sharedAllergies()).isEqualTo("Dị ứng tinh dầu tràm");
        assertThat(updatedSharing.shareVaccinations()).isTrue();

        // Household still manages Pet normally
        pf.setWeightKg(new BigDecimal("11.00"));
        PetDetailDto updatedPet = petService.updatePet(householdOwner.getId(), pet.id(), pf);
        assertThat(updatedPet.weightKg()).isEqualByComparingTo("11.00");
        ServiceBasicPetDto basicView = linkService.getServicedPetBasicProfile(shopAOwner.getId(), shopA.id(), pet.id());
        assertThat(basicView.weightKg()).isEqualByComparingTo("11.00");
        assertThat(basicView.sharedAllergies()).isEqualTo("Dị ứng tinh dầu tràm");
    }

    @Test
    void enforcesCrossShopIsolationAndPreservesHistoryOnUnlink() {
        HouseholdSummaryDto household = createHousehold(householdOwner.getId(), "Nhà Mèo");
        PetForm pf = new PetForm();
        pf.setName("Mimi");
        pf.setSpecies(PetSpecies.CAT);
        pf.setBreed("Anh lông ngắn");
        pf.setGender(PetGender.FEMALE);
        PetDetailDto pet = petService.createPet(householdOwner.getId(), household.id(), pf);

        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Isol A");
        OrganizationSummaryDto shopB = createShop(shopBOwner.getId(), "Shop Isol B");

        ServiceBasicPetDto linkA = linkService.linkExistingPetToShop(
                shopAOwner.getId(), shopA.id(), pet.id(), null, "Cắt móng nhẹ tay"
        );

        // Shop B CANNOT view or unlink Shop A's linked pet
        assertThatThrownBy(() -> linkService.getServicedPetBasicProfile(shopBOwner.getId(), shopB.id(), pet.id()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> linkService.unlinkPetFromShop(shopBOwner.getId(), shopB.id(), linkA.linkId()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(linkService.listServicedPetsForShop(shopBOwner.getId(), shopB.id(), true)).isEmpty();

        // Shop A unlinks Pet -> INACTIVE + endedAt preserved (history NOT deleted)
        ServiceBasicPetDto ended = linkService.unlinkPetFromShop(shopAOwner.getId(), shopA.id(), linkA.linkId());
        assertThat(ended.linkStatus()).isEqualTo(OrganizationPetLinkStatus.INACTIVE);
        assertThat(ended.endedAt()).isNotNull();

        // Active list for Shop A is now empty, but history list still retains the ended link
        assertThat(linkService.listServicedPetsForShop(shopAOwner.getId(), shopA.id(), false)).isEmpty();
        assertThat(linkService.listServicedPetsForShop(shopAOwner.getId(), shopA.id(), true)).hasSize(1);

        // Original Pet & Household link remain completely intact
        assertThat(petRepository.findById(pet.id())).isPresent();
        List<OrganizationPetLink> allPetLinks = linkRepository.findAllByPetId(pet.id());
        assertThat(allPetLinks).hasSize(2);

        // Re-linking later creates a new ACTIVE link without duplicating Pet
        long petCountBeforeRelink = petRepository.count();
        ServiceBasicPetDto relinked = linkService.linkExistingPetToShop(
                shopAOwner.getId(), shopA.id(), pet.id(), "Không", "Quay lại tắm định kỳ"
        );
        assertThat(petRepository.count()).isEqualTo(petCountBeforeRelink);
        assertThat(relinked.linkId()).isNotEqualTo(linkA.linkId());
        assertThat(relinked.linkStatus()).isEqualTo(OrganizationPetLinkStatus.ACTIVE);
    }

    @Test
    void customerPetCreatedInShopAutomaticallyGetsServiceBasicLink() {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Cust Link");

        CustomerForm cf = new CustomerForm();
        cf.setFullName("Nguyễn Minh Anh");
        cf.setPhone("0911222333");
        CustomerDetailDto cust = customerService.createCustomer(shopAOwner.getId(), shopA.id(), cf);

        CustomerPetForm petForm = new CustomerPetForm();
        petForm.setName("Bơ");
        petForm.setSpecies(PetSpecies.DOG);
        petForm.setBreed("Poodle");
        CustomerPetDto savedPet = customerService.addPetForCustomer(shopAOwner.getId(), shopA.id(), cust.id(), petForm);

        ServiceBasicPetDto basic = linkService.getServicedPetBasicProfile(shopAOwner.getId(), shopA.id(), savedPet.id());
        assertThat(basic.relationType()).isEqualTo(OrganizationPetRelationType.SERVICED_BY_SHOP);
        assertThat(basic.accessScope()).isEqualTo(PetAccessScope.SERVICE_BASIC);
        assertThat(basic.name()).isEqualTo("Bơ");
    }

    private HouseholdSummaryDto createHousehold(Long ownerId, String name) {
        HouseholdForm form = new HouseholdForm();
        form.setName(name);
        return householdService.createHousehold(ownerId, form);
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.save(u);
    }
}
