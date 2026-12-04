package com.pawcare.execution;

import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentForm;
import com.pawcare.appointment.service.AppointmentService;
import com.pawcare.catalog.dto.CatalogItemDto;
import com.pawcare.catalog.dto.CatalogItemForm;
import com.pawcare.catalog.service.CareTaskCatalogService;
import com.pawcare.common.exception.AccessDeniedOrganizationException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.storage.FileStorageRegistry;
import com.pawcare.common.storage.StorageProperties;
import com.pawcare.common.storage.StorageProvider;
import com.pawcare.customer.dto.CustomerDetailDto;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.dto.CustomerPetDto;
import com.pawcare.customer.dto.CustomerPetForm;
import com.pawcare.customer.service.CustomerService;
import com.pawcare.execution.dto.CarePhotoDto;
import com.pawcare.execution.entity.CarePhotoType;
import com.pawcare.execution.service.CarePhotoService;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CarePhotoStorageIntegrationTest {

    // Minimal valid magic-byte payloads for JPEG, PNG, and WebP
    private static final byte[] VALID_JPEG = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
    private static final byte[] VALID_PNG = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00};
    private static final byte[] VALID_WEBP = new byte[]{'R', 'I', 'F', 'F', 0x10, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CarePhotoService carePhotoService;
    @Autowired
    private FileStorageRegistry fileStorageRegistry;
    @Autowired
    private StorageProperties storageProperties;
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

    @Test
    void validatesUploadsProtectsCrossShopAccessResolvesProviderAndPreservesLegacyUploads() throws Exception {
        // 1. Storage Provider resolution
        assertThat(fileStorageRegistry.activeStorage().provider()).isEqualTo(StorageProvider.LOCAL);
        assertThat(fileStorageRegistry.resolve(StorageProvider.LOCAL).provider()).isEqualTo(StorageProvider.LOCAL);
        assertThatThrownBy(() -> fileStorageRegistry.resolve(StorageProvider.S3))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> fileStorageRegistry.resolve(StorageProvider.CLOUDINARY))
                .isInstanceOf(BusinessRuleException.class);

        // 2. Path traversal blocked directly at storage layer
        assertThatThrownBy(() -> fileStorageRegistry.activeStorage().load("../../secret.txt"))
                .isInstanceOf(BusinessRuleException.class);

        // 3. Setup Shop A & Shop B
        User ownerA = createUser("photo-owner-a@test.local", "Chủ Shop Photo A");
        User ownerB = createUser("photo-owner-b@test.local", "Chủ Shop Photo B");
        OrganizationSummaryDto shopA = createShop(ownerA.getId(), "Shop Photo A");
        OrganizationSummaryDto shopB = createShop(ownerB.getId(), "Shop Photo B");

        CustomerDetailDto customerA = createCustomer(ownerA.getId(), shopA.id(), "Khách Ảnh A", "0907555111");
        CustomerPetDto petA = addPet(ownerA.getId(), shopA.id(), customerA.id(), "Mít");
        CatalogItemDto bathA = createService(ownerA.getId(), shopA.id(), "PH-BATH", "Tắm", 45, "150000");

        AppointmentForm form = new AppointmentForm();
        form.setCustomerId(customerA.id());
        form.setPetId(petA.id());
        form.setStartAt(LocalDateTime.of(2026, 12, 26, 10, 0));
        form.setCatalogIds(List.of(bathA.id()));
        AppointmentDetailDto apptA = appointmentService.createAppointment(ownerA.getId(), shopA.id(), form);

        // 4. Upload valid BEFORE (JPEG with traversal filename) & AFTER (PNG) & OTHER (WebP)
        MockMultipartFile beforeJpeg = new MockMultipartFile("file", "../../evil/before.jpg", "image/jpeg", VALID_JPEG);
        CarePhotoDto beforePhoto = carePhotoService.uploadPhoto(
                ownerA.getId(), shopA.id(), apptA.id(), null, null, CarePhotoType.BEFORE, beforeJpeg
        );
        assertThat(beforePhoto.imageType()).isEqualTo(CarePhotoType.BEFORE);
        assertThat(beforePhoto.storageProvider()).isEqualTo(StorageProvider.LOCAL);
        assertThat(beforePhoto.originalFilename()).isEqualTo("before.jpg");
        assertThat(beforePhoto.protectedContentUrl()).isEqualTo("/shop/photos/" + beforePhoto.id() + "/content");

        MockMultipartFile afterPng = new MockMultipartFile("file", "after.png", "image/png", VALID_PNG);
        CarePhotoDto afterPhoto = carePhotoService.uploadPhoto(
                ownerA.getId(), shopA.id(), apptA.id(), null, null, CarePhotoType.AFTER, afterPng
        );
        assertThat(afterPhoto.imageType()).isEqualTo(CarePhotoType.AFTER);

        MockMultipartFile otherWebp = new MockMultipartFile("file", "extra.webp", "image/webp", VALID_WEBP);
        CarePhotoDto otherPhoto = carePhotoService.uploadPhoto(
                ownerA.getId(), shopA.id(), apptA.id(), null, null, CarePhotoType.OTHER, otherWebp
        );
        assertThat(otherPhoto.imageType()).isEqualTo(CarePhotoType.OTHER);

        // 5. Reject spoofed MIME (text disguised as JPEG, or PNG bytes declared as JPEG)
        MockMultipartFile spoofedText = new MockMultipartFile("file", "fake.jpg", "image/jpeg", "not-an-image".getBytes());
        assertThatThrownBy(() -> carePhotoService.uploadPhoto(
                ownerA.getId(), shopA.id(), apptA.id(), null, null, CarePhotoType.BEFORE, spoofedText
        )).isInstanceOf(BusinessRuleException.class);

        MockMultipartFile mismatchedMime = new MockMultipartFile("file", "mismatch.jpg", "image/jpeg", VALID_PNG);
        assertThatThrownBy(() -> carePhotoService.uploadPhoto(
                ownerA.getId(), shopA.id(), apptA.id(), null, null, CarePhotoType.BEFORE, mismatchedMime
        )).isInstanceOf(BusinessRuleException.class);

        // 6. Reject oversized file (> maxPhotoSizeBytes)
        byte[] oversized = new byte[(int) storageProperties.getMaxPhotoSizeBytes() + 1024];
        oversized[0] = (byte) 0xFF;
        oversized[1] = (byte) 0xD8;
        oversized[2] = (byte) 0xFF;
        MockMultipartFile bigFile = new MockMultipartFile("file", "huge.jpg", "image/jpeg", oversized);
        assertThatThrownBy(() -> carePhotoService.uploadPhoto(
                ownerA.getId(), shopA.id(), apptA.id(), null, null, CarePhotoType.BEFORE, bigFile
        )).isInstanceOf(BusinessRuleException.class);

        // 7. Protected photo read: Owner A succeeds (200 OK + nosniff + private cache); Owner B blocked (404/403)
        mockMvc.perform(get(beforePhoto.protectedContentUrl())
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopA.id())
                        .with(user(new CustomUserDetails(ownerA))))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(VALID_JPEG));

        mockMvc.perform(get(beforePhoto.protectedContentUrl())
                        .sessionAttr(ActiveOrganizationResolver.SESSION_KEY, shopB.id())
                        .with(user(new CustomUserDetails(ownerB))))
                .andExpect(status().isNotFound());

        assertThatThrownBy(() -> carePhotoService.loadProtectedPhoto(ownerB.getId(), shopA.id(), beforePhoto.id()))
                .isInstanceOf(AccessDeniedOrganizationException.class);

        // 8. Legacy public /uploads/** images STILL work untouched
        Path legacyDir = Paths.get(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        Files.createDirectories(legacyDir);
        Path legacyFile = legacyDir.resolve("legacy-avatar-check.png");
        Files.write(legacyFile, VALID_PNG);
        try {
            mockMvc.perform(get("/uploads/legacy-avatar-check.png")
                            .with(user(new CustomUserDetails(ownerA))))
                    .andExpect(status().isOk())
                    .andExpect(content().bytes(VALID_PNG));
        } finally {
            Files.deleteIfExists(legacyFile);
            carePhotoService.deletePhoto(ownerA.getId(), shopA.id(), apptA.id(), beforePhoto.id());
            carePhotoService.deletePhoto(ownerA.getId(), shopA.id(), apptA.id(), afterPhoto.id());
            carePhotoService.deletePhoto(ownerA.getId(), shopA.id(), apptA.id(), otherPhoto.id());
        }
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

    private OrganizationSummaryDto createShop(Long ownerId, String name) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(OrganizationType.PET_SHOP);
        return organizationService.createOrganization(ownerId, req);
    }

    private CustomerDetailDto createCustomer(Long actorId, Long orgId, String name, String phone) {
        CustomerForm f = new CustomerForm();
        f.setFullName(name);
        f.setPhone(phone);
        return customerService.createCustomer(actorId, orgId, f);
    }

    private CustomerPetDto addPet(Long actorId, Long orgId, Long customerId, String name) {
        CustomerPetForm f = new CustomerPetForm();
        f.setName(name);
        f.setSpecies(PetSpecies.DOG);
        return customerService.addPetForCustomer(actorId, orgId, customerId, f);
    }

    private CatalogItemDto createService(Long actorId, Long orgId, String code, String name, int minutes, String price) {
        CatalogItemForm f = new CatalogItemForm();
        f.setCode(code);
        f.setName(name);
        f.setDefaultDurationMinutes(minutes);
        f.setBasePrice(new BigDecimal(price));
        return catalogService.createOrganizationCatalog(actorId, orgId, f);
    }
}
