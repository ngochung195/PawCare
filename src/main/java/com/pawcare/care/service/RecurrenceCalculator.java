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
        return occursOnDate(
                task.getRecurrenceType(),
                task.getRecurrenceInterval(),
                task.getNextOccurrenceDate(),
                task.getEndDate(),
                targetDate
        );
    }

    public boolean occursOnDate(
            RecurrenceType recurrenceType,
            int recurrenceInterval,
            LocalDate anchorDate,
            LocalDate endDate,
            LocalDate targetDate
    ) {
        if (recurrenceType == null || anchorDate == null || targetDate == null) {
            return false;
        }
        if (targetDate.isBefore(anchorDate)) {
            return false;
        }
        if (endDate != null && targetDate.isAfter(endDate)) {
            return false;
        }

        int interval = Math.max(1, recurrenceInterval);
        return switch (recurrenceType) {
            case NONE -> targetDate.equals(anchorDate);
            case DAILY, CUSTOM_DAYS -> ChronoUnit.DAYS.between(anchorDate, targetDate) % interval == 0;
            case WEEKLY -> {
                long daysBetween = ChronoUnit.DAYS.between(anchorDate, targetDate);
                yield daysBetween % (7L * interval) == 0;
            }
            case MONTHLY -> {
                if (targetDate.equals(anchorDate)) {
                    yield true;
                }
                int step = 1;
                LocalDate cursor = anchorDate.plusMonths((long) step * interval);
                while (cursor.isBefore(targetDate) && step < 240) {
                    step++;
                    cursor = anchorDate.plusMonths((long) step * interval);
                }
                yield cursor.equals(targetDate);
            }
        };
    }
}
