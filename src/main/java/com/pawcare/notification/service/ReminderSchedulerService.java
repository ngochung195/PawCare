package com.pawcare.notification.service;

import com.pawcare.notification.repository.ReminderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class ReminderSchedulerService {

    private static final Logger log = LoggerFactory.getLogger(ReminderSchedulerService.class);
    private static final Duration STALE_PROCESSING_TIMEOUT = Duration.ofMinutes(5);

    private final ReminderRepository reminderRepository;
    private final ReminderDispatchWorker dispatchWorker;
    private final Clock clock;

    public ReminderSchedulerService(
            ReminderRepository reminderRepository,
            ReminderDispatchWorker dispatchWorker,
            Clock clock
    ) {
        this.reminderRepository = reminderRepository;
        this.dispatchWorker = dispatchWorker;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${pawcare.scheduler.reminder-delay-ms:60000}")
    public void scheduledProcessDueReminders() {
        processDueReminders(Instant.now(clock));
    }

    public int processDueReminders() {
        return processDueReminders(Instant.now(clock));
    }

    public int processDueReminders(Instant referenceNow) {
        dispatchWorker.recoverStaleProcessing(referenceNow.minus(STALE_PROCESSING_TIMEOUT), referenceNow);

        List<Long> dueIds = reminderRepository.findDuePendingReminderIds(referenceNow);
        int dispatchedCount = 0;

        for (Long reminderId : dueIds) {
            try {
                if (dispatchWorker.dispatchSingleReminder(reminderId, referenceNow)) {
                    dispatchedCount++;
                }
            } catch (Exception ex) {
                log.error("Failed to dispatch reminderId={}: {}", reminderId, ex.getMessage(), ex);
            }
        }
        return dispatchedCount;
    }
}
