package com.pawcare.appointment;

import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentForm;
import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.appointment.service.AppointmentService;
import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.dto.CatalogItemForm;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.customer.dto.CustomerDetailDto;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.dto.CustomerPetDto;
import com.pawcare.customer.dto.CustomerPetForm;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationService;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AppointmentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private AppointmentService appointmentService;
    @Autowired
    private CustomerService customerService;
    @Autowired
    private CareTaskCatalogService catalogService;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User shopAOwner;
    private User shopBOwner;

    @BeforeEach
    void setUp() {
        shopAOwner = createUser("appt-owner-a@test.local", "Chủ Shop Appt A");
        shopBOwner = createUser("appt-owner-b@test.local", "Chủ Shop Appt B");
    }

    @Test
    void createsSingleAndMultiServiceAppointmentsCalculatesDurationPriceAndPreservesSnapshots() throws Exception {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Appt A");
        CustomerDetailDto customer = createCustomer(shopAOwner.getId(), shopA.id(), "Lê Ngọc Hân", "0905111222");
        CustomerPetDto pet = addPet(shopAOwner.getId(), shopA.id(), customer.id(), "Mochi");

        CatalogItemDto bath = createService(shopAOwner.getId(), shopA.id(), "A-BATH", "Tắm cơ bản", 45, "150000");
        CatalogItemDto nail = createService(shopAOwner.getId(), shopA.id(), "A-NAIL", "Cắt móng", 15, "40000");

        // 1. Single-service appointment
        LocalDateTime start1 = LocalDateTime.of(2026, 12, 10, 9, 0);
        AppointmentForm f1 = new AppointmentForm();
        f1.setCustomerId(customer.id());
        f1.setPetId(pet.id());
        f1.setStartAt(start1);
        f1.setCatalogIds(List.of(bath.id()));
        AppointmentDetailDto single = appointmentService.createAppointment(shopAOwner.getId(), shopA.id(), f1);

        assertThat(single.totalDurationMinutes()).isEqualTo(45);
        assertThat(single.endAt()).isEqualTo(LocalDateTime.of(2026, 12, 10, 9, 45));
        assertThat(single.estimatedTotalPrice()).isEqualByComparingTo("150000");
        assertThat(single.tasks()).hasSize(1);

        // 2. Multi-service appointment (45 + 15 = 60 min; 150,000 + 40,000 = 190,000)
        LocalDateTime start2 = LocalDateTime.of(2026, 12, 10, 14, 0);
        AppointmentForm f2 = new AppointmentForm();
        f2.setCustomerId(customer.id());
        f2.setPetId(pet.id());
        f2.setStartAt(start2);
        f2.setCatalogIds(List.of(bath.id(), nail.id()));
        AppointmentDetailDto multi = appointmentService.createAppointment(shopAOwner.getId(), shopA.id(), f2);

        assertThat(multi.totalDurationMinutes()).isEqualTo(60);
        assertThat(multi.endAt()).isEqualTo(LocalDateTime.of(2026, 12, 10, 15, 0));
        assertThat(multi.estimatedTotalPrice()).isEqualByComparingTo("190000");
        assertThat(multi.tasks()).hasSize(2);

        // 3. Snapshot immutability: mutate Catalog name, duration, price -> existing Appointment MUST NOT change!
        CatalogItemForm modifiedBath = new CatalogItemForm();
        modifiedBath.setCode("A-BATH");
        modifiedBath.setName("Tắm Siêu VIP Đổi Giá");
        modifiedBath.setDefaultDurationMinutes(120);
        modifiedBath.setBasePrice(new BigDecimal("999000"));
        catalogService.updateOrganizationCatalog(shopAOwner.getId(), shopA.id(), bath.id(), modifiedBath);

        AppointmentDetailDto reloaded = appointmentService.getAppointmentDetail(shopAOwner.getId(), shopA.id(), multi.id());
        assertThat(reloaded.totalDurationMinutes()).isEqualTo(60);
        assertThat(reloaded.estimatedTotalPrice()).isEqualByComparingTo("190000");
        assertThat(reloaded.tasks().get(0).taskNameSnapshot()).isEqualTo("Tắm cơ bản");
        assertThat(reloaded.tasks().get(0).durationMinutesSnapshot()).isEqualTo(45);
        assertThat(reloaded.tasks().get(0).priceSnapshot()).isEqualByComparingTo("150000");

        // 4. Controller renders list & detail cleanly
        mockMvc.perform(get("/shop/appointments")
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(shopAOwner))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Lê Ngọc Hân")));

        mockMvc.perform(get("/shop/appointments/" + multi.id())
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(shopAOwner))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tắm cơ bản")));
    }

    @Test
    void rejectsInvalidCustomerPetCatalogAndEnforcesCrossShopIsolation() {
        OrganizationSummaryDto shopA = createShop(shopAOwner.getId(), "Shop Appt Isol A");
        OrganizationSummaryDto shopB = createShop(shopBOwner.getId(), "Shop Appt Isol B");

        CustomerDetailDto custA = createCustomer(shopAOwner.getId(), shopA.id(), "Khách Shop A", "0905111333");
        CustomerPetDto petA = addPet(shopAOwner.getId(), shopA.id(), custA.id(), "Bơ");
        CatalogItemDto svcA = createService(shopAOwner.getId(), shopA.id(), "SVC-A", "Dịch vụ A", 30, "100000");

        CustomerDetailDto custB = createCustomer(shopBOwner.getId(), shopB.id(), "Khách Shop B", "0905111444");
        CustomerPetDto petB = addPet(shopBOwner.getId(), shopB.id(), custB.id(), "Sữa");
        CatalogItemDto svcB = createService(shopBOwner.getId(), shopB.id(), "SVC-B", "Dịch vụ B", 30, "100000");

        LocalDateTime start = LocalDateTime.of(2026, 12, 11, 10, 0);

        // Invalid Customer (Shop B's customer in Shop A)
        AppointmentForm badCust = buildForm(custB.id(), petA.id(), start, List.of(svcA.id()));
        assertThatThrownBy(() -> appointmentService.createAppointment(shopAOwner.getId(), shopA.id(), badCust))
                .isInstanceOf(BusinessRuleException.class);

        // Invalid Pet (Shop B's pet in Shop A)
        AppointmentForm badPet = buildForm(custA.id(), petB.id(), start, List.of(svcA.id()));
        assertThatThrownBy(() -> appointmentService.createAppointment(shopAOwner.getId(), shopA.id(), badPet))
                .isInstanceOf(BusinessRuleException.class);

        // Invalid Catalog (Shop B's catalog in Shop A)
        AppointmentForm badCatalog = buildForm(custA.id(), petA.id(), start, List.of(svcB.id()));
        assertThatThrownBy(() -> appointmentService.createAppointment(shopAOwner.getId(), shopA.id(), badCatalog))
                .isInstanceOf(BusinessRuleException.class);

        // Empty services rejected
        AppointmentForm noServices = buildForm(custA.id(), petA.id(), start, List.of());
        assertThatThrownBy(() -> appointmentService.createAppointment(shopAOwner.getId(), shopA.id(), noServices))
                .isInstanceOf(BusinessRuleException.class);

        // Valid appointment in Shop A -> Shop B cannot view or cancel it
        AppointmentDetailDto apptA = appointmentService.createAppointment(
                shopAOwner.getId(), shopA.id(), buildForm(custA.id(), petA.id(), start, List.of(svcA.id()))
        );
        assertThatThrownBy(() -> appointmentService.getAppointmentDetail(shopBOwner.getId(), shopB.id(), apptA.id()))
                .isInstanceOf(ResourceNotFoundException.class);

        // Cancel lifecycle works cleanly
        AppointmentDetailDto cancelled = appointmentService.cancelAppointment(shopAOwner.getId(), shopA.id(), apptA.id(), "Khách đổi lịch");
        assertThat(cancelled.status()).isEqualTo(AppointmentStatus.CANCELLED);
    }

    private AppointmentForm buildForm(Long customerId, Long petId, LocalDateTime startAt, List<Long> catalogIds) {
        AppointmentForm f = new AppointmentForm();
        f.setCustomerId(customerId);
        f.setPetId(petId);
        f.setStartAt(startAt);
        f.setCatalogIds(catalogIds);
        return f;
    }

    private CatalogItemDto createService(Long userId, Long orgId, String code, String name, int minutes, String price) {
        CatalogItemForm f = new CatalogItemForm();
        f.setCode(code);
        f.setName(name);
        f.setDefaultDurationMinutes(minutes);
        f.setBasePrice(new BigDecimal(price));
        return catalogService.createOrganizationCatalog(userId, orgId, f);
    }

    private CustomerDetailDto createCustomer(Long userId, Long orgId, String name, String phone) {
        CustomerForm f = new CustomerForm();
        f.setFullName(name);
        f.setPhone(phone);
        return customerService.createCustomer(userId, orgId, f);
    }

    private CustomerPetDto addPet(Long userId, Long orgId, Long customerId, String name) {
        CustomerPetForm f = new CustomerPetForm();
        f.setName(name);
        f.setSpecies(PetSpecies.DOG);
        return customerService.addPetForCustomer(userId, orgId, customerId, f);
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
