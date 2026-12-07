package com.pawcare.appointment.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentForm;
import com.pawcare.appointment.dto.AppointmentSummaryDto;
import com.pawcare.appointment.entity.Appointment;
import com.pawcare.appointment.entity.AppointmentStaff;
import com.pawcare.appointment.entity.AppointmentStaffStatus;
import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.appointment.entity.AppointmentTask;
import com.pawcare.appointment.entity.AppointmentTaskStatus;
import com.pawcare.appointment.entity.StaffAssignmentRole;
import com.pawcare.appointment.repository.AppointmentRepository;
import com.pawcare.appointment.repository.AppointmentStaffRepository;
import com.pawcare.catalog.dto.CatalogStepSnapshot;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.catalog.service.CareTaskStepTemplateService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.customer.entity.Customer;
import com.pawcare.customer.entity.CustomerStatus;
import com.pawcare.customer.repository.CustomerRepository;
import com.pawcare.employee.entity.EmployeeProfile;
import com.pawcare.execution.entity.CareStepInstance;
import com.pawcare.execution.entity.CareStepStatus;
import com.pawcare.execution.repository.CareStepInstanceRepository;
import com.pawcare.organization.entity.Organization;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.repository.OrganizationRepository;
import com.pawcare.pet.entity.OrganizationPetLinkStatus;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.OrganizationPetLinkRepository;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@Transactional(readOnly = true)
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final AppointmentStaffRepository appointmentStaffRepository;
    private final AppointmentStaffService appointmentStaffService;
    private final CustomerRepository customerRepository;
    private final PetRepository petRepository;
    private final OrganizationPetLinkRepository petLinkRepository;
    private final CareTaskCatalogRepository catalogRepository;
    private final CareTaskStepTemplateService stepTemplateService;
    private final CareStepInstanceRepository careStepInstanceRepository;
    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public AppointmentService(
            AppointmentRepository appointmentRepository,
            AppointmentStaffRepository appointmentStaffRepository,
            AppointmentStaffService appointmentStaffService,
            CustomerRepository customerRepository,
            PetRepository petRepository,
            OrganizationPetLinkRepository petLinkRepository,
            CareTaskCatalogRepository catalogRepository,
            CareTaskStepTemplateService stepTemplateService,
            CareStepInstanceRepository careStepInstanceRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard,
            AdminAuditLogService auditLogService
    ) {
        this.appointmentRepository = appointmentRepository;
        this.appointmentStaffRepository = appointmentStaffRepository;
        this.appointmentStaffService = appointmentStaffService;
        this.customerRepository = customerRepository;
        this.petRepository = petRepository;
        this.petLinkRepository = petLinkRepository;
        this.catalogRepository = catalogRepository;
        this.stepTemplateService = stepTemplateService;
        this.careStepInstanceRepository = careStepInstanceRepository;
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.auditLogService = auditLogService;
    }

    public AppointmentService(
            AppointmentRepository appointmentRepository,
            AppointmentStaffRepository appointmentStaffRepository,
            AppointmentStaffService appointmentStaffService,
            CustomerRepository customerRepository,
            PetRepository petRepository,
            OrganizationPetLinkRepository petLinkRepository,
            CareTaskCatalogRepository catalogRepository,
            CareTaskStepTemplateService stepTemplateService,
            CareStepInstanceRepository careStepInstanceRepository,
            OrganizationRepository organizationRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard
    ) {
        this(appointmentRepository, appointmentStaffRepository, appointmentStaffService, customerRepository,
                petRepository, petLinkRepository, catalogRepository, stepTemplateService, careStepInstanceRepository,
                organizationRepository, userRepository, organizationAccessGuard, null);
    }

    public List<AppointmentSummaryDto> searchAppointments(
            Long actorUserId,
            Long organizationId,
            LocalDate workDate,
            AppointmentStatus status,
            String rawKeyword
    ) {
        requireAppointmentViewPermission(actorUserId, organizationId);

        LocalDateTime fromTime = workDate != null ? workDate.atStartOfDay() : null;
        LocalDateTime toTime = workDate != null ? workDate.plusDays(1).atStartOfDay() : null;
        String keyword = (rawKeyword == null || rawKeyword.isBlank()) ? null : rawKeyword.trim();

        List<Appointment> results = appointmentRepository.searchByOrganization(organizationId, fromTime, toTime, status, keyword);
        boolean canViewAll = organizationAccessGuard.hasPermission(actorUserId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_ALL);
        if (!canViewAll) {
            Set<Long> ownIds = new HashSet<>(appointmentStaffRepository.findAssignedAppointmentIdsForUser(organizationId, actorUserId));
            results = results.stream().filter(a -> ownIds.contains(a.getId())).toList();
        }

        return results.stream()
                .map(AppointmentSummaryDto::from)
                .toList();
    }

    public AppointmentDetailDto getAppointmentDetail(Long actorUserId, Long organizationId, Long appointmentId) {
        requireAppointmentViewPermission(actorUserId, organizationId);
        Appointment appointment = requireAppointmentInOrganization(organizationId, appointmentId);
        boolean canViewAll = organizationAccessGuard.hasPermission(actorUserId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_ALL);
        if (!canViewAll) {
            boolean isAssigned = appointmentStaffRepository.existsActiveAssignmentForUser(
                    organizationId, appointment.getId(), actorUserId
            );
            if (!isAssigned) {
                throw new BusinessRuleException("Bạn chỉ có thể xem chi tiết các lịch hẹn được phân công cho mình.");
            }
        }
        return AppointmentDetailDto.from(appointment);
    }

    /**
     * Multi-service Appointment creation:
     * Backend ALWAYS loads duration & base_price from CareTaskCatalog, computes totalDurationMinutes,
     * endAt = startAt + totalDurationMinutes, estimatedTotalPrice, and persists immutable snapshots.
     */
    @Transactional
    public AppointmentDetailDto createAppointment(Long actorUserId, Long organizationId, AppointmentForm form) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        Organization shop = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy cửa hàng #" + organizationId + "."));
        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người tạo."));

        Customer customer = validateActiveShopCustomer(organizationId, form.getCustomerId());
        if (form.getStartAt() == null) {
            throw new BusinessRuleException("Vui lòng chọn thời gian bắt đầu lịch hẹn.");
        }

        SnapshotCalculation calc = buildTaskSnapshotsFromCatalog(organizationId, form.getCatalogIds());
        LocalDateTime endAt = form.getStartAt().plusMinutes(calc.totalDurationMinutes());
        if (!endAt.isAfter(form.getStartAt())) {
            throw new BusinessRuleException("Thời gian kết thúc lịch hẹn phải sau thời gian bắt đầu.");
        }

        // Canonical lock order: (1) PESSIMISTIC_WRITE on Pet -> (2) PESSIMISTIC_WRITE on EmployeeProfile
        Pet pet = lockAndValidateServicedPet(organizationId, customer, form.getPetId(), form.getStartAt(), endAt, null);
        EmployeeProfile primaryEmployee = null;
        if (form.getPrimaryEmployeeId() != null) {
            primaryEmployee = appointmentStaffService.lockAndValidateShopEmployee(
                    organizationId, form.getPrimaryEmployeeId(), form.getStartAt(), endAt, null
            );
        }

        Appointment appointment = new Appointment();
        appointment.setOrganization(shop);
        appointment.setCustomer(customer);
        appointment.setPet(pet);
        appointment.setStartAt(form.getStartAt());
        appointment.setEndAt(endAt);
        appointment.setTotalDurationMinutes(calc.totalDurationMinutes());
        appointment.setEstimatedTotalPrice(calc.estimatedTotalPrice());
        appointment.setStatus(AppointmentStatus.PENDING);
        appointment.setNotes(form.getNotes());
        appointment.setCreatedBy(actor);
        appointment.setUpdatedBy(actor);
        appointment.replaceTasks(calc.tasks());

        Appointment saved = appointmentRepository.saveAndFlush(appointment);
        snapshotStepsForAppointmentTasks(organizationId, saved);
        if (primaryEmployee != null) {
            AppointmentStaff staff = new AppointmentStaff();
            staff.setAppointment(saved);
            staff.setEmployee(primaryEmployee);
            staff.setAssignmentRole(StaffAssignmentRole.PRIMARY);
            staff.setStatus(AppointmentStaffStatus.ACTIVE);
            staff.setAssignedBy(actor);
            staff.setAssignedAt(Instant.now());
            appointmentStaffRepository.saveAndFlush(staff);
        }
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.APPOINTMENT_CREATED,
                    "APPOINTMENT",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Tạo lịch hẹn #" + saved.getId() + " cho thú cưng " + pet.getName() + " (khách hàng " + customer.getFullName() + ").",
                    null,
                    snapshotAppointment(saved)
            );
        }
        return AppointmentDetailDto.from(saved);
    }

    @Transactional
    public AppointmentDetailDto updateAppointment(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            AppointmentForm form
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );

        Appointment appointment = requireAppointmentInOrganization(organizationId, appointmentId);
        if (!appointment.getStatus().isEditable()) {
            throw new BusinessRuleException(
                    "Không thể chỉnh sửa lịch hẹn khi đang ở trạng thái " + appointment.getStatus().getDisplayName() + "."
            );
        }

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người cập nhật."));
        Customer customer = validateActiveShopCustomer(organizationId, form.getCustomerId());
        if (form.getStartAt() == null) {
            throw new BusinessRuleException("Vui lòng chọn thời gian bắt đầu lịch hẹn.");
        }

        SnapshotCalculation calc = buildTaskSnapshotsFromCatalog(organizationId, form.getCatalogIds());
        LocalDateTime endAt = form.getStartAt().plusMinutes(calc.totalDurationMinutes());
        if (!endAt.isAfter(form.getStartAt())) {
            throw new BusinessRuleException("Thời gian kết thúc lịch hẹn phải sau thời gian bắt đầu.");
        }

        Pet pet = lockAndValidateServicedPet(organizationId, customer, form.getPetId(), form.getStartAt(), endAt, appointment.getId());
        Map<String, Object> before = snapshotAppointment(appointment);

        appointment.setCustomer(customer);
        appointment.setPet(pet);
        appointment.setStartAt(form.getStartAt());
        appointment.setEndAt(endAt);
        appointment.setTotalDurationMinutes(calc.totalDurationMinutes());
        appointment.setEstimatedTotalPrice(calc.estimatedTotalPrice());
        appointment.setNotes(form.getNotes());
        appointment.setUpdatedBy(actor);
        List<CareStepInstance> existingSteps = careStepInstanceRepository.findAllByAppointmentId(appointment.getId());
        if (!existingSteps.isEmpty()) {
            careStepInstanceRepository.deleteAll(existingSteps);
            careStepInstanceRepository.flush();
        }
        appointment.replaceTasks(calc.tasks());

        Appointment saved = appointmentRepository.saveAndFlush(appointment);
        snapshotStepsForAppointmentTasks(organizationId, saved);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.APPOINTMENT_UPDATED,
                    "APPOINTMENT",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Cập nhật thông tin lịch hẹn #" + saved.getId() + " (" + pet.getName() + ").",
                    before,
                    snapshotAppointment(saved)
            );
        }
        return AppointmentDetailDto.from(saved);
    }

    @Transactional
    public AppointmentDetailDto changeStatus(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            AppointmentStatus targetStatus
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );
        if (targetStatus == null) {
            throw new BusinessRuleException("Trạng thái lịch hẹn không hợp lệ.");
        }
        if (targetStatus == AppointmentStatus.CANCELLED) {
            return cancelAppointment(actorUserId, organizationId, appointmentId, null);
        }

        Appointment appointment = requireAppointmentInOrganization(organizationId, appointmentId);
        AppointmentStatus current = appointment.getStatus();
        if (current == AppointmentStatus.CANCELLED || current == AppointmentStatus.COMPLETED || current == AppointmentStatus.NO_SHOW) {
            throw new BusinessRuleException("Lịch hẹn đã kết thúc hoặc đã hủy, không thể đổi trạng thái.");
        }
        if (current == targetStatus) {
            throw new BusinessRuleException("Lịch hẹn hiện đã ở trạng thái " + targetStatus.getDisplayName() + ".");
        }

        if (targetStatus == AppointmentStatus.COMPLETED) {
            long unresolvedRequired = careStepInstanceRepository.countUnresolvedRequiredSteps(
                    appointment.getId(),
                    Set.of(CareStepStatus.PENDING, CareStepStatus.IN_PROGRESS)
            );
            if (unresolvedRequired > 0) {
                throw new BusinessRuleException(
                        "Không thể hoàn thành lịch hẹn vì còn " + unresolvedRequired
                                + " bước bắt buộc chưa được hoàn thành hoặc bỏ qua hợp lệ."
                );
            }
        }

        Map<String, Object> before = snapshotAppointment(appointment);
        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người cập nhật."));
        appointment.setStatus(targetStatus);
        appointment.setUpdatedBy(actor);

        if (targetStatus == AppointmentStatus.COMPLETED) {
            for (AppointmentTask t : appointment.getTasks()) {
                if (t.getStatus() == AppointmentTaskStatus.PENDING || t.getStatus() == AppointmentTaskStatus.IN_PROGRESS) {
                    t.setStatus(AppointmentTaskStatus.COMPLETED);
                }
            }
        }

        Appointment saved = appointmentRepository.saveAndFlush(appointment);
        if (auditLogService != null) {
            AuditAction auditAction = (targetStatus == AppointmentStatus.COMPLETED)
                    ? AuditAction.APPOINTMENT_COMPLETED
                    : AuditAction.APPOINTMENT_UPDATED;
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    auditAction,
                    "APPOINTMENT",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Chuyển trạng thái lịch hẹn #" + saved.getId() + " từ " + current.name() + " sang " + targetStatus.name() + ".",
                    before,
                    snapshotAppointment(saved)
            );
        }
        return AppointmentDetailDto.from(saved);
    }

    @Transactional
    public AppointmentDetailDto cancelAppointment(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            String cancelReason
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_MANAGE
        );
        Appointment appointment = requireAppointmentInOrganization(organizationId, appointmentId);
        if (!appointment.getStatus().isCancellable()) {
            throw new BusinessRuleException(
                    "Không thể hủy lịch hẹn khi đang ở trạng thái " + appointment.getStatus().getDisplayName() + "."
            );
        }

        Map<String, Object> before = snapshotAppointment(appointment);
        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người cập nhật."));
        appointment.setStatus(AppointmentStatus.CANCELLED);
        appointment.setUpdatedBy(actor);
        if (cancelReason != null && !cancelReason.isBlank()) {
            String prefix = appointment.getNotes() != null ? appointment.getNotes() + " | Lý do hủy: " : "Lý do hủy: ";
            appointment.setNotes(prefix + cancelReason.trim());
        }
        for (AppointmentTask t : appointment.getTasks()) {
            t.setStatus(AppointmentTaskStatus.CANCELLED);
        }

        Appointment saved = appointmentRepository.saveAndFlush(appointment);
        if (auditLogService != null) {
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.APPOINTMENT_CANCELLED,
                    "APPOINTMENT",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Hủy lịch hẹn #" + saved.getId() + (cancelReason != null && !cancelReason.isBlank() ? " (Lý do: " + cancelReason.trim() + ")" : "") + ".",
                    before,
                    snapshotAppointment(saved)
            );
        }
        return AppointmentDetailDto.from(saved);
    }

    private Map<String, Object> snapshotAppointment(Appointment a) {
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("id", a.getId());
        snap.put("customerId", a.getCustomer() != null ? a.getCustomer().getId() : null);
        snap.put("customerName", a.getCustomer() != null ? a.getCustomer().getFullName() : null);
        snap.put("petId", a.getPet() != null ? a.getPet().getId() : null);
        snap.put("petName", a.getPet() != null ? a.getPet().getName() : null);
        snap.put("startAt", a.getStartAt() != null ? a.getStartAt().toString() : null);
        snap.put("endAt", a.getEndAt() != null ? a.getEndAt().toString() : null);
        snap.put("totalDurationMinutes", a.getTotalDurationMinutes());
        snap.put("estimatedTotalPrice", a.getEstimatedTotalPrice());
        snap.put("status", a.getStatus() != null ? a.getStatus().name() : null);
        snap.put("notes", a.getNotes());
        return snap;
    }

    private void snapshotStepsForAppointmentTasks(Long organizationId, Appointment appointment) {
        List<CareStepInstance> toSave = new ArrayList<>();
        for (AppointmentTask task : appointment.getTasks()) {
            if (task.getCatalog() == null) {
                continue;
            }
            List<CatalogStepSnapshot> snapshots = stepTemplateService.createExecutionSnapshots(
                    organizationId, task.getCatalog().getId()
            );
            int order = 1;
            for (CatalogStepSnapshot snap : snapshots) {
                CareStepInstance instance = new CareStepInstance();
                instance.setAppointmentTask(task);
                instance.setStepOrder(order++);
                instance.setTitleSnapshot(snap.title());
                instance.setInstructionsSnapshot(snap.instructions());
                instance.setRequirePhotoSnapshot(snap.requirePhoto());
                instance.setRequired(true);
                instance.setAdHoc(false);
                instance.setStatus(CareStepStatus.PENDING);
                toSave.add(instance);
            }
        }
        if (!toSave.isEmpty()) {
            careStepInstanceRepository.saveAllAndFlush(toSave);
        }
    }

    private SnapshotCalculation buildTaskSnapshotsFromCatalog(Long organizationId, List<Long> catalogIds) {
        if (catalogIds == null || catalogIds.isEmpty()) {
            throw new BusinessRuleException("Lịch hẹn phải có ít nhất một dịch vụ.");
        }

        int totalMinutes = 0;
        BigDecimal totalPrice = BigDecimal.ZERO;
        List<AppointmentTask> tasks = new ArrayList<>();
        int sortOrder = 1;

        for (Long catalogId : catalogIds) {
            if (catalogId == null || catalogId <= 0) {
                throw new BusinessRuleException("Danh sách dịch vụ chứa mã không hợp lệ.");
            }
            CareTaskCatalog item = catalogRepository.findVisibleByIdForOrganization(catalogId, organizationId)
                    .orElseThrow(() -> new BusinessRuleException(
                            "Dịch vụ #" + catalogId + " không tồn tại hoặc không thuộc phạm vi cửa hàng."
                    ));
            if (item.getStatus() != CatalogItemStatus.ACTIVE) {
                throw new BusinessRuleException("Dịch vụ \"" + item.getName() + "\" hiện đã ngừng cung cấp.");
            }
            if (item.getDefaultDurationMinutes() == null || item.getDefaultDurationMinutes() <= 0) {
                throw new BusinessRuleException("Thời lượng của dịch vụ \"" + item.getName() + "\" không hợp lệ.");
            }

            AppointmentTask task = new AppointmentTask();
            task.setCatalog(item);
            task.setTaskNameSnapshot(item.getName());
            task.setDurationMinutesSnapshot(item.getDefaultDurationMinutes());
            task.setPriceSnapshot(item.getBasePrice());
            task.setSortOrder(sortOrder++);
            task.setStatus(AppointmentTaskStatus.PENDING);

            tasks.add(task);
            totalMinutes += item.getDefaultDurationMinutes();
            totalPrice = totalPrice.add(item.getBasePrice());
        }

        if (totalMinutes <= 0) {
            throw new BusinessRuleException("Tổng thời lượng lịch hẹn phải lớn hơn 0 phút.");
        }
        return new SnapshotCalculation(tasks, totalMinutes, totalPrice);
    }

    private Customer validateActiveShopCustomer(Long organizationId, Long customerId) {
        if (customerId == null || customerId <= 0) {
            throw new BusinessRuleException("Vui lòng chọn khách hàng hợp lệ.");
        }
        Customer customer = customerRepository.findByIdAndOrganizationId(customerId, organizationId)
                .orElseThrow(() -> new BusinessRuleException("Khách hàng không tồn tại trong cửa hàng hiện tại."));
        if (customer.getStatus() != CustomerStatus.ACTIVE) {
            throw new BusinessRuleException("Khách hàng \"" + customer.getFullName() + "\" hiện đã ngừng hoạt động.");
        }
        return customer;
    }

    private Pet lockAndValidateServicedPet(
            Long organizationId,
            Customer customer,
            Long petId,
            LocalDateTime startAt,
            LocalDateTime endAt,
            Long excludeAppointmentId
    ) {
        if (petId == null || petId <= 0) {
            throw new BusinessRuleException("Vui lòng chọn thú cưng hợp lệ.");
        }
        // Acquire PESSIMISTIC_WRITE lock on Pet first (canonical lock order: Pet -> Employee)
        Pet pet = petRepository.findByIdForUpdate(petId)
                .orElseThrow(() -> new BusinessRuleException("Không tìm thấy hồ sơ thú cưng."));
        if (pet.getStatus() != PetStatus.ACTIVE) {
            throw new BusinessRuleException("Thú cưng \"" + pet.getName() + "\" hiện đang ở trạng thái lưu trữ.");
        }

        boolean belongsToCustomerInShop = pet.getOrganization() != null
                && pet.getOrganization().getId().equals(organizationId)
                && pet.getCustomer() != null
                && pet.getCustomer().getId().equals(customer.getId());
        boolean linkedToShop = petLinkRepository.existsByOrganizationIdAndPetIdAndStatus(
                organizationId, pet.getId(), OrganizationPetLinkStatus.ACTIVE
        );

        if (!belongsToCustomerInShop && !linkedToShop) {
            throw new BusinessRuleException("Thú cưng \"" + pet.getName() + "\" không thuộc phạm vi phục vụ của cửa hàng.");
        }

        boolean petOverlaps = appointmentRepository.existsOverlappingPetAppointment(
                pet.getId(), startAt, endAt, AppointmentStaffService.BUSY_APPOINTMENT_STATUSES, excludeAppointmentId
        );
        if (petOverlaps) {
            throw new BusinessRuleException(
                    "Thú cưng \"" + pet.getName() + "\" đã có lịch hẹn khác bị chồng giờ trong khung giờ này."
            );
        }
        return pet;
    }

    private void requireAppointmentViewPermission(Long userId, Long organizationId) {
        boolean canViewAll = organizationAccessGuard.hasPermission(userId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_ALL);
        if (canViewAll) {
            organizationAccessGuard.requirePermission(userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_VIEW_ALL);
            return;
        }
        organizationAccessGuard.requirePermission(userId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.APPOINTMENT_VIEW_OWN);
    }

    private Appointment requireAppointmentInOrganization(Long organizationId, Long appointmentId) {
        if (appointmentId == null || appointmentId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy lịch hẹn.");
        }
        return appointmentRepository.findWithDetailsByIdAndOrganizationId(appointmentId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch hẹn trong cửa hàng hiện tại."));
    }

    private record SnapshotCalculation(
            List<AppointmentTask> tasks,
            int totalDurationMinutes,
            BigDecimal estimatedTotalPrice
    ) {
    }
}
