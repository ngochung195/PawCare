package com.pawcare.notification.service;

import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.health.entity.HealthRecordStatus;
import com.pawcare.health.entity.Vaccination;
import com.pawcare.health.repository.VaccinationRepository;
import com.pawcare.notification.entity.Notification;
import com.pawcare.notification.entity.NotificationStatus;
import com.pawcare.notification.entity.Reminder;
import com.pawcare.notification.entity.ReminderSourceType;
import com.pawcare.notification.entity.ReminderStatus;
import com.pawcare.notification.repository.NotificationRepository;
import com.pawcare.notification.repository.ReminderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

@Service
public class ReminderDispatchWorker {

    private static final Logger log = LoggerFactory.getLogger(ReminderDispatchWorker.class);

    private final ReminderRepository reminderRepository;
    private final NotificationRepository notificationRepository;
    private final CareTaskRepository careTaskRepository;
    private final VaccinationRepository vaccinationRepository;

    public ReminderDispatchWorker(
            ReminderRepository reminderRepository,
            NotificationRepository notificationRepository,
            CareTaskRepository careTaskRepository,
            VaccinationRepository vaccinationRepository
    ) {
        this.reminderRepository = reminderRepository;
        this.notificationRepository = notificationRepository;
        this.careTaskRepository = careTaskRepository;
        this.vaccinationRepository = vaccinationRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int recoverStaleProcessing(Instant staleBefore, Instant now) {
        int recovered = reminderRepository.recoverStaleProcessingReminders(staleBefore, now);
        if (recovered > 0) {
            log.warn("Recovered {} stale PROCESSING reminders back to PENDING", recovered);
        }
        return recovered;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean dispatchSingleReminder(Long reminderId, Instant now) {
        // Atomic conditional UPDATE prevents concurrent workers from processing the same reminder
        int claimed = reminderRepository.claimForProcessing(reminderId, now);
        if (claimed == 0) {
            return false;
        }

        Reminder reminder = reminderRepository.findByIdWithDetails(reminderId).orElse(null);
        if (reminder == null) {
            return false;
        }

        // Check if linked source entity was cancelled or closed since reminder creation
        if (isSourceObsolete(reminder)) {
            reminder.setStatus(ReminderStatus.CANCELLED);
            reminderRepository.save(reminder);
            return false;
        }

        String notifDedupKey = buildNotificationDedupKey(reminder);
        boolean createdNew = false;

        if (!notificationRepository.existsByDedupKey(notifDedupKey)) {
            Notification notification = new Notification();
            notification.setUser(reminder.getRecipient());
            notification.setHousehold(reminder.getHousehold());
            notification.setReminder(reminder);
            notification.setType(reminder.getSourceType());
            notification.setTitle(reminder.getTitle());
            notification.setMessage(reminder.getContent());
            notification.setTargetUrl(reminder.getTargetUrl());
            notification.setDedupKey(notifDedupKey);
            notification.setStatus(NotificationStatus.UNREAD);

            try {
                notificationRepository.saveAndFlush(notification);
                createdNew = true;
            } catch (DataIntegrityViolationException ex) {
                log.info("Notification already exists for dedupKey={} (idempotent skip)", notifDedupKey);
            }
        }

        reminder.setStatus(ReminderStatus.SENT);
        reminder.setSentAt(now);
        reminderRepository.save(reminder);
        return createdNew;
    }

    public static String buildNotificationDedupKey(Reminder reminder) {
        return "NOTIF:REMINDER:" + reminder.getId() + ":AT:" + reminder.getTriggerAt().getEpochSecond();
    }

    private boolean isSourceObsolete(Reminder reminder) {
        if (reminder.getSourceId() == null) {
            return false;
        }
        if (reminder.getSourceType() == ReminderSourceType.CARE_TASK) {
            Optional<CareTask> taskOpt = careTaskRepository.findById(reminder.getSourceId());
            return taskOpt.isEmpty() || taskOpt.get().getStatus() != CareTaskStatus.PENDING;
        }
        if (reminder.getSourceType() == ReminderSourceType.VACCINATION) {
            Optional<Vaccination> vacOpt = vaccinationRepository.findById(reminder.getSourceId());
            return vacOpt.isEmpty() || vacOpt.get().getStatus() != HealthRecordStatus.ACTIVE;
        }
        return false;
    }
}
