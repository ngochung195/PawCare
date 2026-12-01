package com.pawcare.notification.service;

import com.pawcare.common.exception.AccessDeniedHouseholdException;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.notification.dto.ReminderDto;
import com.pawcare.notification.dto.ReminderForm;
import com.pawcare.notification.entity.Reminder;
import com.pawcare.notification.entity.ReminderSourceType;
import com.pawcare.notification.entity.ReminderStatus;
import com.pawcare.notification.repository.ReminderRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.security.HouseholdAccessGuard;
import com.pawcare.user.entity.User;
import com.pawcare.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ReminderService {

    private final ReminderRepository reminderRepository;
    private final HouseholdMemberRepository householdMemberRepository;
    private final PetRepository petRepository;
    private final UserRepository userRepository;
    private final HouseholdAccessGuard accessGuard;

    public ReminderService(
            ReminderRepository reminderRepository,
            HouseholdMemberRepository householdMemberRepository,
            PetRepository petRepository,
            UserRepository userRepository,
            HouseholdAccessGuard accessGuard
    ) {
        this.reminderRepository = reminderRepository;
        this.householdMemberRepository = householdMemberRepository;
        this.petRepository = petRepository;
        this.userRepository = userRepository;
        this.accessGuard = accessGuard;
    }

    public List<ReminderDto> listReminders(
            Long userId,
            Long householdId,
            ReminderStatus status,
            ReminderSourceType sourceType
    ) {
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, householdId);
        return reminderRepository.searchReminders(householdId, status, sourceType)
                .stream()
                .map(r -> ReminderDto.from(r, canManageReminder(membership, r)))
                .toList();
    }

    public ReminderDto getReminderDetail(Long userId, Long reminderId) {
        Reminder reminder = findReminderOrThrow(reminderId);
        HouseholdMember membership = accessGuard.requireMemberAllowLocked(userId, reminder.getHousehold().getId());
        return ReminderDto.from(reminder, canManageReminder(membership, reminder));
    }

    @Transactional
    public ReminderDto createReminder(Long userId, Long householdId, ReminderForm form) {
        HouseholdMember membership = accessGuard.requireActiveMember(userId, householdId);
        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));

        User recipient = resolveRecipient(householdId, form.getRecipientUserId());
        Pet pet = resolvePet(householdId, form.getPetId());
        Instant triggerAt = toVietnamInstant(form.getTriggerDate(), form.getTriggerTime());
        String dedupKey = buildDedupKey(householdId, form.getSourceType(), null, recipient.getId(), triggerAt, form.getTitle());

        if (reminderRepository.existsByDedupKey(dedupKey)) {
            throw new BusinessRuleException("Nhắc nhở tương tự vào thời điểm này đã tồn tại.");
        }

        Reminder reminder = new Reminder();
        reminder.setHousehold(membership.getHousehold());
        reminder.setPet(pet);
        reminder.setRecipient(recipient);
        reminder.setSourceType(form.getSourceType());
        reminder.setTitle(form.getTitle().trim());
        reminder.setContent(form.getContent().trim());
        reminder.setTargetUrl(resolveTargetUrl(form.getSourceType(), pet));
        reminder.setTriggerAt(triggerAt);
        reminder.setDedupKey(dedupKey);
        reminder.setStatus(ReminderStatus.PENDING);
        reminder.setCreatedBy(creator);

        try {
            Reminder saved = reminderRepository.saveAndFlush(reminder);
            return ReminderDto.from(saved, true);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException("Nhắc nhở này đã tồn tại (chống trùng lặp).");
        }
    }

    @Transactional
    public ReminderDto updateReminder(Long userId, Long reminderId, ReminderForm form) {
        Reminder reminder = findReminderOrThrow(reminderId);
        HouseholdMember membership = accessGuard.requireActiveMember(userId, reminder.getHousehold().getId());
        requireManagePermission(membership, reminder);

        if (reminder.getStatus() != ReminderStatus.PENDING) {
            throw new BusinessRuleException("Chỉ có thể chỉnh sửa nhắc nhở đang ở trạng thái Chờ nhắc.");
        }

        Long householdId = reminder.getHousehold().getId();
        User recipient = resolveRecipient(householdId, form.getRecipientUserId());
        Pet pet = resolvePet(householdId, form.getPetId());
        Instant newTriggerAt = toVietnamInstant(form.getTriggerDate(), form.getTriggerTime());
        String newDedupKey = buildDedupKey(
                householdId, form.getSourceType(), reminder.getSourceId(), recipient.getId(), newTriggerAt, form.getTitle()
        );

        reminder.setPet(pet);
        reminder.setRecipient(recipient);
        reminder.setSourceType(form.getSourceType());
        reminder.setTitle(form.getTitle().trim());
        reminder.setContent(form.getContent().trim());
        reminder.setTargetUrl(resolveTargetUrl(form.getSourceType(), pet));
        reminder.setTriggerAt(newTriggerAt);
        reminder.setDedupKey(newDedupKey);

        try {
            Reminder saved = reminderRepository.saveAndFlush(reminder);
            return ReminderDto.from(saved, true);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException("Đã tồn tại một nhắc nhở trùng thời điểm và nội dung.");
        }
    }

    @Transactional
    public void cancelReminder(Long userId, Long reminderId) {
        Reminder reminder = findReminderOrThrow(reminderId);
        HouseholdMember membership = accessGuard.requireActiveMember(userId, reminder.getHousehold().getId());
        requireManagePermission(membership, reminder);

        if (reminder.getStatus() != ReminderStatus.PENDING) {
            throw new BusinessRuleException("Chỉ có thể hủy nhắc nhở đang ở trạng thái Chờ nhắc.");
        }

        reminder.setStatus(ReminderStatus.CANCELLED);
        reminderRepository.save(reminder);
    }

    public static Instant toVietnamInstant(LocalDate date, LocalTime time) {
        return ZonedDateTime.of(date, time, ReminderDto.VN_ZONE).toInstant();
    }

    public static String buildDedupKey(
            Long householdId,
            ReminderSourceType sourceType,
            Long sourceId,
            Long recipientUserId,
            Instant triggerAt,
            String title
    ) {
        String normalizedTitle = title == null ? "" : title.trim().toLowerCase();
        int titleHash = normalizedTitle.hashCode();
        return "REM:" + householdId
                + ":" + sourceType.name()
                + ":" + (sourceId == null ? "0" : sourceId)
                + ":" + recipientUserId
                + ":" + triggerAt.getEpochSecond()
                + ":" + Integer.toHexString(titleHash);
    }

    private Reminder findReminderOrThrow(Long reminderId) {
        return reminderRepository.findByIdWithDetails(reminderId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy nhắc nhở."));
    }

    private User resolveRecipient(Long householdId, Long recipientUserId) {
        HouseholdMember member = householdMemberRepository
                .findActiveMembership(householdId, recipientUserId, MemberStatus.ACTIVE)
                .orElseThrow(() -> new BusinessRuleException("Người nhận nhắc nhở phải là thành viên đang hoạt động trong hộ gia đình."));
        return member.getUser();
    }

    private Pet resolvePet(Long householdId, Long petId) {
        if (petId == null) {
            return null;
        }
        Pet pet = petRepository.findByIdWithHousehold(petId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hồ sơ thú cưng."));
        if (!pet.getHousehold().getId().equals(householdId)) {
            throw new AccessDeniedHouseholdException("Thú cưng không thuộc hộ gia đình hiện tại.");
        }
        return pet;
    }

    private boolean canManageReminder(HouseholdMember membership, Reminder reminder) {
        return membership.getRole() == HouseholdRole.OWNER
                || reminder.getCreatedBy().getId().equals(membership.getUser().getId())
                || reminder.getRecipient().getId().equals(membership.getUser().getId());
    }

    private void requireManagePermission(HouseholdMember membership, Reminder reminder) {
        if (!canManageReminder(membership, reminder)) {
            throw new AccessDeniedHouseholdException("Bạn không có quyền chỉnh sửa hoặc hủy nhắc nhở này.");
        }
    }

    private String resolveTargetUrl(ReminderSourceType sourceType, Pet pet) {
        if (sourceType == ReminderSourceType.CARE_TASK) {
            return "/care";
        }
        if (pet != null) {
            if (sourceType == ReminderSourceType.VACCINATION) {
                return "/pets/" + pet.getId() + "/health/vaccinations";
            }
            if (sourceType == ReminderSourceType.VET_APPOINTMENT) {
                return "/pets/" + pet.getId() + "/health";
            }
        }
        return "/reminders";
    }
}
