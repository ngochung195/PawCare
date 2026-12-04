package com.pawcare.journal.dto;

import com.pawcare.appointment.dto.AppointmentDetailDto;
import com.pawcare.appointment.dto.AppointmentStaffDto;
import com.pawcare.execution.dto.CarePhotoDto;
import com.pawcare.execution.dto.CareTaskExecutionDto;

import java.util.List;

public record CareJournalDetailDto(
        AppointmentDetailDto appointment,
        List<AppointmentStaffDto> staffMembers,
        List<CareTaskExecutionDto> tasks,
        List<CarePhotoDto> beforePhotos,
        List<CarePhotoDto> afterPhotos,
        List<CarePhotoDto> otherPhotos,
        int totalSteps,
        int completedSteps,
        int skippedSteps
) {

    public boolean hasBeforeAfterComparison() {
        return !beforePhotos.isEmpty() || !afterPhotos.isEmpty();
    }
}
