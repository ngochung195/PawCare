package com.pawcare.customer;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.customer.dto.CustomerDetailDto;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.dto.CustomerPetDto;
import com.pawcare.customer.dto.CustomerPetForm;
import com.pawcare.customer.dto.CustomerSummaryDto;
import com.pawcare.customer.entity.CustomerStatus;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationMemberRole;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationMemberService;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.security.ActiveOrganizationResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CustomerManagementIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CustomerService customerService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationMemberService organizationMemberService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User shopAOwner;
    private User shopAStaff;
    private User shopBOwner;
    private User existingPlatformUser;

    @BeforeEach
    void setUp() {
        shopAOwner = createUser("cust-owner-a@test.local", "Chủ Shop A", "0901111111");
        shopAStaff = createUser("cust-staff-a@test.local", "Nhân Viên Shop A", "0902222222");
        shopBOwner = createUser("cust-owner-b@test.local", "Chủ Shop B", "0903333333");
        existingPlatformUser = createUser("khach.trung@test.local", "Khách Trùng Email", "0909888777");
    }

    @Test
    void v16MigrationCreatesCustomersUniqueOrgPhoneAndLinksPets() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:v16_customers_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                "sa",
                ""
        );
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        jdbc.execute("CREATE TABLE users (id BIGINT AUTO_INCREMENT PRIMARY KEY, email VARCHAR(150) NOT NULL UNIQUE)");
        jdbc.execute("CREATE TABLE organizations (id BIGINT AUTO_INCREMENT PRIMARY KEY, code VARCHAR(50) NOT NULL UNIQUE)");
        jdbc.execute("CREATE TABLE households (id BIGINT AUTO_INCREMENT PRIMARY KEY, organization_id BIGINT NOT NULL UNIQUE)");
        jdbc.execute("""
                CREATE TABLE pets (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    household_id BIGINT NOT NULL,
                    name VARCHAR(100) NOT NULL,
                    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
                )
                """);

        jdbc.update("INSERT INTO users (id, email) VALUES (1, 'owner@test.local')");
        jdbc.update("INSERT INTO organizations (id, code) VALUES (10, 'HH-000001'), (20, 'PS-000001'), (30, 'PS-000002')");
        jdbc.update("INSERT INTO households (id, organization_id) VALUES (1, 10)");
        jdbc.update("INSERT INTO pets (id, household_id, name, status) VALUES (100, 1, 'Milu', 'ACTIVE')");

        String v16Sql = new ClassPathResource("db/migration/V16__create_customers_and_link_pets.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (String stmt : v16Sql.split(";")) {
            String trimmed = stmt.trim();
            if (!trimmed.isEmpty()) {
                jdbc.execute(trimmed);
            }
        }

        // Backfill verified for existing Household pet
        assertThat(jdbc.queryForObject("SELECT organization_id FROM pets WHERE id = 100", Long.class))
                .isEqualTo(10L);

        // Insert customer in shop 20
        jdbc.update("""
                INSERT INTO customers (organization_id, user_id, full_name, phone, status, created_by)
                VALUES (20, NULL, 'Trần Anh', '0909123456', 'ACTIVE', 1)
                """);

        // Duplicate (organization_id, phone) in shop 20 MUST fail UNIQUE constraint
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO customers (organization_id, user_id, full_name, phone, status, created_by)
                VALUES (20, NULL, 'Trần Anh Trùng', '0909123456', 'ACTIVE', 1)
                """)).isInstanceOf(Exception.class);

        // Same phone in shop 30 MUST succeed
        jdbc.update("""
                INSERT INTO customers (organization_id, user_id, full_name, phone, status, created_by)
                VALUES (30, NULL, 'Trần Anh Shop Khác', '0909123456', 'ACTIVE', 1)
                """);

        // Shop Pet with household_id = NULL linked to customer succeeds
        Long customerId = jdbc.queryForObject("SELECT id FROM customers WHERE organization_id = 20", Long.class);
        jdbc.update("""
                INSERT INTO pets (household_id, organization_id, customer_id, name, status)
                VALUES (NULL, 20, ?, 'Mochi', 'ACTIVE')
                """, customerId);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pets WHERE customer_id = ?", Long.class, customerId))
                .isEqualTo(1L);
    }

    @Test
    void customerWithoutUserDoesNotAutoLinkAndSupportsVerifiedLinkAndMultiplePets() {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "PawCare Salon A");

        // Create Customer with SAME email & phone as existingPlatformUser -> MUST NOT auto-link user_id!
        CustomerForm form = new CustomerForm();
        form.setFullName("Nguyễn Minh Thư");
        form.setPhone(existingPlatformUser.getPhone());
        form.setEmail(existingPlatformUser.getEmail());
        form.setAddress("123 Lê Lợi, Q.1");
        form.setNotes("Khách quen cuối tuần");

        CustomerDetailDto created = customerService.createCustomer(shopAOwner.getId(), shopA.id(), form);
        assertThat(created.linkedUserId()).isNull();
        assertThat(created.hasLinkedUser()).isFalse();
        assertThat(created.status()).isEqualTo(CustomerStatus.ACTIVE);

        // Add 2 Pets to the same Customer
        CustomerPetForm pet1 = new CustomerPetForm();
        pet1.setName("Mochi");
        pet1.setSpecies(PetSpecies.DOG);
        pet1.setBreed("Poodle");
        pet1.setGender(PetGender.FEMALE);
        pet1.setWeightKg(new BigDecimal("4.2"));
        CustomerPetDto savedPet1 = customerService.addPetForCustomer(shopAOwner.getId(), shopA.id(), created.id(), pet1);

        CustomerPetForm pet2 = new CustomerPetForm();
        pet2.setName("Bông");
        pet2.setSpecies(PetSpecies.CAT);
        pet2.setBreed("Anh lông ngắn");
        CustomerPetDto savedPet2 = customerService.addPetForCustomer(shopAOwner.getId(), shopA.id(), created.id(), pet2);

        assertThat(savedPet1.id()).isNotEqualTo(savedPet2.id());

        CustomerDetailDto detailWithPets = customerService.getCustomerDetail(shopAOwner.getId(), shopA.id(), created.id());
        assertThat(detailWithPets.pets()).hasSize(2);
        assertThat(detailWithPets.pets()).extracting(CustomerPetDto::name).containsExactlyInAnyOrder("Mochi", "Bông");

        // Explicit verified user link works
        CustomerDetailDto linked = customerService.linkVerifiedUser(
                shopAOwner.getId(), shopA.id(), created.id(), existingPlatformUser.getId()
        );
        assertThat(linked.hasLinkedUser()).isTrue();
        assertThat(linked.linkedUserId()).isEqualTo(existingPlatformUser.getId());

        // Search & filter by keyword and status
        List<CustomerSummaryDto> found = customerService.searchCustomers(
                shopAOwner.getId(), shopA.id(), CustomerStatus.ACTIVE, "Minh Thư"
        );
        assertThat(found).hasSize(1);
        assertThat(found.get(0).petCount()).isEqualTo(2L);

        // Deactivate & reactivate
        CustomerSummaryDto deactivated = customerService.deactivateCustomer(shopAOwner.getId(), shopA.id(), created.id());
        assertThat(deactivated.status()).isEqualTo(CustomerStatus.INACTIVE);
        assertThat(customerService.searchCustomers(shopAOwner.getId(), shopA.id(), CustomerStatus.ACTIVE, null)).isEmpty();

        CustomerSummaryDto reactivated = customerService.reactivateCustomer(shopAOwner.getId(), shopA.id(), created.id());
        assertThat(reactivated.status()).isEqualTo(CustomerStatus.ACTIVE);
    }

    @Test
    void enforcesUniquePhonePerShopAllowsSamePhoneInDifferentShop() {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Alpha");
        OrganizationSummaryDto shopB = createShop(shopBOwner.getId(), "Shop Beta");

        CustomerForm f1 = new CustomerForm();
        f1.setFullName("Khách Hàng 1");
        f1.setPhone("0901 234 567");
        CustomerDetailDto c1 = customerService.createCustomer(shopAOwner.getId(), shopA.id(), f1);
        assertThat(c1.phone()).isEqualTo("0901234567");

        // Duplicate phone (different formatting) in SAME Shop A -> rejected
        CustomerForm fDup = new CustomerForm();
        fDup.setFullName("Khách Hàng Trùng");
        fDup.setPhone("0901-234-567");
        assertThatThrownBy(() -> customerService.createCustomer(shopAOwner.getId(), shopA.id(), fDup))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đã tồn tại");

        // Same phone in DIFFERENT Shop B -> allowed
        CustomerForm fShopB = new CustomerForm();
        fShopB.setFullName("Khách Hàng Ở Shop B");
        fShopB.setPhone("0901234567");
        CustomerDetailDto cShopB = customerService.createCustomer(shopBOwner.getId(), shopB.id(), fShopB);
        assertThat(cShopB.organizationId()).isEqualTo(shopB.id());
        assertThat(cShopB.phone()).isEqualTo("0901234567");
    }

    @Test
    void blocksCrossOrganizationCustomerAccessAndEnforcesPermissionsOnController() throws Exception {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Isol A");
        OrganizationSummaryDto shopB = createShop(shopBOwner.getId(), "Shop Isol B");
        organizationMemberService.addMember(shopA.id(), shopAStaff.getId(), OrganizationMemberRole.STAFF);

        CustomerForm f1 = new CustomerForm();
        f1.setFullName("Khách Riêng Shop A");
        f1.setPhone("0912345678");
        CustomerDetailDto custA = customerService.createCustomer(shopAOwner.getId(), shopA.id(), f1);

        // 1. Shop B owner CANNOT view, update, or deactivate Shop A's Customer
        assertThatThrownBy(() -> customerService.getCustomerDetail(shopBOwner.getId(), shopB.id(), custA.id()))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> customerService.deactivateCustomer(shopBOwner.getId(), shopB.id(), custA.id()))
                .isInstanceOf(ResourceNotFoundException.class);

        mockMvc.perform(get("/shop/customers/" + custA.id())
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopB.id())
                        .with(user(new CustomUserDetails(shopBOwner))))
                .andExpect(status().isNotFound());

        // 2. SHOP_STAFF (without CUSTOMER_VIEW / CUSTOMER_MANAGE) receives 403 on list & create
        mockMvc.perform(get("/shop/customers")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(shopAStaff))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/shop/customers")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(csrf())
                        .with(user(new CustomUserDetails(shopAStaff)))
                        .param("fullName", "Hack")
                        .param("phone", "0988777666"))
                .andExpect(status().isForbidden());

        // 3. Shop A owner views Customer list & detail cleanly
        mockMvc.perform(get("/shop/customers")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(shopAOwner))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Khách Riêng Shop A")));

        mockMvc.perform(get("/shop/customers/" + custA.id())
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(shopAOwner))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("0912345678")));
    }

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }

    private User createUser(String email, String fullName, String phone) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setPhone(phone);
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.save(u);
    }
}
