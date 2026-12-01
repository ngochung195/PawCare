package com.pawcare.care.service;

import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.RecurrenceType;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Component
public class RecurrenceCalculator {

    public Optional<LocalDate> calculateNextOccurrence(
            RecurrenceType recurrenceType,
            int interval,
            LocalDate currentOccurrence,
            LocalDate endDate
    ) {
        if (recurrenceType == null || recurrenceType == RecurrenceType.NONE || currentOccurrence == null) {
            return Optional.empty();
        }

        int safeInterval = Math.max(1, interval);
        LocalDate next = switch (recurrenceType) {
            case DAILY, CUSTOM_DAYS -> currentOccurrence.plusDays(safeInterval);
            case WEEKLY -> currentOccurrence.plusWeeks(safeInterval);
            case MONTHLY -> currentOccurrence.plusMonths(safeInterval);
            case NONE -> null;
        };

        if (next == null) {
            return Optional.empty();
        }
        if (endDate != null && next.isAfter(endDate)) {
            return Optional.empty();
        }
        return Optional.of(next);
    }

    public boolean occursOnDate(CareTask task, LocalDate targetDate) {
        if (task == null || targetDate == null) {
            return false;
        }
        if (task.getStatus() != CareTaskStatus.PENDING || task.getNextOccurrenceDate() == null) {
            return false;
        }
        LocalDate anchor = task.getNextOccurrenceDate();
        if (targetDate.isBefore(anchor)) {
            return false;
        }
        if (task.getEndDate() != null && targetDate.isAfter(task.getEndDate())) {
            return false;
        }

        int interval = Math.max(1, task.getRecurrenceInterval());
        return switch (task.getRecurrenceType()) {
            case NONE -> targetDate.equals(anchor);
            case DAILY, CUSTOM_DAYS -> ChronoUnit.DAYS.between(anchor, targetDate) % interval == 0;
            case WEEKLY -> {
                long daysBetween = ChronoUnit.DAYS.between(anchor, targetDate);
                yield daysBetween % (7L * interval) == 0;
            }
            case MONTHLY -> {
                LocalDate cursor = anchor;
                int guard = 0;
                while (cursor.isBefore(targetDate) && guard < 120) {
                    cursor = cursor.plusMonths(interval);
                    guard++;
                }
                yield cursor.equals(targetDate);
            }
        };
    }
}
