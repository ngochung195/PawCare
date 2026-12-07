package com.pawcare.execution.service;

import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.admin.service.AdminAuditLogService;
import com.pawcare.appointment.entity.Appointment;
import com.pawcare.appointment.entity.AppointmentStatus;
import com.pawcare.appointment.entity.AppointmentTask;
import com.pawcare.appointment.repository.AppointmentRepository;
import com.pawcare.appointment.repository.AppointmentStaffRepository;
import com.pawcare.appointment.service.AppointmentStaffService;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.common.storage.FileStorageRegistry;
import com.pawcare.common.storage.FileStorageService;
import com.pawcare.common.storage.ImageUploadValidator;
import com.pawcare.common.storage.LoadedFile;
import com.pawcare.common.storage.StoreFileRequest;
import com.pawcare.common.storage.StoredFile;
import com.pawcare.execution.dto.CarePhotoDto;
import com.pawcare.execution.entity.CarePhoto;
import com.pawcare.execution.entity.CarePhotoType;
import com.pawcare.execution.entity.CareStepInstance;
import com.pawcare.execution.repository.CarePhotoRepository;
import com.pawcare.execution.repository.CareStepInstanceRepository;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.rbac.service.PermissionMatrix;
import com.pawcare.security.OrganizationAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;

@Service
@Transactional(readOnly = true)
public class CarePhotoService {

    public record ProtectedPhotoContent(
            byte[] content,
            String contentType,
            String originalFilename
    ) {
    }

    private final CarePhotoRepository carePhotoRepository;
    private final AppointmentRepository appointmentRepository;
    private final AppointmentStaffRepository appointmentStaffRepository;
    private final AppointmentStaffService appointmentStaffService;
    private final CareStepInstanceRepository careStepInstanceRepository;
    private final UserRepository userRepository;
    private final OrganizationAccessGuard organizationAccessGuard;
    private final ImageUploadValidator imageUploadValidator;
    private final FileStorageRegistry fileStorageRegistry;
    private final AdminAuditLogService auditLogService;

    @Autowired
    public CarePhotoService(
            CarePhotoRepository carePhotoRepository,
            AppointmentRepository appointmentRepository,
            AppointmentStaffRepository appointmentStaffRepository,
            AppointmentStaffService appointmentStaffService,
            CareStepInstanceRepository careStepInstanceRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard,
            ImageUploadValidator imageUploadValidator,
            FileStorageRegistry fileStorageRegistry,
            AdminAuditLogService auditLogService
    ) {
        this.carePhotoRepository = carePhotoRepository;
        this.appointmentRepository = appointmentRepository;
        this.appointmentStaffRepository = appointmentStaffRepository;
        this.appointmentStaffService = appointmentStaffService;
        this.careStepInstanceRepository = careStepInstanceRepository;
        this.userRepository = userRepository;
        this.organizationAccessGuard = organizationAccessGuard;
        this.imageUploadValidator = imageUploadValidator;
        this.fileStorageRegistry = fileStorageRegistry;
        this.auditLogService = auditLogService;
    }

    public CarePhotoService(
            CarePhotoRepository carePhotoRepository,
            AppointmentRepository appointmentRepository,
            AppointmentStaffRepository appointmentStaffRepository,
            AppointmentStaffService appointmentStaffService,
            CareStepInstanceRepository careStepInstanceRepository,
            UserRepository userRepository,
            OrganizationAccessGuard organizationAccessGuard,
            ImageUploadValidator imageUploadValidator,
            FileStorageRegistry fileStorageRegistry
    ) {
        this(carePhotoRepository, appointmentRepository, appointmentStaffRepository, appointmentStaffService,
                careStepInstanceRepository, userRepository, organizationAccessGuard, imageUploadValidator,
                fileStorageRegistry, null);
    }

    public List<CarePhotoDto> listPhotosForAppointment(
            Long actorUserId,
            Long organizationId,
            Long appointmentId
    ) {
        requirePhotoViewAccess(actorUserId, organizationId, appointmentId);
        return carePhotoRepository.findByOrganizationIdAndAppointmentId(organizationId, appointmentId)
                .stream()
                .map(CarePhotoDto::from)
                .toList();
    }

    @Transactional
    public CarePhotoDto uploadPhoto(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            Long appointmentTaskId,
            Long careStepInstanceId,
            CarePhotoType imageType,
            MultipartFile file
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EXECUTION_PERFORM
        );
        Appointment appointment = appointmentRepository.findWithDetailsByIdAndOrganizationId(appointmentId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch hẹn thuộc cửa hàng hiện tại."));

        boolean canManage = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.APPOINTMENT_MANAGE
        );
        if (!canManage) {
            appointmentStaffService.requireAssignedActiveEmployee(organizationId, appointmentId, actorUserId);
        }
        if (appointment.getStatus() == AppointmentStatus.CANCELLED || appointment.getStatus() == AppointmentStatus.NO_SHOW) {
            throw new BusinessRuleException("Không thể tải ảnh cho lịch hẹn đã hủy hoặc khách không đến.");
        }

        AppointmentTask resolvedTask = null;
        CareStepInstance resolvedStep = null;

        if (careStepInstanceId != null) {
            resolvedStep = careStepInstanceRepository.findByIdAndOrganizationId(careStepInstanceId, organizationId)
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy bước thực hiện thuộc cửa hàng hiện tại."));
            if (!resolvedStep.getAppointmentTask().getAppointment().getId().equals(appointmentId)) {
                throw new BusinessRuleException("Bước thực hiện không thuộc lịch hẹn này.");
            }
            resolvedTask = resolvedStep.getAppointmentTask();
        } else if (appointmentTaskId != null) {
            resolvedTask = appointment.getTasks().stream()
                    .filter(t -> t.getId().equals(appointmentTaskId))
                    .findFirst()
                    .orElseThrow(() -> new BusinessRuleException("Dịch vụ không thuộc lịch hẹn này."));
        }

        ImageUploadValidator.ValidatedImage validated = imageUploadValidator.validate(file);
        FileStorageService storage = fileStorageRegistry.activeStorage();
        String prefix = "org-" + organizationId + "/appt-" + appointmentId;
        StoredFile stored = storage.store(new StoreFileRequest(
                prefix,
                validated.extension(),
                validated.contentType(),
                validated.content()
        ));

        User uploader = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người tải lên."));

        CarePhoto photo = new CarePhoto();
        photo.setOrganization(appointment.getOrganization());
        photo.setAppointment(appointment);
        photo.setAppointmentTask(resolvedTask);
        photo.setCareStepInstance(resolvedStep);
        photo.setPet(appointment.getPet());
        photo.setImageType(imageType != null ? imageType : CarePhotoType.OTHER);
        photo.setStorageProvider(stored.provider());
        photo.setObjectKey(stored.objectKey());
        photo.setOriginalFilename(validated.safeOriginalFilename());
        photo.setContentType(validated.contentType());
        photo.setFileSize(stored.fileSize());
        photo.setUploadedBy(uploader);
        photo.setUploadedAt(Instant.now());

        CarePhoto saved = carePhotoRepository.saveAndFlush(photo);
        if (auditLogService != null) {
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("photoId", saved.getId());
            after.put("appointmentId", appointmentId);
            after.put("imageType", saved.getImageType() != null ? saved.getImageType().name() : null);
            after.put("originalFilename", saved.getOriginalFilename());
            after.put("contentType", saved.getContentType());
            after.put("fileSize", saved.getFileSize());
            auditLogService.recordEvent(
                    organizationId,
                    actorUserId,
                    AuditAction.CARE_PHOTO_UPLOADED,
                    "CARE_PHOTO",
                    saved.getId(),
                    AuditResult.SUCCESS,
                    "Tải lên ảnh minh chứng (" + saved.getImageType().name() + ") cho lịch hẹn #" + appointmentId + ".",
                    null,
                    after
            );
        }
        return CarePhotoDto.from(saved);
    }

    /**
     * Permission-checked read of a private care photo.
     * Prevents cross-shop access and routes loading to the exact provider stored on the photo record.
     */
    public ProtectedPhotoContent loadProtectedPhoto(
            Long actorUserId,
            Long organizationId,
            Long photoId
    ) {
        organizationAccessGuard.requireMembership(actorUserId, organizationId);
        CarePhoto photo = carePhotoRepository.findByIdAndOrganizationId(photoId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy ảnh chăm sóc thuộc cửa hàng hiện tại."));

        requirePhotoViewAccess(actorUserId, organizationId, photo.getAppointment().getId());

        FileStorageService storage = fileStorageRegistry.resolve(photo.getStorageProvider());
        LoadedFile loaded = storage.load(photo.getObjectKey());
        return new ProtectedPhotoContent(loaded.content(), photo.getContentType(), photo.getOriginalFilename());
    }

    @Transactional
    public void deletePhoto(
            Long actorUserId,
            Long organizationId,
            Long appointmentId,
            Long photoId
    ) {
        organizationAccessGuard.requirePermission(
                actorUserId, organizationId, OrganizationType.PET_SHOP, PermissionMatrix.EXECUTION_PERFORM
        );
        CarePhoto photo = carePhotoRepository.findByIdAndOrganizationId(photoId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy ảnh chăm sóc thuộc cửa hàng hiện tại."));
        if (!photo.getAppointment().getId().equals(appointmentId)) {
            throw new BusinessRuleException("Ảnh không thuộc lịch hẹn #" + appointmentId + ".");
        }

        boolean canManage = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.APPOINTMENT_MANAGE
        );
        if (!canManage) {
            appointmentStaffService.requireAssignedActiveEmployee(organizationId, appointmentId, actorUserId);
            if (photo.getAppointment().getStatus() == AppointmentStatus.COMPLETED) {
                throw new BusinessRuleException("Lịch hẹn đã hoàn thành, chỉ quản lý mới có quyền xóa ảnh lịch sử.");
            }
        }

        FileStorageService storage = fileStorageRegistry.resolve(photo.getStorageProvider());
        String keyToDelete = photo.getObjectKey();
        carePhotoRepository.delete(photo);
        carePhotoRepository.flush();
        storage.delete(keyToDelete);
    }

    private void requirePhotoViewAccess(Long actorUserId, Long organizationId, Long appointmentId) {
        organizationAccessGuard.requireMembership(actorUserId, organizationId);
        boolean canViewAll = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_ALL
        );
        if (canViewAll) {
            return;
        }
        boolean canViewOwnOrPerform = organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.APPOINTMENT_VIEW_OWN
        ) || organizationAccessGuard.hasPermission(
                actorUserId, organizationId, PermissionMatrix.EXECUTION_PERFORM
        );
        if (!canViewOwnOrPerform) {
            throw new BusinessRuleException("Bạn không có quyền xem ảnh dịch vụ của cửa hàng này.");
        }
        boolean isAssigned = appointmentStaffRepository.existsActiveAssignmentForUser(
                organizationId, appointmentId, actorUserId
        );
        if (!isAssigned) {
            throw new BusinessRuleException("Bạn chỉ có thể xem ảnh của các lịch hẹn được phân công cho mình.");
        }
    }
}
