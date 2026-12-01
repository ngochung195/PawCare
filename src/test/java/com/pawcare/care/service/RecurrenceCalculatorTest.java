package com.pawcare.care.service;

import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.RecurrenceType;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class RecurrenceCalculatorTest {

    private final RecurrenceCalculator calculator = new RecurrenceCalculator();

    @Test
    void calculatesNextOccurrenceForDailyWeeklyMonthlyAndCustomDays() {
        LocalDate base = LocalDate.of(2026, 5, 1);

        assertThat(calculator.calculateNextOccurrence(RecurrenceType.NONE, 1, base, null))
                .isEmpty();

        assertThat(calculator.calculateNextOccurrence(RecurrenceType.DAILY, 1, base, null))
                .contains(LocalDate.of(2026, 5, 2));

        assertThat(calculator.calculateNextOccurrence(RecurrenceType.WEEKLY, 1, base, null))
                .contains(LocalDate.of(2026, 5, 8));

        assertThat(calculator.calculateNextOccurrence(RecurrenceType.MONTHLY, 1, base, null))
                .contains(LocalDate.of(2026, 6, 1));

        assertThat(calculator.calculateNextOccurrence(RecurrenceType.CUSTOM_DAYS, 3, base, null))
                .contains(LocalDate.of(2026, 5, 4));
    }

    @Test
    void stopsGeneratingWhenNextOccurrenceExceedsEndDate() {
        LocalDate base = LocalDate.of(2026, 5, 10);
        LocalDate endDate = LocalDate.of(2026, 5, 12);

        Optional<LocalDate> within = calculator.calculateNextOccurrence(RecurrenceType.DAILY, 2, base, endDate);
        Optional<LocalDate> past = calculator.calculateNextOccurrence(RecurrenceType.DAILY, 3, base, endDate);

        assertThat(within).contains(LocalDate.of(2026, 5, 12));
        assertThat(past).isEmpty();
    }

    @Test
    void cancelledOrCompletedTaskNeverOccursOnFutureDates() {
        CareTask cancelled = new CareTask();
        cancelled.setRecurrenceType(RecurrenceType.DAILY);
        cancelled.setRecurrenceInterval(1);
        cancelled.setStatus(CareTaskStatus.CANCELLED);
        cancelled.setNextOccurrenceDate(LocalDate.of(2026, 5, 1));

        assertThat(calculator.occursOnDate(cancelled, LocalDate.of(2026, 5, 1))).isFalse();
        assertThat(calculator.occursOnDate(cancelled, LocalDate.of(2026, 5, 2))).isFalse();
    }
}
