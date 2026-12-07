package com.pawcare.care.service;

import com.pawcare.care.dto.CareTaskPhotoDto;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskPhoto;
import com.pawcare.care.entity.CareTaskPhotoType;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskStep;
import com.pawcare.care.repository.CareTaskPhotoRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.care.repository.CareTaskStepRepository;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.common.storage.FileStorageRegistry;
import com.pawcare.common.storage.FileStorageService;
import com.pawcare.common.storage.ImageUploadValidator;
import com.pawcare.common.storage.LoadedFile;
import com.pawcare.common.storage.StoreFileRequest;
import com.pawcare.common.storage.StoredFile;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class CareTaskPhotoService {

    private static final Logger log = LoggerFactory.getLogger(CareTaskPhotoService.class);
    private static final int MAX_PHOTOS_PER_OCCURRENCE = 12;
    private static final int MAX_CAPTION_LENGTH = 255;

    public record ProtectedPhotoContent(
            byte[] content,
            String contentType,
            String originalFilename
    ) {
    }

    private final CareTaskPhotoRepository photoRepository;
    private final CareTaskRepository careTaskRepository;
    private final CareTaskStepRepository stepRepository;
    private final UserRepository userRepository;
    private final HouseholdAccessGuard accessGuard;
    private final ImageUploadValidator imageUploadValidator;
    private final FileStorageRegistry fileStorageRegistry;

    public CareTaskPhotoService(
            CareTaskPhotoRepository photoRepository,
            CareTaskRepository careTaskRepository,
            CareTaskStepRepository stepRepository,
            UserRepository userRepository,
            HouseholdAccessGuard accessGuard,
            ImageUploadValidator imageUploadValidator,
            FileStorageRegistry fileStorageRegistry
    ) {
        this.photoRepository = photoRepository;
        this.careTaskRepository = careTaskRepository;
        this.stepRepository = stepRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
        this.imageUploadValidator = imageUploadValidator;
        this.fileStorageRegistry = fileStorageRegistry;
    }

    public List<CareTaskPhotoDto> listPhotosForTask(Long actorUserId, Long householdId, Long taskId) {
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(actorUserId, householdId);
        CareTask task = requireTaskInHousehold(taskId, householdId);

        LocalDate displayDate = task.getNextOccurrenceDate() != null ? task.getNextOccurrenceDate() : task.getStartDate();
        if (displayDate == null) {
            return List.of();
        }
        return photoRepository.findByHouseholdTaskAndOccurrence(householdId, task.getId(), displayDate)
                .stream()
                .map(p -> CareTaskPhotoDto.from(p, canDeletePhoto(membership, task, p)))
                .toList();
    }

    @Transactional
    public CareTaskPhotoDto uploadPhoto(
            Long actorUserId,
            Long householdId,
            Long taskId,
            CareTaskPhotoType imageType,
            Long stepId,
            String caption,
            MultipartFile file
    ) {
        HouseholdMember membership = accessGuard.requireActiveMember(actorUserId, householdId);
        CareTask task = requireTaskInHousehold(taskId, householdId);
        if (task.getStatus() != CareTaskStatus.PENDING || task.getNextOccurrenceDate() == null) {
            throw new BusinessRuleException("Chỉ có thể tải ảnh minh chứng cho lịch chăm sóc đang Chờ thực hiện.");
        }
        if (!task.getPet().getHousehold().getId().equals(householdId)) {
            throw new AccessDeniedHouseholdException("Thú cưng của lịch không thuộc hộ gia đình hiện tại.");
        }

        LocalDate occDate = task.getNextOccurrenceDate();
        List<CareTaskPhoto> existingPhotos = photoRepository.findByHouseholdTaskAndOccurrence(
                householdId, task.getId(), occDate
        );
        if (existingPhotos.size() >= MAX_PHOTOS_PER_OCCURRENCE) {
            throw new BusinessRuleException(
                    "Mỗi lượt chăm sóc chỉ hỗ trợ tối đa " + MAX_PHOTOS_PER_OCCURRENCE + " ảnh minh chứng."
            );
        }

        CareTaskStep resolvedStep = null;
        if (stepId != null) {
            resolvedStep = stepRepository.findByIdAndHouseholdId(stepId, householdId)
                    .orElseThrow(() -> new AccessDeniedHouseholdException("Bước thực hiện không thuộc hộ gia đình hiện tại."));
            if (!resolvedStep.getCareTask().getId().equals(task.getId())) {
                throw new BusinessRuleException("Bước thực hiện không thuộc lịch chăm sóc này.");
            }
        }

        String cleanCaption = normalizeCaption(caption);
        ImageUploadValidator.ValidatedImage validated = imageUploadValidator.validate(file);

        User uploader = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người tải lên."));

        FileStorageService storage = fileStorageRegistry.activeStorage();
        // Opaque date-partitioned prefix (does not leak householdId/taskId in storage path)
        String prefix = "hh-care/" + YearMonth.now();
        StoredFile stored = storage.store(new StoreFileRequest(
                prefix,
                validated.extension(),
                validated.contentType(),
                validated.content()
        ));

        registerOrphanCleanupOnRollback(storage, stored.objectKey());

        try {
            CareTaskPhoto photo = new CareTaskPhoto();
            photo.setHousehold(task.getHousehold());
            photo.setCareTask(task);
            photo.setCareTaskStep(resolvedStep);
            photo.setPet(task.getPet());
            photo.setOccurrenceDate(occDate);
            photo.setImageType(imageType != null ? imageType : CareTaskPhotoType.OTHER);
            photo.setStorageProvider(stored.provider());
            photo.setObjectKey(stored.objectKey());
            photo.setOriginalFilename(validated.safeOriginalFilename());
            photo.setContentType(validated.contentType());
            photo.setFileSize(stored.fileSize());
            photo.setCaption(cleanCaption);
            photo.setUploadedBy(uploader);
            photo.setUploadedAt(Instant.now());

            CareTaskPhoto saved = photoRepository.saveAndFlush(photo);
            return CareTaskPhotoDto.from(saved, canDeletePhoto(membership, task, saved));
        } catch (RuntimeException ex) {
            safeDeletePhysicalFile(storage, stored.objectKey());
            throw ex;
        }
    }

    public ProtectedPhotoContent loadProtectedPhoto(Long actorUserId, Long householdId, Long photoId) {
        accessGuard.requireMemberAllowLocked(actorUserId, householdId);
        CareTaskPhoto photo = photoRepository.findByIdAndHouseholdId(photoId, householdId)
                .orElseThrow(() -> new AccessDeniedHouseholdException("Bạn không có quyền truy cập ảnh chăm sóc này."));

        FileStorageService storage = fileStorageRegistry.resolve(photo.getStorageProvider());
        LoadedFile loaded = storage.load(photo.getObjectKey());
        return new ProtectedPhotoContent(loaded.content(), photo.getContentType(), photo.getOriginalFilename());
    }

    @Transactional
    public void deletePhoto(Long actorUserId, Long householdId, Long taskId, Long photoId) {
        HouseholdMember membership = accessGuard.requireActiveMember(actorUserId, householdId);
        CareTaskPhoto photo = photoRepository.findByIdAndHouseholdId(photoId, householdId)
                .orElseThrow(() -> new AccessDeniedHouseholdException("Không tìm thấy ảnh chăm sóc thuộc hộ gia đình hiện tại."));

        if (!photo.getCareTask().getId().equals(taskId)) {
            throw new BusinessRuleException("Ảnh không thuộc lịch chăm sóc này.");
        }
        if (photo.getCareLog() != null) {
            throw new BusinessRuleException(
                    "Ảnh này đã được gắn vào Nhật ký chăm sóc, không thể xóa để bảo toàn lịch sử."
            );
        }
        if (!canDeletePhoto(membership, photo.getCareTask(), photo)) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền xóa ảnh minh chứng này.");
        }

        FileStorageService storage = fileStorageRegistry.resolve(photo.getStorageProvider());
        String keyToDelete = photo.getObjectKey();

        photoRepository.delete(photo);
        photoRepository.flush();

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safeDeletePhysicalFile(storage, keyToDelete);
                }
            });
        } else {
            safeDeletePhysicalFile(storage, keyToDelete);
        }
    }

    private boolean canDeletePhoto(HouseholdMember membership, CareTask task, CareTaskPhoto photo) {
        if (photo.getCareLog() != null) {
            return false;
        }
        Long uid = membership.getUser().getId();
        return membership.getRole() == HouseholdRole.OWNER
                || (task.getCreatedBy() != null && task.getCreatedBy().getId().equals(uid))
                || (photo.getUploadedBy() != null && photo.getUploadedBy().getId().equals(uid));
    }

    private CareTask requireTaskInHousehold(Long taskId, Long householdId) {
        CareTask task = careTaskRepository.findByIdWithDetails(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy lịch chăm sóc."));
        if (!task.getHousehold().getId().equals(householdId)) {
            throw new AccessDeniedHouseholdException("Lịch chăm sóc không thuộc hộ gia đình hiện tại.");
        }
        return task;
    }

    private String normalizeCaption(String caption) {
        if (caption == null || caption.isBlank()) {
            return null;
        }
        String trimmed = caption.trim();
        if (trimmed.length() > MAX_CAPTION_LENGTH) {
            throw new BusinessRuleException("Chú thích ảnh không được vượt quá " + MAX_CAPTION_LENGTH + " ký tự.");
        }
        return trimmed;
    }

    private void registerOrphanCleanupOnRollback(FileStorageService storage, String objectKey) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        safeDeletePhysicalFile(storage, objectKey);
                    }
                }
            });
        }
    }

    private void safeDeletePhysicalFile(FileStorageService storage, String objectKey) {
        try {
            storage.delete(objectKey);
        } catch (Exception ex) {
            log.warn("Failed to clean up physical photo file {}: {}", objectKey, ex.getMessage());
        }
    }
}
