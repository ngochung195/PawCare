package com.pawcare.care;

import com.pawcare.care.dto.CareTaskDto;
import com.pawcare.care.dto.CareTaskForm;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.repository.CareTaskItemRepository;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.care.service.CareTaskService;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.entity.PetSpecies;
import com.pawcare.pet.entity.PetStatus;
import com.pawcare.pet.repository.PetRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CareTaskConcurrencyIntegrationTest {

    @Autowired
    private CareTaskService careTaskService;
    @Autowired
    private CareTaskRepository careTaskRepository;
    @Autowired
    private CareTaskItemRepository careTaskItemRepository;
    @Autowired
    private CareTaskCatalogRepository catalogRepository;
    @Autowired
    private HouseholdRepository householdRepository;
    @Autowired
    private HouseholdMemberRepository householdMemberRepository;
    @Autowired
    private PetRepository petRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<Long> createdHouseholdIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();
    private final List<Long> createdCatalogIds = new ArrayList<>();

    private User owner;
    private User memberA;
    private User memberB;
    private User otherOwner;
    private Household household;
    private Household otherHousehold;
    private Pet petMilo;
    private Pet petLuna;
    private Pet otherPet;
    private CareTaskCatalog cat60m;

    private final LocalDate baseDate = LocalDate.of(2026, 12, 20);

    @BeforeEach
    void setUp() {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        owner = createUser("conc-owner-" + tag + "@test.local", "Chủ Hộ Concurrency");
        memberA = createUser("conc-a-" + tag + "@test.local", "Thành Viên A");
        memberB = createUser("conc-b-" + tag + "@test.local", "Thành Viên B");
        otherOwner = createUser("conc-other-" + tag + "@test.local", "Chủ Hộ Khác");

        household = createHousehold("Nhà Concurrency " + tag, owner);
        addMember(household, owner, HouseholdRole.OWNER, MemberStatus.ACTIVE);
        addMember(household, memberA, HouseholdRole.MEMBER, MemberStatus.ACTIVE);
        addMember(household, memberB, HouseholdRole.MEMBER, MemberStatus.ACTIVE);

        otherHousehold = createHousehold("Nhà Khác " + tag, otherOwner);
        addMember(otherHousehold, otherOwner, HouseholdRole.OWNER, MemberStatus.ACTIVE);
        addMember(otherHousehold, memberA, HouseholdRole.MEMBER, MemberStatus.ACTIVE);

        petMilo = createPet(household, "Milo");
        petLuna = createPet(household, "Luna");
        otherPet = createPet(otherHousehold, "Max");

        cat60m = createCatalog("TST-CONC-" + tag, "Chăm sóc 60 phút", 60);
    }

    @AfterEach
    void tearDown() {
        for (Long hhId : createdHouseholdIds) {
            jdbcTemplate.update(
                    "DELETE FROM care_task_items WHERE care_task_id IN (SELECT id FROM care_tasks WHERE household_id = ?)",
                    hhId
            );
            jdbcTemplate.update("DELETE FROM care_logs WHERE household_id = ?", hhId);
            jdbcTemplate.update("DELETE FROM care_tasks WHERE household_id = ?", hhId);
            jdbcTemplate.update("DELETE FROM pets WHERE household_id = ?", hhId);
            jdbcTemplate.update("DELETE FROM household_members WHERE household_id = ?", hhId);
            jdbcTemplate.update("DELETE FROM households WHERE id = ?", hhId);
        }
        for (Long catId : createdCatalogIds) {
            jdbcTemplate.update("DELETE FROM care_task_catalog WHERE id = ?", catId);
        }
        for (Long uid : createdUserIds) {
            jdbcTemplate.update(
                    "DELETE FROM organization_member_roles WHERE member_id IN (SELECT id FROM organization_members WHERE user_id = ?)",
                    uid
            );
            jdbcTemplate.update("DELETE FROM organization_members WHERE user_id = ?", uid);
            jdbcTemplate.update(
                    "DELETE FROM organization_member_roles WHERE member_id IN (SELECT id FROM organization_members WHERE organization_id IN (SELECT id FROM organizations WHERE owner_user_id = ?))",
                    uid
            );
            jdbcTemplate.update(
                    "DELETE FROM organization_members WHERE organization_id IN (SELECT id FROM organizations WHERE owner_user_id = ?)",
                    uid
            );
            jdbcTemplate.update("DELETE FROM organizations WHERE owner_user_id = ?", uid);
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", uid);
        }
        createdHouseholdIds.clear();
        createdCatalogIds.clear();
        createdUserIds.clear();
    }

    @Test
    void concurrentCreateForSameAssigneeDifferentPetsAllowsOnlyOneAndRollsBackLoser() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger businessConflicts = new AtomicInteger();
        List<Throwable> unexpectedErrors = new ArrayList<>();

        Runnable r1 = () -> {
            ready.countDown();
            try {
                start.await(5, TimeUnit.SECONDS);
                careTaskService.createTask(owner.getId(), household.getId(),
                        buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(9, 0), RecurrenceType.NONE, 1));
                successes.incrementAndGet();
            } catch (BusinessRuleException ex) {
                businessConflicts.incrementAndGet();
            } catch (Throwable t) {
                synchronized (unexpectedErrors) {
                    unexpectedErrors.add(t);
                }
            }
        };

        Runnable r2 = () -> {
            ready.countDown();
            try {
                start.await(5, TimeUnit.SECONDS);
                careTaskService.createTask(owner.getId(), household.getId(),
                        buildForm(petLuna.getId(), memberA.getId(), baseDate, null, LocalTime.of(9, 0), RecurrenceType.NONE, 1));
                successes.incrementAndGet();
            } catch (BusinessRuleException ex) {
                businessConflicts.incrementAndGet();
            } catch (Throwable t) {
                synchronized (unexpectedErrors) {
                    unexpectedErrors.add(t);
                }
            }
        };

        try {
            Future<?> f1 = pool.submit(r1);
            Future<?> f2 = pool.submit(r2);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            f1.get(15, TimeUnit.SECONDS);
            f2.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(unexpectedErrors).isEmpty();
        assertThat(successes.get()).isEqualTo(1);
        assertThat(businessConflicts.get()).isEqualTo(1);

        // Verify DB has exactly 1 CareTask and 1 CareTaskItem (loser fully rolled back)
        assertThat(careTaskRepository.countByHouseholdId(household.getId())).isEqualTo(1L);
        Integer itemCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM care_task_items WHERE care_task_id IN (SELECT id FROM care_tasks WHERE household_id = ?)",
                Integer.class,
                household.getId()
        );
        assertThat(itemCount).isEqualTo(1);
    }

    @Test
    void concurrentCreateForDifferentAssigneesAtSameTimeBothSucceed() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();

        try {
            Future<?> f1 = pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    careTaskService.createTask(owner.getId(), household.getId(),
                            buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(9, 0), RecurrenceType.NONE, 1));
                    successes.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            Future<?> f2 = pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    careTaskService.createTask(owner.getId(), household.getId(),
                            buildForm(petLuna.getId(), memberB.getId(), baseDate, null, LocalTime.of(9, 0), RecurrenceType.NONE, 1));
                    successes.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            f1.get(15, TimeUnit.SECONDS);
            f2.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(successes.get()).isEqualTo(2);
        assertThat(careTaskRepository.countByHouseholdId(household.getId())).isEqualTo(2L);
    }

    @Test
    void adjacentWindowsAllowedWhileOverlappingWindowsRejected() {
        // A: 09:00-10:00 -> accepted
        careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(9, 0), RecurrenceType.NONE, 1));
        // B: 10:00-11:00 -> adjacent, accepted
        careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petLuna.getId(), memberA.getId(), baseDate, null, LocalTime.of(10, 0), RecurrenceType.NONE, 1));
        // D: 08:00-09:00 -> adjacent, accepted
        careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(8, 0), RecurrenceType.NONE, 1));

        // C: 09:30-10:30 -> rejected
        assertThatThrownBy(() -> careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petLuna.getId(), memberA.getId(), baseDate, null, LocalTime.of(9, 30), RecurrenceType.NONE, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Người phụ trách đã có lịch chăm sóc khác trong khoảng thời gian này");

        // E: 08:30-09:30 -> rejected
        assertThatThrownBy(() -> careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petLuna.getId(), memberA.getId(), baseDate, null, LocalTime.of(8, 30), RecurrenceType.NONE, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Milo");

        assertThat(careTaskRepository.countByHouseholdId(household.getId())).isEqualTo(3L);
    }

    @Test
    void concurrentCreateAndUpdateTargetingSameSlotAllowsOnlyOne() throws Exception {
        // Existing task for memberA at 14:00-15:00
        CareTaskDto existing = careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(14, 0), RecurrenceType.NONE, 1));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();

        try {
            // Thread 1: update existing task from 14:00 -> 11:00
            Future<?> fUpdate = pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    careTaskService.updateTask(owner.getId(), existing.id(),
                            buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(11, 0), RecurrenceType.NONE, 1));
                    successes.incrementAndGet();
                } catch (BusinessRuleException ex) {
                    conflicts.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            // Thread 2: create new task for memberA at 11:30-12:30 (overlaps 11:00-12:00)
            Future<?> fCreate = pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    careTaskService.createTask(owner.getId(), household.getId(),
                            buildForm(petLuna.getId(), memberA.getId(), baseDate, null, LocalTime.of(11, 30), RecurrenceType.NONE, 1));
                    successes.incrementAndGet();
                } catch (BusinessRuleException ex) {
                    conflicts.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            fUpdate.get(15, TimeUnit.SECONDS);
            fCreate.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(successes.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(1);
    }

    @Test
    void reassignConflictBlockedAndConcurrentReverseSwapAvoidsDeadlock() throws Exception {
        // Task 1: memberA at 09:00-10:00
        CareTaskDto taskA = careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(9, 0), RecurrenceType.NONE, 1));
        // Task 2: memberB at 09:30-10:30 (overlaps Task 1)
        CareTaskDto taskB = careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petLuna.getId(), memberB.getId(), baseDate, null, LocalTime.of(9, 30), RecurrenceType.NONE, 1));

        // Reassigning taskB to memberA must be rejected
        assertThatThrownBy(() -> careTaskService.assignTask(owner.getId(), taskB.id(), memberA.getId()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Người phụ trách đã có lịch chăm sóc khác");

        // Concurrent reverse swap on non-overlapping times (A->B and B->A) must complete without deadlock
        CareTaskDto swapTask1 = careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(13, 0), RecurrenceType.NONE, 1));
        CareTaskDto swapTask2 = careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petLuna.getId(), memberB.getId(), baseDate, null, LocalTime.of(15, 0), RecurrenceType.NONE, 1));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger swapSuccess = new AtomicInteger();

        try {
            Future<?> f1 = pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    careTaskService.assignTask(owner.getId(), swapTask1.id(), memberB.getId());
                    swapSuccess.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            Future<?> f2 = pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(5, TimeUnit.SECONDS);
                    careTaskService.assignTask(owner.getId(), swapTask2.id(), memberA.getId());
                    swapSuccess.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            f1.get(15, TimeUnit.SECONDS);
            f2.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(swapSuccess.get()).isEqualTo(2);
        assertThat(careTaskService.getTaskDetail(owner.getId(), swapTask1.id()).assignedToId()).isEqualTo(memberB.getId());
        assertThat(careTaskService.getTaskDetail(owner.getId(), swapTask2.id()).assignedToId()).isEqualTo(memberA.getId());
        // Verify original taskA untouched
        assertThat(careTaskService.getTaskDetail(owner.getId(), taskA.id()).assignedToId()).isEqualTo(memberA.getId());
    }

    @Test
    void cancelTaskFreesSlotForNewTask() {
        CareTaskDto task = careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(9, 0), RecurrenceType.NONE, 1));

        careTaskService.cancelTask(owner.getId(), task.id());

        CareTaskDto replacement = careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petLuna.getId(), memberA.getId(), baseDate, null, LocalTime.of(9, 0), RecurrenceType.NONE, 1));
        assertThat(replacement.id()).isNotNull();
    }

    @Test
    void recurringTaskConflictsDetectedBothWays() {
        // Existing DAILY task for memberA at 08:00-09:00 starting Dec 20
        careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(8, 0), RecurrenceType.DAILY, 1));

        // New one-time task on Dec 25 at 08:30-09:30 collides with DAILY occurrence -> rejected
        assertThatThrownBy(() -> careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petLuna.getId(), memberA.getId(), baseDate.plusDays(5), null, LocalTime.of(8, 30), RecurrenceType.NONE, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Người phụ trách đã có lịch chăm sóc khác");

        // Existing one-time task on Jan 3 (baseDate + 14 days) at 16:00-17:00
        careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petMilo.getId(), memberA.getId(), baseDate.plusDays(14), null, LocalTime.of(16, 0), RecurrenceType.NONE, 1));

        // New WEEKLY task starting Dec 20 at 16:30-17:30 collides on Jan 3 -> rejected and rolled back!
        assertThatThrownBy(() -> careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petLuna.getId(), memberA.getId(), baseDate, null, LocalTime.of(16, 30), RecurrenceType.WEEKLY, 1)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Người phụ trách đã có lịch chăm sóc khác");

        assertThat(careTaskRepository.countByHouseholdId(household.getId())).isEqualTo(2L);
    }

    @Test
    void differentHouseholdsDoNotBlockEachOther() {
        CareTaskDto hh1 = careTaskService.createTask(owner.getId(), household.getId(),
                buildForm(petMilo.getId(), memberA.getId(), baseDate, null, LocalTime.of(9, 0), RecurrenceType.NONE, 1));
        CareTaskDto hh2 = careTaskService.createTask(otherOwner.getId(), otherHousehold.getId(),
                buildForm(otherPet.getId(), memberA.getId(), baseDate, null, LocalTime.of(9, 0), RecurrenceType.NONE, 1));

        assertThat(hh1.id()).isNotNull();
        assertThat(hh2.id()).isNotNull();
    }

    private CareTaskForm buildForm(
            Long petId,
            Long assigneeId,
            LocalDate startDate,
            LocalDate endDate,
            LocalTime time,
            RecurrenceType recurrenceType,
            int interval
    ) {
        CareTaskForm form = new CareTaskForm();
        form.setPetId(petId);
        form.setCatalogIds(List.of(cat60m.getId()));
        form.setPriority(TaskPriority.MEDIUM);
        form.setRecurrenceType(recurrenceType);
        form.setRecurrenceInterval(interval);
        form.setStartDate(startDate);
        form.setEndDate(endDate);
        form.setScheduledTime(time);
        form.setAssignedToUserId(assigneeId);
        return form;
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        User saved = userRepository.saveAndFlush(u);
        createdUserIds.add(saved.getId());
        return saved;
    }

    private Household createHousehold(String name, User creator) {
        Household h = new Household();
        h.setName(name);
        h.setCreatedBy(creator);
        h.setStatus(HouseholdStatus.ACTIVE);
        Household saved = householdRepository.saveAndFlush(h);
        createdHouseholdIds.add(saved.getId());
        return saved;
    }

    private void addMember(Household hh, User user, HouseholdRole role, MemberStatus status) {
        HouseholdMember m = new HouseholdMember();
        m.setHousehold(hh);
        m.setUser(user);
        m.setRole(role);
        m.setStatus(status);
        m.setJoinedAt(Instant.now());
        householdMemberRepository.saveAndFlush(m);
    }

    private Pet createPet(Household hh, String name) {
        Pet p = new Pet();
        p.setHousehold(hh);
        p.setName(name);
        p.setSpecies(PetSpecies.DOG);
        p.setStatus(PetStatus.ACTIVE);
        return petRepository.saveAndFlush(p);
    }

    private CareTaskCatalog createCatalog(String code, String name, int minutes) {
        CareTaskCatalog c = new CareTaskCatalog();
        c.setOrganization(null);
        c.setCode(code);
        c.setName(name);
        c.setDefaultDurationMinutes(minutes);
        c.setBasePrice(BigDecimal.ZERO);
        c.setAudienceScope(CatalogAudienceScope.HOUSEHOLD);
        c.setStatus(CatalogItemStatus.ACTIVE);
        CareTaskCatalog saved = catalogRepository.saveAndFlush(c);
        createdCatalogIds.add(saved.getId());
        return saved;
    }
}
