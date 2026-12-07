package com.pawcare.care.dto;

import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.health.validation.ValidDateOrder;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

@ValidDateOrder(
        startField = "startDate",
        endField = "endDate",
        message = "Ngày kết thúc lặp không được trước ngày bắt đầu."
)
public class CareTaskForm {

    @NotNull(message = "Vui lòng chọn thú cưng.")
    private Long petId;

    /**
     * Multi-task catalog selection (Prompt 22.2.3).
     * Backend resolves names, durations, and end time exclusively from database catalogs.
     */
    private List<Long> catalogIds = new ArrayList<>();

    /**
     * Legacy transitional field for pre-22.2.4 forms/tests when catalogIds is empty.
     * Ignored whenever catalogIds is provided.
     */
    @Size(max = 150, message = "Tên công việc không vượt quá 150 ký tự.")
    private String title;

    private CareTaskType taskType = CareTaskType.FEEDING;

    @Size(max = 2000, message = "Mô tả không vượt quá 2000 ký tự.")
    private String description;

    @NotNull(message = "Vui lòng chọn mức độ ưu tiên.")
    private TaskPriority priority = TaskPriority.MEDIUM;

    @NotNull(message = "Vui lòng chọn kiểu lặp lại.")
    private RecurrenceType recurrenceType = RecurrenceType.NONE;

    @Min(value = 1, message = "Chu kỳ lặp phải lớn hơn hoặc bằng 1.")
    @Max(value = 365, message = "Chu kỳ lặp không vượt quá 365.")
    private int recurrenceInterval = 1;

    @NotNull(message = "Vui lòng chọn ngày bắt đầu.")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;

    @NotNull(message = "Vui lòng chọn giờ thực hiện.")
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime scheduledTime = LocalTime.of(8, 0);

    private Long assignedToUserId;

    public Long getPetId() {
        return petId;
    }

    public void setPetId(Long petId) {
        this.petId = petId;
    }

    public List<Long> getCatalogIds() {
        return catalogIds;
    }

    public void setCatalogIds(List<Long> catalogIds) {
        this.catalogIds = catalogIds != null ? new ArrayList<>(catalogIds) : new ArrayList<>();
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public CareTaskType getTaskType() {
        return taskType;
    }

    public void setTaskType(CareTaskType taskType) {
        this.taskType = taskType;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public TaskPriority getPriority() {
        return priority;
    }

    public void setPriority(TaskPriority priority) {
        this.priority = priority;
    }

    public RecurrenceType getRecurrenceType() {
        return recurrenceType;
    }

    public void setRecurrenceType(RecurrenceType recurrenceType) {
        this.recurrenceType = recurrenceType;
    }

    public int getRecurrenceInterval() {
        return recurrenceInterval;
    }

    public void setRecurrenceInterval(int recurrenceInterval) {
        this.recurrenceInterval = recurrenceInterval;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public LocalTime getScheduledTime() {
        return scheduledTime;
    }

    public void setScheduledTime(LocalTime scheduledTime) {
        this.scheduledTime = scheduledTime;
    }

    public Long getAssignedToUserId() {
        return assignedToUserId;
    }

    public void setAssignedToUserId(Long assignedToUserId) {
        this.assignedToUserId = assignedToUserId;
    }
}
