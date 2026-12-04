package com.pawcare.pet;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.customer.dto.CustomerDetailDto;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.dto.CustomerPetDto;
import com.pawcare.customer.dto.CustomerPetForm;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.health.entity.HealthRecord;
import com.pawcare.health.entity.HealthRecordType;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.household.dto.HouseholdForm;
import com.pawcare.household.dto.HouseholdSummaryDto;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.pet.dto.PetDetailDto;
import com.pawcare.pet.dto.PetForm;
import com.pawcare.pet.dto.PetOwnershipDto;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetOwnerType;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetOwnershipRepository;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.pet.service.PetOwnershipService;
import com.pawcare.pet.service.PetService;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PetOwnershipIntegrationTest {

    @Autowired
    private PetOwnershipService petOwnershipService;
    @Autowired
    private PetOwnershipRepository petOwnershipRepository;
    @Autowired
    private PetService petService;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private HouseholdService householdService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private CustomerService customerService;
    @Autowired
    private HealthRecordRepository healthRecordRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerUser;

    @BeforeEach
    void setUp() {
        ownerUser = new User();
        ownerUser.setEmail("po-owner@test.local");
        ownerUser.setPasswordHash(passwordEncoder.encode("Password123!"));
        ownerUser.setFullName("Chủ Sở Hữu Pet");
        ownerUser.setRole(SystemRole.USER);
        ownerUser.setStatus(UserStatus.ACTIVE);
        ownerUser = userRepository.save(ownerUser);
    }

    @Test
    void v17MigrationBackfillsExistingPetsAndEnforcesCheckAndUniqueActivePrimary() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:v17_pet_ownerships_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa",
                ""
        );
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        jdbc.execute("CREATE TABLE organizations (id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(50) NOT NULL UNIQUE)");
        jdbc.execute("CREATE TABLE households (id BIGINT AUTO_INCREMENT PRIMARY KEY, organization_id BIGINT NOT NULL UNIQUE)");
        jdbc.execute("CREATE TABLE customers (id BIGINT AUTO_INCREMENT PRIMARY KEY, organization_id BIGINT NOT NULL)");
        jdbc.execute("""
                CREATE TABLE pets (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    household_id BIGINT NULL,
                    organization_id BIGINT NULL,
                    customer_id BIGINT NULL,
                    name VARCHAR(100) NOT NULL,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbc.update("INSERT INTO organizations (id, code) VALUES (10, 'HH-000001'), (20, 'PS-PETSPA')");
        jdbc.update("INSERT INTO households (id, organization_id) VALUES (1, 10)");
        jdbc.update("INSERT INTO customers (id, organization_id) VALUES (50, 20)");
        jdbc.update("INSERT INTO pets (id, household_id, organization_id, customer_id, name) VALUES (100, 1, 10, NULL, 'Kẹo')");
        jdbc.update("INSERT INTO pets (id, household_id, organization_id, customer_id, name) VALUES (101, NULL, 20, 50, 'Mochi')");

        String v17Sql = new ClassPathResource("db/migration/V17__create_pet_ownerships_and_backfill.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (String stmt : v17Sql.split(";")) {
            String trimmed = stmt.trim();
            if (!trimmed.isEmpty()) {
                jdbc.execute(trimmed);
            }
        }

        // 1. Both existing Household & Customer pets backfilled cleanly without altering pets
        assertThat(jdbc.queryForObject("SELECT owner_type FROM pet_ownerships WHERE pet_id = 100", String.class))
                .isEqualTo("HOUSEHOLD");
        assertThat(jdbc.queryForObject("SELECT owner_type FROM pet_ownerships WHERE pet_id = 101", String.class))
                .isEqualTo("CUSTOMER");
        assertThat(jdbc.queryForObject("SELECT household_id FROM pets WHERE id = 100", Long.class))
                .isEqualTo(1L);

        // 2. CHECK constraint rejects mismatched owner_type vs FK
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO pet_ownerships (pet_id, owner_type, household_id, customer_id, organization_id, is_primary)
                VALUES (100, 'HOUSEHOLD', NULL, 50, NULL, FALSE)
                """)).isInstanceOf(Exception.class);

        // 3. UNIQUE constraint blocks two active primary owners for same pet
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO pet_ownerships (pet_id, owner_type, household_id, customer_id, organization_id, is_primary, end_at)
                VALUES (100, 'ORGANIZATION', NULL, NULL, 20, TRUE, NULL)
                """)).isInstanceOf(Exception.class);

        // 4. Closing previous active primary allows inserting a new active primary owner
        jdbc.update("UPDATE pet_ownerships SET end_at = CURRENT_TIMESTAMP WHERE pet_id = 100 AND end_at IS NULL");
        jdbc.update("""
                INSERT INTO pet_ownerships (pet_id, owner_type, household_id, customer_id, organization_id, is_primary, end_at)
                VALUES (100, 'ORGANIZATION', NULL, NULL, 20, TRUE, NULL)
                """);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pet_ownerships WHERE pet_id = 100", Long.class))
                .isEqualTo(2L);
    }

    @Test
    void supportsHouseholdCustomerAndOrganizationOwnersAndPreservesFullTransferHistory() {
        HouseholdForm hhForm = new HouseholdForm();
        hhForm.setName("Nhà Gia Đình A");
        HouseholdSummaryDto household = householdService.createHousehold(ownerUser.getId(), hhForm);

        CreateOrganizationRequest shopReq = new CreateOrganizationRequest();
        shopReq.setName("Pet Salon Test");
        shopReq.setType(OrganizationType.PET_SHOP);
        OrganizationSummaryDto shop = organizationService.createOrganization(ownerUser.getId(), shopReq);
        Organization shopEntity = organizationRepository.findById(shop.id()).orElseThrow();

        CustomerForm custForm = new CustomerForm();
        custForm.setFullName("Trần Thị Khách");
        custForm.setPhone("0909888111");
        CustomerDetailDto customer = customerService.createCustomer(ownerUser.getId(), shop.id(), custForm);

        // 1. Household Pet auto-gets HOUSEHOLD primary ownership
        PetForm petForm = new PetForm();
        petForm.setName("Kiki");
        petForm.setSpecies(PetSpecies.DOG);
        petForm.setGender(PetGender.MALE);
        PetDetailDto hhPet = petService.createPet(ownerUser.getId(), household.id(), petForm);

        PetOwnershipDto initialOwner = petOwnershipService.getCurrentPrimaryOwner(hhPet.id()).orElseThrow();
        assertThat(initialOwner.ownerType()).isEqualTo(PetOwnerType.HOUSEHOLD);
        assertThat(initialOwner.ownerId()).isEqualTo(household.id());
        assertThat(initialOwner.isActive()).isTrue();

        // 2. Customer Pet auto-gets CUSTOMER primary ownership
        CustomerPetForm cPetForm = new CustomerPetForm();
        cPetForm.setName("Mochi");
        cPetForm.setSpecies(PetSpecies.CAT);
        CustomerPetDto custPet = customerService.addPetForCustomer(ownerUser.getId(), shop.id(), customer.id(), cPetForm);

        PetOwnershipDto custPetOwner = petOwnershipService.getCurrentPrimaryOwner(custPet.id()).orElseThrow();
        assertThat(custPetOwner.ownerType()).isEqualTo(PetOwnerType.CUSTOMER);
        assertThat(custPetOwner.ownerId()).isEqualTo(customer.id());

        // 3. Organization-owned Pet
        Pet orgPet = new Pet();
        orgPet.setOrganization(shopEntity);
        orgPet.setName("Bánh Mì");
        orgPet.setSpecies(PetSpecies.DOG);
        orgPet.setGender(PetGender.MALE);
        orgPet.setStatus(PetStatus.ACTIVE);
        orgPet = petRepository.saveAndFlush(orgPet);
        PetOwnershipDto orgOwner = petOwnershipService.assignInitialOwnership(
                orgPet, PetOwnerType.ORGANIZATION, null, null, shopEntity
        );
        assertThat(orgOwner.ownerType()).isEqualTo(PetOwnerType.ORGANIZATION);
        assertThat(orgOwner.ownerId()).isEqualTo(shop.id());

        // 4. Transfer hhPet: HOUSEHOLD -> CUSTOMER -> ORGANIZATION -> HOUSEHOLD
        PetOwnershipDto step2 = petOwnershipService.transferOwnership(hhPet.id(), PetOwnerType.CUSTOMER, customer.id());
        assertThat(step2.ownerType()).isEqualTo(PetOwnerType.CUSTOMER);

        PetOwnershipDto step3 = petOwnershipService.transferOwnership(hhPet.id(), PetOwnerType.ORGANIZATION, shop.id());
        assertThat(step3.ownerType()).isEqualTo(PetOwnerType.ORGANIZATION);

        PetOwnershipDto step4 = petOwnershipService.transferOwnership(hhPet.id(), PetOwnerType.HOUSEHOLD, household.id());
        assertThat(step4.ownerType()).isEqualTo(PetOwnerType.HOUSEHOLD);

        // History preserves all 4 records; exactly 1 active primary owner
        List<PetOwnershipDto> history = petOwnershipService.getOwnershipHistory(hhPet.id());
        assertThat(history).hasSize(4);
        assertThat(history.stream().filter(PetOwnershipDto::isActive).count()).isEqualTo(1L);
        assertThat(history.stream().filter(h -> !h.isActive()).count()).isEqualTo(3L);
        assertThat(petOwnershipRepository.countByPetIdAndPrimaryTrueAndEndAtIsNull(hhPet.id())).isEqualTo(1L);
    }

    @Test
    void rejectsInvalidTransfersDuplicatePrimaryAndPreservesOldPetHealthData() {
        HouseholdForm hhForm = new HouseholdForm();
        hhForm.setName("Nhà An Bình");
        HouseholdSummaryDto household = householdService.createHousehold(ownerUser.getId(), hhForm);

        CreateOrganizationRequest shopReq = new CreateOrganizationRequest();
        shopReq.setName("Shop Bảo Toàn");
        shopReq.setType(OrganizationType.PET_SHOP);
        OrganizationSummaryDto shop = organizationService.createOrganization(ownerUser.getId(), shopReq);

        CustomerForm custForm = new CustomerForm();
        custForm.setFullName("Khách Đã Khóa");
        custForm.setPhone("0909777222");
        CustomerDetailDto inactiveCustomer = customerService.createCustomer(ownerUser.getId(), shop.id(), custForm);
        customerService.deactivateCustomer(ownerUser.getId(), shop.id(), inactiveCustomer.id());

        PetForm petForm = new PetForm();
        petForm.setName("Milu");
        petForm.setSpecies(PetSpecies.DOG);
        PetDetailDto petDto = petService.createPet(ownerUser.getId(), household.id(), petForm);
        Pet petEntity = petRepository.findById(petDto.id()).orElseThrow();

        // Attach a HealthRecord before ownership transfer
        HealthRecord hr = new HealthRecord();
        hr.setHousehold(petEntity.getHousehold());
        hr.setPet(petEntity);
        hr.setCreatedBy(ownerUser);
        hr.setRecordType(HealthRecordType.VET_VISIT);
        hr.setTitle("Khám tổng quát định kỳ");
        hr.setDescription("Sức khỏe bình thường trước khi chuyển chủ.");
        hr.setVisitDate(LocalDate.now());
        hr = healthRecordRepository.saveAndFlush(hr);

        // 1. Cannot transfer to SAME current owner
        assertThatThrownBy(() -> petOwnershipService.transferOwnership(petDto.id(), PetOwnerType.HOUSEHOLD, household.id()))
                .isInstanceOf(BusinessRuleException.class);

        // 2. Cannot transfer to INACTIVE Customer
        assertThatThrownBy(() -> petOwnershipService.transferOwnership(petDto.id(), PetOwnerType.CUSTOMER, inactiveCustomer.id()))
                .isInstanceOf(BusinessRuleException.class);

        // 3. Cannot assign a second active primary owner directly
        Organization shopEntity = organizationRepository.findById(shop.id()).orElseThrow();
        assertThatThrownBy(() -> petOwnershipService.assignInitialOwnership(
                petEntity, PetOwnerType.ORGANIZATION, null, null, shopEntity))
                .isInstanceOf(BusinessRuleException.class);

        // 4. Valid transfer to Organization preserves Pet ID and HealthRecord intact
        petOwnershipService.transferOwnership(petDto.id(), PetOwnerType.ORGANIZATION, shop.id());
        assertThat(healthRecordRepository.findById(hr.getId())).isPresent();
        assertThat(healthRecordRepository.findById(hr.getId()).orElseThrow().getPet().getId()).isEqualTo(petDto.id());
    }
}
