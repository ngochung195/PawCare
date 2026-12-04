package com.pawcare.execution.dto;

import com.pawcare.common.storage.StorageProvider;
import com.pawcare.execution.entity.CarePhoto;
import com.pawcare.execution.entity.CarePhotoType;

import java.time.Instant;

public record CarePhotoDto(
        Long id,
        Long organizationId,
        Long appointmentId,
        Long appointmentTaskId,
        String taskName,
        Long careStepInstanceId,
        String stepTitle,
        Long petId,
        CarePhotoType imageType,
        StorageProvider storageProvider,
        String originalFilename,
        String contentType,
        Long fileSize,
        String uploadedByName,
        Instant uploadedAt,
        String protectedContentUrl
) {

    public static CarePhotoDto from(CarePhoto photo) {
        return new CarePhotoDto(
                photo.getId(),
                photo.getOrganization().getId(),
                photo.getAppointment().getId(),
                photo.getAppointmentTask() != null ? photo.getAppointmentTask().getId() : null,
                photo.getAppointmentTask() != null ? photo.getAppointmentTask().getTaskNameSnapshot() : null,
                photo.getCareStepInstance() != null ? photo.getCareStepInstance().getId() : null,
                photo.getCareStepInstance() != null ? photo.getCareStepInstance().getTitleSnapshot() : null,
                photo.getPet().getId(),
                photo.getImageType(),
                photo.getStorageProvider(),
                photo.getOriginalFilename(),
                photo.getContentType(),
                photo.getFileSize(),
                photo.getUploadedBy().getFullName(),
                photo.getUploadedAt(),
                "/shop/photos/" + photo.getId() + "/content"
        );
    }
}
