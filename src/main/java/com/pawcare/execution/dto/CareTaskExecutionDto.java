package com.pawcare.execution.dto;

import com.pawcare.appointment.entity.AppointmentTask;
import com.pawcare.appointment.entity.AppointmentTaskStatus;

import java.util.List;

public record CareTaskExecutionDto(
        Long taskId,
        Integer sortOrder,
        String taskNameSnapshot,
        Integer durationMinutesSnapshot,
        AppointmentTaskStatus status,
        List<CareStepInstanceDto> steps,
        int totalSteps,
        int resolvedSteps
) {

    public int progressPercent() {
        if (totalSteps <= 0) {
            return status == AppointmentTaskStatus.COMPLETED ? 100 : 0;
        }
        return (int) Math.round((resolvedSteps * 100.0) / totalSteps);
    }

    public static CareTaskExecutionDto from(AppointmentTask task, List<CareStepInstanceDto> steps) {
        int resolved = (int) steps.stream().filter(CareStepInstanceDto::isResolved).count();
        return new CareTaskExecutionDto(
                task.getId(),
                task.getSortOrder(),
                task.getTaskNameSnapshot(),
                task.getDurationMinutesSnapshot(),
                task.getStatus(),
                steps,
                steps.size(),
                resolved
        );
    }
}
