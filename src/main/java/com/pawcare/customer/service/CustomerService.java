package com.pawcare.customer.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.customer.dto.CustomerDeactivationRequestDto;
import com.pawcare.customer.dto.CustomerDetailDto;
import com.pawcare.customer.dto.CustomerForm;
import com.pawcare.customer.dto.CustomerPetDto;
import com.pawcare.customer.dto.CustomerPetForm;
import com.pawcare.customer.dto.CustomerSummaryDto;
import com.pawcare.customer.entity.Customer;
import com.pawcare.customer.entity.CustomerDeactivationRequest;
import com.pawcare.customer.entity.CustomerDeactivationRequestStatus;
import com.pawcare.customer.entity.CustomerStatus;
import com.pawcare.customer.repository.CustomerDeactivationRequestRepository;
import com.pawcare.customer.repository.CustomerRepository;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.pet.entity.OrganizationPetRelationType;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetAccessScope;
import com.pawcare.pet.entity.PetGender;
import com.pawcare.pet.entity.PetOwnerType;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.pet.service.OrganizationPetLinkService;
import com.pawcare.pet.service.PetOwnershipService;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final CustomerDeactivationRequestRepository deactivationRequestRepository;
    private final OrganizationRepository organizationRepository;
    private final PetRepository petRepository;
    private final PetOwnershipService petOwnershipService;
    private final OrganizationPetLinkService organizationPetLinkService;
    private final UserRepository userRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public CustomerService(
            CustomerRepository customerRepository,
            CustomerDeactivationRequestRepository deactivationRequestRepository,
            OrganizationRepository organizationRepository,
            PetRepository petRepository,
            PetOwnershipService petOwnershipService,
            OrganizationPetLinkService organizationPetLinkService,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard,
            AdminAuditLogService auditLogService
    ) {
        this.customerRepository = customerRepository;
        this.deactivationRequestRepository = deactivationRequestRepository;
        this.organizationRepository = organizationRepository;
        this.petRepository = petRepository;
        this.petOwnershipService = petOwnershipService;
        this.organizationPetLinkService = organizationPetLinkService;
        this.userRepository = userRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.auditLogService = auditLogService;
    }

    public CustomerService(
            CustomerRepository customerRepository,
            CustomerDeactivationRequestRepository deactivationRequestRepository,
            OrganizationRepository organizationRepository,
            PetRepository petRepository,
            PetOwnershipService petOwnershipService,
            OrganizationPetLinkService organizationPetLinkService,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this(customerRepository, deactivationRequestRepository, organizationRepository, petRepository,
                petOwnershipService, organizationPetLinkService, userRepository, organizationAccessGuard, null);
    }

    public List<CustomerSummaryDto> searchCustomers(
            Long userId,
            Long organizationId,
            CustomerStatus status,
            String rawKeyword
    ) {
        organizationAccessGuard.requirePermission(
                userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_VIEW
        );

        String keyword = (rawKeyword == null || rawKeyword.isBlank()) ? null : rawKeyword.trim();
        List<Customer> customers = customerRepository.searchByOrganization(organizationId, status, keyword);
        if (customers.isEmpty()) {
            return List.of();
        }

        List<Long> ids = customers.stream().map(Customer::getId).toList();
        Map<Long, Long> petCounts = new HashMap<>();
        for (PetRepository.CustomerPetCountProjection row :
                petRepository.countByOrganizationIdAndCustomerIds(organizationId, ids)) {
            petCounts.put(row.getCustomerId(), row.getTotalCount());
        }

        return customers.stream()
                .map(c -> toSummaryDto(c, petCounts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    public CustomerDetailDto getCustomerDetail(Long userId, Long organizationId, Long customerId) {
        organizationAccessGuard.requirePermission(
                userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_VIEW
        );

        Customer customer = requireCustomerInOrganization(organizationId, customerId);
        List<CustomerPetDto> pets = petRepository.findByOrganizationIdAndCustomerId(organizationId, customer.getId())
                .stream()
                .map(this::toCustomerPetDto)
                .toList();

        return toDetailDto(customer, pets);
    }

    @Transactional
    public CustomerDetailDto createCustomer(Long userId, Long organizationId, CustomerForm form) {
        organizationAccessGuard.requirePermission(
                userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_MANAGE
        );

        Organization org = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy cửa hàng #" + organizationId + "."));
        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        String normalizedPhone = Customer.normalizePhone(form.getPhone());
        if (normalizedPhone.length() < 8) {
            throw new BusinessRuleException("Số điện thoại khách hàng không hợp lệ.");
        }
        if (customerRepository.existsByOrganizationIdAndPhone(organizationId, normalizedPhone)) {
            throw new BusinessRuleException("Số điện thoại " + normalizedPhone + " đã tồn tại trong danh sách khách hàng của cửa hàng.");
        }

        Customer customer = new Customer();
        customer.setOrganization(org);
        // Never auto-link user_id by email/phone match; only link via explicit identity verification
        customer.setUser(null);
        customer.setFullName(form.getFullName());
        customer.setPhone(normalizedPhone);
        customer.setEmail(form.getEmail());
        customer.setAddress(form.getAddress());
        customer.setNotes(form.getNotes());
        customer.setStatus(CustomerStatus.ACTIVE);
        customer.setCreatedBy(creator);

        Customer saved = customerRepository.saveAndFlush(customer);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    userId,
                    AuditAction.CUSTOMER_CREATED,
                    "CUSTOMER",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Tạo khách hàng " + saved.getFullName() + " (" + saved.getPhone() + ").",
                    null,
                    snapshotCustomer(saved)
            );
        }
        return toDetailDto(saved, List.of());
    }

    @Transactional
    public CustomerDetailDto updateCustomer(Long userId, Long organizationId, Long customerId, CustomerForm form) {
        organizationAccessGuard.requirePermission(
                userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_MANAGE
        );

        Customer customer = requireCustomerInOrganization(organizationId, customerId);

        String normalizedPhone = Customer.normalizePhone(form.getPhone());
        if (normalizedPhone.length() < 8) {
            throw new BusinessRuleException("Số điện thoại khách hàng không hợp lệ.");
        }
        if (customerRepository.existsByOrganizationIdAndPhoneAndIdNot(organizationId, normalizedPhone, customer.getId())) {
            throw new BusinessRuleException("Số điện thoại " + normalizedPhone + " đã được dùng bởi một khách hàng khác trong cửa hàng.");
        }

        Map<String, Object> before = snapshotCustomer(customer);
        customer.setFullName(form.getFullName());
        customer.setPhone(normalizedPhone);
        customer.setEmail(form.getEmail());
        customer.setAddress(form.getAddress());
        customer.setNotes(form.getNotes());

        Customer saved = customerRepository.saveAndFlush(customer);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    userId,
                    AuditAction.CUSTOMER_UPDATED,
                    "CUSTOMER",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Cập nhật thông tin khách hàng " + saved.getFullName() + " (" + saved.getPhone() + ").",
                    before,
                    snapshotCustomer(saved)
            );
        }
        List<CustomerPetDto> pets = petRepository.findByOrganizationIdAndCustomerId(organizationId, saved.getId())
                .stream()
                .map(this::toCustomerPetDto)
                .toList();
        return toDetailDto(saved, pets);
    }

    @Transactional
    public CustomerSummaryDto deactivateCustomer(Long userId, Long organizationId, Long customerId) {
        // Direct customer deactivation/deletion is restricted to Manager / Owner (EMPLOYEE_MANAGE)
        organizationAccessGuard.requirePermission(
                userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        Customer customer = requireCustomerInOrganization(organizationId, customerId);
        if (customer.getStatus() == CustomerStatus.INACTIVE) {
            throw new BusinessRuleException("Khách hàng này đã ở trạng thái ngừng hoạt động.");
        }
        Map<String, Object> before = snapshotCustomer(customer);
        customer.setStatus(CustomerStatus.INACTIVE);
        Customer saved = customerRepository.saveAndFlush(customer);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    userId,
                    AuditAction.CUSTOMER_UPDATED,
                    "CUSTOMER",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Ngừng hoạt động khách hàng " + saved.getFullName() + ".",
                    before,
                    snapshotCustomer(saved)
            );
        }
        long petCount = petRepository.findByOrganizationIdAndCustomerId(organizationId, saved.getId()).size();
        return toSummaryDto(saved, petCount);
    }

    private Map<String, Object> snapshotCustomer(Customer customer) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", customer.getId());
        snap.put("fullName", customer.getFullName());
        snap.put("phone", customer.getPhone());
        snap.put("email", customer.getEmail());
        snap.put("address", customer.getAddress());
        snap.put("status", customer.getStatus() != null ? customer.getStatus().name() : null);
        return snap;
    }

    @Transactional
    public CustomerSummaryDto reactivateCustomer(Long userId, Long organizationId, Long customerId) {
        organizationAccessGuard.requirePermission(
                userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        Customer customer = requireCustomerInOrganization(organizationId, customerId);
        if (customer.getStatus() == CustomerStatus.ACTIVE) {
            throw new BusinessRuleException("Khách hàng này hiện đang hoạt động.");
        }
        customer.setStatus(CustomerStatus.ACTIVE);
        Customer saved = customerRepository.saveAndFlush(customer);
        long petCount = petRepository.findByOrganizationIdAndCustomerId(organizationId, saved.getId()).size();
        return toSummaryDto(saved, petCount);
    }

    /**
     * Direct customer deletion for Owner / Manager (EMPLOYEE_MANAGE).
     * Deletes the Customer record if no Pets are linked; otherwise protects referential integrity.
     */
    @Transactional
    public void deleteCustomer(Long actorUserId, Long organizationId, Long customerId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );

        Customer customer = requireCustomerInOrganization(organizationId, customerId);
        if (!petRepository.findByOrganizationIdAndCustomerId(organizationId, customer.getId()).isEmpty()) {
            throw new BusinessRuleException(
                    "Khách hàng này đang có hồ sơ thú cưng liên kết nên không thể xóa vĩnh viễn. Vui lòng dùng chức năng Vô hiệu hóa."
            );
        }

        deactivationRequestRepository.deleteByOrganizationIdAndCustomerId(organizationId, customer.getId());
        deactivationRequestRepository.flush();
        customerRepository.delete(customer);
        customerRepository.flush();
    }

    public Set<Long> findPendingDeactivationCustomerIds(Long organizationId) {
        return new HashSet<>(deactivationRequestRepository.findPendingCustomerIdsByOrganizationId(organizationId));
    }

    /**
     * Allows staff (CUSTOMER_MANAGE) to submit a customer deletion request for Manager/Owner approval.
     */
    @Transactional
    public CustomerDeactivationRequestDto requestCustomerDeactivation(
            Long actorUserId,
            Long organizationId,
            Long customerId,
            String reason
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_MANAGE
        );

        Customer customer = requireCustomerInOrganization(organizationId, customerId);
        if (deactivationRequestRepository.existsByOrganizationIdAndCustomerIdAndStatus(
                organizationId, customer.getId(), CustomerDeactivationRequestStatus.PENDING)) {
            throw new BusinessRuleException("Đã có đơn yêu cầu xóa đang chờ quản lý duyệt cho khách hàng này.");
        }

        User requester = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người gửi yêu cầu."));

        CustomerDeactivationRequest request = new CustomerDeactivationRequest();
        request.setOrganization(customer.getOrganization());
        request.setCustomer(customer);
        request.setRequestedBy(requester);
        request.setReason(reason);
        request.setStatus(CustomerDeactivationRequestStatus.PENDING);

        return CustomerDeactivationRequestDto.from(deactivationRequestRepository.saveAndFlush(request));
    }

    public List<CustomerDeactivationRequestDto> listPendingDeactivationRequests(Long actorUserId, Long organizationId) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );
        return deactivationRequestRepository
                .findByOrganizationIdAndStatus(organizationId, CustomerDeactivationRequestStatus.PENDING)
                .stream()
                .map(CustomerDeactivationRequestDto::from)
                .toList();
    }

    public CustomerDeactivationRequestDto findPendingDeactivationRequest(Long organizationId, Long customerId) {
        return deactivationRequestRepository
                .findPendingByOrganizationIdAndCustomerId(organizationId, customerId)
                .map(CustomerDeactivationRequestDto::from)
                .orElse(null);
    }

    /**
     * Approves a staff-submitted customer deletion request:
     * - If the customer has no linked pets, permanently deletes the customer record.
     * - If the customer has linked pets, marks the customer INACTIVE to preserve pet/ownership history.
     * Returns true if permanently deleted, false if deactivated due to linked pets.
     */
    @Transactional
    public boolean approveDeactivationRequest(
            Long reviewerUserId,
            Long organizationId,
            Long requestId
    ) {
        organizationAccessGuard.requirePermission(
                reviewerUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );
        CustomerDeactivationRequest req = deactivationRequestRepository.findByIdAndOrganizationId(requestId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy đơn yêu cầu xóa khách hàng."));
        if (req.getStatus() != CustomerDeactivationRequestStatus.PENDING) {
            throw new BusinessRuleException("Đơn yêu cầu này đã được xử lý trước đó.");
        }

        User reviewer = userRepository.findById(reviewerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người duyệt."));

        Customer customer = req.getCustomer();
        boolean hasLinkedPets = !petRepository.findByOrganizationIdAndCustomerId(organizationId, customer.getId()).isEmpty();
        if (!hasLinkedPets) {
            deactivationRequestRepository.deleteByOrganizationIdAndCustomerId(organizationId, customer.getId());
            deactivationRequestRepository.flush();
            customerRepository.delete(customer);
            customerRepository.flush();
            return true;
        }

        customer.setStatus(CustomerStatus.INACTIVE);
        customerRepository.saveAndFlush(customer);

        req.setStatus(CustomerDeactivationRequestStatus.APPROVED);
        req.setReviewedBy(reviewer);
        req.setReviewedAt(Instant.now());
        deactivationRequestRepository.saveAndFlush(req);
        return false;
    }

    @Transactional
    public CustomerDeactivationRequestDto rejectDeactivationRequest(
            Long reviewerUserId,
            Long organizationId,
            Long requestId
    ) {
        organizationAccessGuard.requirePermission(
                reviewerUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EMPLOYEE_MANAGE
        );
        CustomerDeactivationRequest req = deactivationRequestRepository.findByIdAndOrganizationId(requestId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy yêu cầu duyệt xóa khách hàng."));
        if (req.getStatus() != CustomerDeactivationRequestStatus.PENDING) {
            throw new BusinessRuleException("Yêu cầu này đã được xử lý trước đó.");
        }

        User reviewer = userRepository.findById(reviewerUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người duyệt."));

        req.setStatus(CustomerDeactivationRequestStatus.REJECTED);
        req.setReviewedBy(reviewer);
        req.setReviewedAt(Instant.now());
        return CustomerDeactivationRequestDto.from(deactivationRequestRepository.saveAndFlush(req));
    }

    /**
     * Links a Customer profile to an existing PawCare User ONLY after explicit verification.
     * Never invoked automatically on matching phone/email.
     */
    @Transactional
    public CustomerDetailDto linkVerifiedUser(
            Long actorUserId,
            Long organizationId,
            Long customerId,
            Long verifiedUserId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.CUSTOMER_MANAGE
        );
        Customer customer = requireCustomerInOrganization(organizationId, customerId);
        User verifiedUser = userRepository.findById(verifiedUserId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException("Tài khoản liên kết không tồn tại hoặc đã bị khóa."));

        customer.setUser(verifiedUser);
        Customer saved = customerRepository.saveAndFlush(customer);
        List<CustomerPetDto> pets = petRepository.findByOrganizationIdAndCustomerId(organizationId, saved.getId())
                .stream()
                .map(this::toCustomerPetDto)
                .toList();
        return toDetailDto(saved, pets);
    }

    @Transactional
    public CustomerPetDto addPetForCustomer(
            Long userId,
            Long organizationId,
            Long customerId,
            CustomerPetForm form
    ) {
        return addPetForCustomer(userId, organizationId, customerId, form, null);
    }

    @Transactional
    public CustomerPetDto addPetForCustomer(
            Long userId,
            Long organizationId,
            Long customerId,
            CustomerPetForm form,
            String avatarUrl
    ) {
        organizationAccessGuard.requirePermission(
                userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.PET_MANAGE
        );

        Customer customer = requireCustomerInOrganization(organizationId, customerId);
        if (customer.getStatus() != CustomerStatus.ACTIVE) {
            throw new BusinessRuleException("Không thể thêm thú cưng cho khách hàng đang ngừng hoạt động.");
        }

        Pet pet = new Pet();
        pet.setHousehold(null);
        pet.setOrganization(customer.getOrganization());
        pet.setCustomer(customer);
        pet.setName(form.getName());
        pet.setSpecies(form.getSpecies());
        pet.setBreed(form.getBreed());
        pet.setGender(form.getGender() == null ? PetGender.UNKNOWN : form.getGender());
        pet.setWeightKg(form.getWeightKg());
        pet.setCoatColor(form.getCoatColor());
        pet.setNotes(form.getNotes());
        if (avatarUrl != null && !avatarUrl.isBlank()) {
            pet.setAvatarUrl(avatarUrl.trim());
        }
        pet.setStatus(PetStatus.ACTIVE);

        Pet saved = petRepository.saveAndFlush(pet);
        petOwnershipService.assignInitialOwnership(saved, PetOwnerType.CUSTOMER, null, customer, null);
        organizationPetLinkService.ensureInitialLink(
                saved,
                customer.getOrganization(),
                OrganizationPetRelationType.SERVICED_BY_SHOP,
                PetAccessScope.SERVICE_BASIC
        );
        return toCustomerPetDto(saved);
    }

    @Transactional
    public CustomerPetDto updateCustomerPet(
            Long userId,
            Long organizationId,
            Long customerId,
            Long petId,
            CustomerPetForm form,
            String newAvatarUrl
    ) {
        organizationAccessGuard.requirePermission(
                userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.PET_MANAGE
        );

        requireCustomerInOrganization(organizationId, customerId);
        Pet pet = requireCustomerPet(organizationId, customerId, petId);
        if (pet.getStatus() == PetStatus.ARCHIVED) {
            throw new BusinessRuleException("Thú cưng đang ở trạng thái lưu trữ. Hãy khôi phục trước khi chỉnh sửa.");
        }

        pet.setName(form.getName());
        pet.setSpecies(form.getSpecies());
        pet.setBreed(form.getBreed());
        pet.setGender(form.getGender() == null ? PetGender.UNKNOWN : form.getGender());
        pet.setWeightKg(form.getWeightKg());
        pet.setCoatColor(form.getCoatColor());
        pet.setNotes(form.getNotes());
        if (newAvatarUrl != null && !newAvatarUrl.isBlank()) {
            pet.setAvatarUrl(newAvatarUrl.trim());
        }

        Pet saved = petRepository.saveAndFlush(pet);
        return toCustomerPetDto(saved);
    }

    @Transactional
    public CustomerPetDto archiveCustomerPet(
            Long userId,
            Long organizationId,
            Long customerId,
            Long petId
    ) {
        organizationAccessGuard.requirePermission(
                userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.PET_MANAGE
        );

        requireCustomerInOrganization(organizationId, customerId);
        Pet pet = requireCustomerPet(organizationId, customerId, petId);
        if (pet.getStatus() == PetStatus.ARCHIVED) {
            throw new BusinessRuleException("Thú cưng này đã ở trạng thái lưu trữ.");
        }

        pet.setStatus(PetStatus.ARCHIVED);
        pet.setArchivedAt(Instant.now());
        Pet saved = petRepository.saveAndFlush(pet);
        return toCustomerPetDto(saved);
    }

    @Transactional
    public CustomerPetDto restoreCustomerPet(
            Long userId,
            Long organizationId,
            Long customerId,
            Long petId
    ) {
        organizationAccessGuard.requirePermission(
                userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.PET_MANAGE
        );

        requireCustomerInOrganization(organizationId, customerId);
        Pet pet = requireCustomerPet(organizationId, customerId, petId);
        if (pet.getStatus() == PetStatus.ACTIVE) {
            throw new BusinessRuleException("Thú cưng này hiện đang hoạt động.");
        }

        pet.setStatus(PetStatus.ACTIVE);
        pet.setArchivedAt(null);
        Pet saved = petRepository.saveAndFlush(pet);
        return toCustomerPetDto(saved);
    }

    private Pet requireCustomerPet(Long organizationId, Long customerId, Long petId) {
        if (petId == null || petId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng.");
        }
        return petRepository.findByIdAndOrganizationIdAndCustomerId(petId, organizationId, customerId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy thú cưng thuộc khách hàng này trong cửa hàng hiện tại."
                ));
    }

    private Customer requireCustomerInOrganization(Long organizationId, Long customerId) {
        if (customerId == null || customerId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy hồ sơ khách hàng.");
        }
        return customerRepository.findByIdAndOrganizationId(customerId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy hồ sơ khách hàng trong cửa hàng hiện tại."
                ));
    }

    private CustomerSummaryDto toSummaryDto(Customer c, long petCount) {
        return new CustomerSummaryDto(
                c.getId(),
                c.getOrganization().getId(),
                c.getUser() != null ? c.getUser().getId() : null,
                c.getFullName(),
                c.getPhone(),
                c.getEmail(),
                c.getAddress(),
                c.getStatus(),
                petCount,
                c.getCreatedBy().getFullName(),
                c.getCreatedAt()
        );
    }

    private CustomerDetailDto toDetailDto(Customer c, List<CustomerPetDto> pets) {
        return new CustomerDetailDto(
                c.getId(),
                c.getOrganization().getId(),
                c.getUser() != null ? c.getUser().getId() : null,
                c.getUser() != null ? c.getUser().getEmail() : null,
                c.getFullName(),
                c.getPhone(),
                c.getEmail(),
                c.getAddress(),
                c.getNotes(),
                c.getStatus(),
                c.getCreatedBy().getFullName(),
                c.getCreatedAt(),
                c.getUpdatedAt(),
                pets
        );
    }

    private CustomerPetDto toCustomerPetDto(Pet p) {
        return new CustomerPetDto(
                p.getId(),
                p.getName(),
                p.getSpecies(),
                p.getBreed(),
                p.getGender(),
                p.getWeightKg(),
                p.getCoatColor(),
                p.getNotes(),
                p.getAvatarUrl(),
                p.getStatus(),
                p.getCreatedAt()
        );
    }
}
