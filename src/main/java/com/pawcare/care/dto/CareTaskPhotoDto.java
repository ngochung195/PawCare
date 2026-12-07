package com.pawcare.care.dto;

import com.pawcare.care.entity.CareTaskPhoto;
import com.pawcare.care.entity.CareTaskPhotoType;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Public-safe DTO for Household care task photos.
 * Intentionally omits internal storage objectKey and filesystem paths.
 */
public record CareTaskPhotoDto(
        Long id,
        Long careTaskId,
        Long careTaskStepId,
        Long careLogId,
        Long petId,
        LocalDate occurrenceDate,
        CareTaskPhotoType imageType,
        String imageTypeDisplayName,
        String originalFilename,
        String contentType,
        Long fileSize,
        String caption,
        Long uploadedByUserId,
        String uploadedByName,
        Instant uploadedAt,
        String uploadedAtFormatted,
        String contentUrl,
        boolean canDelete
) {
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public static CareTaskPhotoDto from(CareTaskPhoto photo, boolean canDelete) {
        return new CareTaskPhotoDto(
                photo.getId(),
                photo.getCareTask().getId(),
                photo.getCareTaskStep() != null ? photo.getCareTaskStep().getId() : null,
                photo.getCareLog() != null ? photo.getCareLog().getId() : null,
                photo.getPet().getId(),
                photo.getOccurrenceDate(),
                photo.getImageType(),
                photo.getImageType().getDisplayName(),
                photo.getOriginalFilename(),
                photo.getContentType(),
                photo.getFileSize(),
                photo.getCaption(),
                photo.getUploadedBy().getId(),
                photo.getUploadedBy().getFullName(),
                photo.getUploadedAt(),
                photo.getUploadedAt() != null ? photo.getUploadedAt().atZone(VN_ZONE).format(DT_FMT) : null,
                "/care/photos/" + photo.getId() + "/content",
                canDelete
        );
    }
}
