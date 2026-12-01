package com.pawcare.notification;

import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.notification.dto.ReminderDto;
import com.pawcare.notification.dto.ReminderForm;
import com.pawcare.notification.entity.Notification;
import com.pawcare.notification.entity.NotificationStatus;
import com.pawcare.notification.entity.Reminder;
import com.pawcare.notification.entity.ReminderSourceType;
import com.pawcare.notification.entity.ReminderStatus;
import com.pawcare.notification.repository.NotificationRepository;
import com.pawcare.notification.repository.ReminderRepository;
import com.pawcare.notification.service.ReminderSchedulerService;
import com.pawcare.notification.service.ReminderService;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReminderAndNotificationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository memberRepository;
    @Autowired
    private ReminderRepository reminderRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private ReminderService reminderService;
    @Autowired
    private ReminderSchedulerService reminderSchedulerService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User userA;
    private User userB;
    private Household hhA;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        userA = createUser("userA-" + suffix + "@notif.test", "Nguyễn A", SystemRole.USER);
        userB = createUser("userB-" + suffix + "@notif.test", "Trần B", SystemRole.USER);

        hhA = createHousehold("Nhà Thông Báo " + suffix, userA);
        addMember(hhA, userA, HouseholdRole.OWNER);
    }

    @AfterEach
    void tearDown() {
        notificationRepository.deleteAll();
        reminderRepository.deleteAll();
        memberRepository.deleteAll();
        householdRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void dueReminderCreatesNotificationWithExactVietnamTimezoneAndIdempotentScheduler() {
        // 2026-06-01 08:00 Asia/Ho_Chi_Minh == 2026-06-01T01:00:00Z
        ReminderForm form = new ReminderForm();
        form.setSourceType(ReminderSourceType.VACCINATION);
        form.setRecipientUserId(userA.getId());
        form.setTitle("Nhắc tiêm vắc-xin 7 bệnh");
        form.setContent("Đưa bé đi tiêm nhắc lại đúng hẹn");
        form.setTriggerDate(LocalDate.of(2026, 6, 1));
        form.setTriggerTime(LocalTime.of(8, 0));

        ReminderDto created = reminderService.createReminder(userA.getId(), hhA.getId(), form);
        assertThat(created.triggerAt()).isEqualTo(Instant.parse("2026-06-01T01:00:00Z"));

        // 1 second before due (07:59:59 VN time) -> must NOT trigger
        int beforeDue = reminderSchedulerService.processDueReminders(Instant.parse("2026-06-01T00:59:59Z"));
        assertThat(beforeDue).isZero();
        assertThat(notificationRepository.countByUserIdAndStatus(userA.getId(), NotificationStatus.UNREAD)).isZero();

        // Exactly at 08:00:00 VN time -> creates exactly 1 notification
        int atDue = reminderSchedulerService.processDueReminders(Instant.parse("2026-06-01T01:00:00Z"));
        assertThat(atDue).isEqualTo(1);
        assertThat(notificationRepository.countByUserIdAndStatus(userA.getId(), NotificationStatus.UNREAD)).isEqualTo(1);

        Reminder sentReminder = reminderRepository.findById(created.id()).orElseThrow();
        assertThat(sentReminder.getStatus()).isEqualTo(ReminderStatus.SENT);
        assertThat(sentReminder.getSentAt()).isNotNull();

        // Repeated scheduler runs must NOT create duplicate notifications
        int repeated = reminderSchedulerService.processDueReminders(Instant.parse("2026-06-01T01:05:00Z"));
        assertThat(repeated).isZero();
        assertThat(notificationRepository.findByUserIdFiltered(userA.getId(), null)).hasSize(1);
    }

    @Test
    void cancelledReminderNeverGeneratesNotification() {
        ReminderForm form = new ReminderForm();
        form.setSourceType(ReminderSourceType.VET_APPOINTMENT);
        form.setRecipientUserId(userA.getId());
        form.setTitle("Khám định kỳ");
        form.setContent("Tái khám da liễu");
        form.setTriggerDate(LocalDate.of(2026, 6, 2));
        form.setTriggerTime(LocalTime.of(9, 0));

        ReminderDto created = reminderService.createReminder(userA.getId(), hhA.getId(), form);
        reminderService.cancelReminder(userA.getId(), created.id());

        int dispatched = reminderSchedulerService.processDueReminders(Instant.parse("2026-06-02T03:00:00Z"));
        assertThat(dispatched).isZero();
        assertThat(notificationRepository.findByUserIdFiltered(userA.getId(), null)).isEmpty();
    }

    @Test
    void rescheduledReminderTriggersOnlyAtNewTime() {
        ReminderForm form = new ReminderForm();
        form.setSourceType(ReminderSourceType.CARE_TASK);
        form.setRecipientUserId(userA.getId());
        form.setTitle("Cho ăn sáng");
        form.setContent("80g hạt");
        form.setTriggerDate(LocalDate.of(2026, 6, 3));
        form.setTriggerTime(LocalTime.of(8, 0)); // 01:00Z

        ReminderDto created = reminderService.createReminder(userA.getId(), hhA.getId(), form);

        // Reschedule from 08:00 VN to 10:00 VN (03:00Z)
        form.setTriggerTime(LocalTime.of(10, 0));
        reminderService.updateReminder(userA.getId(), created.id(), form);

        // At 08:30 VN (01:30Z) -> must NOT fire yet
        assertThat(reminderSchedulerService.processDueReminders(Instant.parse("2026-06-03T01:30:00Z"))).isZero();

        // At 10:00 VN (03:00Z) -> fires once
        assertThat(reminderSchedulerService.processDueReminders(Instant.parse("2026-06-03T03:00:00Z"))).isEqualTo(1);
        assertThat(notificationRepository.findByUserIdFiltered(userA.getId(), null)).hasSize(1);
    }

    @Test
    void userCannotViewOrReadAnotherUsersNotificationAndOwnViewsRenderCleanly() throws Exception {
        ReminderForm form = new ReminderForm();
        form.setSourceType(ReminderSourceType.CUSTOM);
        form.setRecipientUserId(userA.getId());
        form.setTitle("Mua thức ăn cho bé");
        form.setContent("Mua túi hạt 5kg");
        form.setTriggerDate(LocalDate.of(2026, 6, 4));
        form.setTriggerTime(LocalTime.of(7, 0));

        reminderService.createReminder(userA.getId(), hhA.getId(), form);
        reminderSchedulerService.processDueReminders(Instant.parse("2026-06-04T01:00:00Z"));

        List<Notification> userANotifs = notificationRepository.findByUserIdFiltered(userA.getId(), null);
        assertThat(userANotifs).hasSize(1);
        Long notifId = userANotifs.get(0).getId();

        // User B cannot view or mark User A's notification
        mockMvc.perform(get("/notifications/" + notifId)
                        .with(user(new CustomUserDetails(userB))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/notifications/" + notifId + "/read")
                        .with(user(new CustomUserDetails(userB)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // User A can render notifications list, detail, reminders list, reminder form
        mockMvc.perform(get("/notifications").with(user(new CustomUserDetails(userA))))
                .andExpect(status().isOk())
                .andExpect(view().name("notification/list"));

        mockMvc.perform(get("/notifications/" + notifId).with(user(new CustomUserDetails(userA))))
                .andExpect(status().isOk())
                .andExpect(view().name("notification/detail"));

        assertThat(notificationRepository.findById(notifId).orElseThrow().getStatus())
                .isEqualTo(NotificationStatus.READ);

        mockMvc.perform(get("/reminders").with(user(new CustomUserDetails(userA))))
                .andExpect(status().isOk())
                .andExpect(view().name("reminder/list"));

        mockMvc.perform(get("/reminders/new").with(user(new CustomUserDetails(userA))))
                .andExpect(status().isOk())
                .andExpect(view().name("reminder/form"));
    }

    private User createUser(String email, String fullName, SystemRole role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.save(u);
    }

    private Household createHousehold(String name, User creator) {
        Household hh = new Household();
        hh.setName(name);
        hh.setStatus(HouseholdStatus.ACTIVE);
        hh.setCreatedBy(creator);
        return householdRepository.save(hh);
    }

    private void addMember(Household hh, User u, HouseholdRole role) {
        HouseholdMember m = new HouseholdMember();
        m.setHousehold(hh);
        m.setUser(u);
        m.setRole(role);
        m.setStatus(MemberStatus.ACTIVE);
        m.setJoinedAt(Instant.now());
        memberRepository.save(m);
    }
}
