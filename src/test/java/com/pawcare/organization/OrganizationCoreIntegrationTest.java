package com.pawcare.organization;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.dto.HouseholdForm;
import com.pawcare.household.dto.HouseholdSummaryDto;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.household.service.HouseholdService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.organization.service.OrganizationService;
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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class OrganizationCoreIntegrationTest {

    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private HouseholdService householdService;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository householdMemberRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ownerOne;
    private User ownerTwo;

    @BeforeEach
    void setUp() {
        ownerOne = createUser("org-owner1@test.local", "Chủ Một");
        ownerTwo = createUser("org-owner2@test.local", "Chủ Hai");
    }

    @Test
    void createHouseholdOrganizationCreatesOneToOneHouseholdAndOwnerMembership() {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName("  Gia   đình   Bông  ");
        req.setType(OrganizationType.HOUSEHOLD);
        req.setDescription("Hộ gia đình chăm sóc cún");

        OrganizationSummaryDto summary = organizationService.createOrganization(ownerOne.getId(), req);

        assertThat(summary.id()).isNotNull();
        assertThat(summary.name()).isEqualTo("Gia đình Bông");
        assertThat(summary.type()).isEqualTo(OrganizationType.HOUSEHOLD);
        assertThat(summary.status()).isEqualTo(OrganizationStatus.ACTIVE);
        assertThat(summary.ownerUserId()).isEqualTo(ownerOne.getId());
        assertThat(summary.householdId()).isNotNull();

        Household household = householdRepository.findById(summary.householdId()).orElseThrow();
        assertThat(household.getOrganization().getId()).isEqualTo(summary.id());
        assertThat(householdRepository.findByOrganizationId(summary.id())).isPresent();

        HouseholdMember membership = householdMemberRepository
                .findActiveMembership(household.getId(), ownerOne.getId(), MemberStatus.ACTIVE)
                .orElseThrow();
        assertThat(membership.getRole()).isEqualTo(HouseholdRole.OWNER);
    }

    @Test
    void createPetShopOrganizationDefaultsToActiveAndDoesNotCreateHousehold() {
        long householdCountBefore = householdRepository.count();

        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setCode("paw-spa-01");
        req.setName("PawCare Spa Quận 1");
        req.setType(OrganizationType.PET_SHOP);
        req.setPhone("0901234567");
        req.setEmail("spa@pawcare.local");
        req.setAddress("123 Lê Lợi, TP.HCM");

        OrganizationSummaryDto summary = organizationService.createOrganization(ownerOne.getId(), req);

        assertThat(summary.id()).isNotNull();
        assertThat(summary.code()).isEqualTo("PAW-SPA-01");
        assertThat(summary.type()).isEqualTo(OrganizationType.PET_SHOP);
        assertThat(summary.status()).isEqualTo(OrganizationStatus.ACTIVE);
        assertThat(summary.ownerUserId()).isEqualTo(ownerOne.getId());
        assertThat(summary.householdId()).isNull();

        assertThat(householdRepository.count()).isEqualTo(householdCountBefore);
        assertThat(householdRepository.findByOrganizationId(summary.id())).isEmpty();
    }

    @Test
    void duplicateValidationEnforcesUniqueCodeAndOwnerTypeNormalizedName() {
        CreateOrganizationRequest first = new CreateOrganizationRequest();
        first.setCode("SHOP-ALPHA");
        first.setName("Meo Meo Spa");
        first.setType(OrganizationType.PET_SHOP);
        organizationService.createOrganization(ownerOne.getId(), first);

        // 1. Duplicate code globally (case-insensitive) -> rejected
        CreateOrganizationRequest dupCode = new CreateOrganizationRequest();
        dupCode.setCode("shop-alpha");
        dupCode.setName("Tên Khác");
        dupCode.setType(OrganizationType.PET_SHOP);
        assertThatThrownBy(() -> organizationService.createOrganization(ownerTwo.getId(), dupCode))
                .isInstanceOf(BusinessRuleException.class);

        // 2. Same owner + same type + same normalized name (case & extra spaces) -> rejected
        CreateOrganizationRequest dupOwnerName = new CreateOrganizationRequest();
        dupOwnerName.setName("  meo   MEO   spa ");
        dupOwnerName.setType(OrganizationType.PET_SHOP);
        assertThatThrownBy(() -> organizationService.createOrganization(ownerOne.getId(), dupOwnerName))
                .isInstanceOf(BusinessRuleException.class);

        // 3. Different owner with same name & same type -> ALLOWED
        CreateOrganizationRequest otherOwnerSameName = new CreateOrganizationRequest();
        otherOwnerSameName.setName("Meo Meo Spa");
        otherOwnerSameName.setType(OrganizationType.PET_SHOP);
        OrganizationSummaryDto ownerTwoShop = organizationService.createOrganization(ownerTwo.getId(), otherOwnerSameName);
        assertThat(ownerTwoShop.id()).isNotNull();

        // 4. Same owner + same name + DIFFERENT type (HOUSEHOLD vs PET_SHOP) -> ALLOWED
        CreateOrganizationRequest sameOwnerDiffType = new CreateOrganizationRequest();
        sameOwnerDiffType.setName("Meo Meo Spa");
        sameOwnerDiffType.setType(OrganizationType.HOUSEHOLD);
        OrganizationSummaryDto ownerOneHousehold = organizationService.createOrganization(ownerOne.getId(), sameOwnerDiffType);
        assertThat(ownerOneHousehold.householdId()).isNotNull();

        // 5. Future unimplemented types (VETERINARY / PET_RETAIL / PET_BOARDING) -> rejected in current phase
        CreateOrganizationRequest futureType = new CreateOrganizationRequest();
        futureType.setName("Phòng khám thú y A");
        futureType.setType(OrganizationType.VETERINARY);
        assertThatThrownBy(() -> organizationService.createOrganization(ownerOne.getId(), futureType))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void householdServiceLifecycleSynchronizesOneToOneOrganization() {
        HouseholdForm form = new HouseholdForm();
        form.setName("Nhà Cún Xinh");
        form.setDescription("Mô tả");

        HouseholdSummaryDto created = householdService.createHousehold(ownerOne.getId(), form);
        Household hh = householdRepository.findById(created.id()).orElseThrow();
        Long orgId = hh.getOrganization().getId();

        assertThat(organizationRepository.findById(orgId).orElseThrow().getStatus())
                .isEqualTo(OrganizationStatus.ACTIVE);

        householdService.lockHousehold(ownerOne.getId(), hh.getId());
        assertThat(organizationRepository.findById(orgId).orElseThrow().getStatus())
                .isEqualTo(OrganizationStatus.LOCKED);

        householdService.unlockHousehold(ownerOne.getId(), hh.getId());
        assertThat(organizationRepository.findById(orgId).orElseThrow().getStatus())
                .isEqualTo(OrganizationStatus.ACTIVE);

        householdService.deleteHousehold(ownerOne.getId(), hh.getId());
        Organization archivedOrg = organizationRepository.findById(orgId).orElseThrow();
        assertThat(archivedOrg.getStatus()).isEqualTo(OrganizationStatus.ARCHIVED);
        assertThat(archivedOrg.getArchivedAt()).isNotNull();
    }

    @Test
    void v10MigrationBackfillsExistingHouseholdsPreservingIdsAndStatuses() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:pawcare_v10_backfill_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
                "sa",
                ""
        );
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        // Simulate pre-V10 schema (users + households without organization_id)
        jdbc.execute("""
                CREATE TABLE users (
                    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    email VARCHAR(190) NOT NULL UNIQUE
                )
                """);
        jdbc.execute("""
                CREATE TABLE households (
                    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                    name VARCHAR(120) NOT NULL,
                    description VARCHAR(500) NULL,
                    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
                    created_by BIGINT NOT NULL,
                    archived_at TIMESTAMP NULL,
                    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbc.update("INSERT INTO users (id, email) VALUES (1, 'u1@test.local'), (2, 'u2@test.local')");
        jdbc.update("INSERT INTO households (id, name, status, created_by) VALUES (10, 'CozyHouse', 'ACTIVE', 1)");
        jdbc.update("INSERT INTO households (id, name, status, created_by) VALUES (25, 'LockedHouse', 'LOCKED', 1)");
        jdbc.update("INSERT INTO households (id, name, status, created_by) VALUES (40, 'OldDeleted', 'DELETED', 2)");

        // Execute the exact V10 Flyway migration SQL
        String v10Sql = new ClassPathResource("db/migration/V10__create_organizations_and_link_households.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (String stmt : v10Sql.split(";")) {
            String trimmed = stmt.trim();
            if (!trimmed.isEmpty()) {
                jdbc.execute(trimmed);
            }
        }

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT h.id AS hh_id, h.name AS hh_name, h.organization_id AS org_id,
                       o.code AS org_code, o.type AS org_type, o.status AS org_status, o.owner_user_id AS owner_id
                FROM households h
                JOIN organizations o ON o.id = h.organization_id
                ORDER BY h.id ASC
                """);

        assertThat(rows).hasSize(3);
        assertThat(((Number) rows.get(0).get("HH_ID")).longValue()).isEqualTo(10L);
        assertThat(rows.get(0).get("ORG_CODE")).isEqualTo("HH-000010");
        assertThat(rows.get(0).get("ORG_TYPE")).isEqualTo("HOUSEHOLD");
        assertThat(rows.get(0).get("ORG_STATUS")).isEqualTo("ACTIVE");

        assertThat(((Number) rows.get(1).get("HH_ID")).longValue()).isEqualTo(25L);
        assertThat(rows.get(1).get("ORG_CODE")).isEqualTo("HH-000025");
        assertThat(rows.get(1).get("ORG_STATUS")).isEqualTo("LOCKED");

        assertThat(((Number) rows.get(2).get("HH_ID")).longValue()).isEqualTo(40L);
        assertThat(rows.get(2).get("ORG_CODE")).isEqualTo("HH-000040");
        assertThat(rows.get(2).get("ORG_STATUS")).isEqualTo("ARCHIVED");
        assertThat(((Number) rows.get(2).get("OWNER_ID")).longValue()).isEqualTo(2L);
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
