package com.pawcare.care;

import com.pawcare.care.dto.AvailabilityMode;
import com.pawcare.care.dto.CareScheduleAvailabilityResponse;
import com.pawcare.care.dto.MemberAvailabilityDto;
import com.pawcare.care.dto.TimeSlotDto;
import com.pawcare.care.entity.CareTask;
import com.pawcare.care.entity.CareTaskStatus;
import com.pawcare.care.entity.CareTaskType;
import com.pawcare.care.entity.RecurrenceType;
import com.pawcare.care.entity.TaskPriority;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.care.service.CareScheduleAvailabilityService;
import com.pawcare.catalog.entity.CareTaskCatalog;
import com.pawcare.catalog.entity.CatalogAudienceScope;
import com.pawcare.catalog.entity.CatalogItemStatus;
import com.pawcare.catalog.repository.CareTaskCatalogRepository;
import com.pawcare.common.exception.AccessDeniedHouseholdException;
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
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.CustomUserDetails;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.is;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CareScheduleAvailabilityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CareScheduleAvailabilityService availabilityService;
    @Autowired
    private CareTaskRepository careTaskRepository;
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

    private User owner;
    private User memberA;
    private User memberInactive;
    private User otherOwner;
    private Household household;
    private Household otherHousehold;
    private Pet petMilo;
    private Pet petLuna;
    private Pet otherPet;
    private CareTaskCatalog cat30m;
    private CareTaskCatalog cat15m;
    private CareTaskCatalog cat20m;
    private CareTaskCatalog catPetShopOnly;
    private CareTaskCatalog catInactive;

    private final LocalDate baseDate = LocalDate.of(2026, 12, 15);

    @BeforeEach
    void setUp() {
        owner = createUser("avail-owner@test.local", "Chủ Hộ An");
        memberA = createUser("avail-member@test.local", "Thành Viên Bình");
        memberInactive = createUser("avail-inactive@test.local", "Cựu Thành Viên");
        otherOwner = createUser("avail-other@test.local", "Chủ Hộ Khác");

        household = createHousehold("Nhà An Khang", owner);
        addMember(household, owner, HouseholdRole.OWNER, MemberStatus.ACTIVE);
        addMember(household, memberA, HouseholdRole.MEMBER, MemberStatus.ACTIVE);
        addMember(household, memberInactive, HouseholdRole.MEMBER, MemberStatus.LEFT);

        otherHousehold = createHousehold("Nhà Hàng Xóm", otherOwner);
        addMember(otherHousehold, otherOwner, HouseholdRole.OWNER, MemberStatus.ACTIVE);
        // memberA also belongs to otherHousehold to prove cross-household isolation
        addMember(otherHousehold, memberA, HouseholdRole.MEMBER, MemberStatus.ACTIVE);

        petMilo = createPet(household, "Milo");
        petLuna = createPet(household, "Luna");
        otherPet = createPet(otherHousehold, "Max");

        cat30m = createCatalog("TST-AVAIL-30", "Đi dạo test", 30, CatalogAudienceScope.HOUSEHOLD, CatalogItemStatus.ACTIVE);
        cat15m = createCatalog("TST-AVAIL-15", "Cho ăn test", 15, CatalogAudienceScope.HOUSEHOLD, CatalogItemStatus.ACTIVE);
        cat20m = createCatalog("TST-AVAIL-20", "Chải lông test", 20, CatalogAudienceScope.BOTH, CatalogItemStatus.ACTIVE);
        catPetShopOnly = createCatalog("TST-AVAIL-PS", "Cắt tỉa PetShop", 60, CatalogAudienceScope.PET_SHOP, CatalogItemStatus.ACTIVE);
        catInactive = createCatalog("TST-AVAIL-OFF", "Danh mục ngừng", 30, CatalogAudienceScope.HOUSEHOLD, CatalogItemStatus.INACTIVE);
    }

    @Test
    void case1_freeMemberHasAllValidSlotsAvailableAndAvailableInTimeFirst() {
        CareScheduleAvailabilityResponse assigneeResp = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(cat30m.getId()), memberA.getId(), null, null
        );

        assertThat(assigneeResp.durationMinutes()).isEqualTo(30);
        assertThat(assigneeResp.busyIntervals()).isEmpty();
        assertThat(slotAt(assigneeResp, "08:00").available()).isTrue();
        assertThat(slotAt(assigneeResp, "21:30").available()).isTrue();
        // 21:45 + 30m = 22:15 > 22:00 operating close time
        assertThat(slotAt(assigneeResp, "21:45").available()).isFalse();
        assertThat(slotAt(assigneeResp, "21:45").unavailableReason()).contains("22:00");

        CareScheduleAvailabilityResponse timeResp = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.TIME_FIRST,
                baseDate, List.of(cat30m.getId()), null, LocalTime.of(9, 0), null
        );

        assertThat(timeResp.members()).hasSize(2);
        assertThat(timeResp.members()).allSatisfy(m -> assertThat(m.available()).isTrue());
    }

    @Test
    void case2_to_case6_busyOverlapNonOverlapAdjacentAndOtherPetSameHousehold() {
        // Existing task for memberA on petLuna: 09:00 - 10:00 (60m)
        createTask(household, petLuna, memberA, owner, "Tắm cho Luna",
                baseDate, null, LocalTime.of(9, 0), 60, RecurrenceType.NONE, 1, CareTaskStatus.PENDING);

        // Case 2 & 4: Overlap (09:30 - 10:00) on ASSIGNEE_FIRST with 65m duration (30 + 15 + 20)
        CareScheduleAvailabilityResponse oddDurationResp = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(cat30m.getId(), cat15m.getId(), cat20m.getId()), memberA.getId(), null, null
        );
        assertThat(oddDurationResp.durationMinutes()).isEqualTo(65);
        // 08:00 -> 09:05 overlaps [09:00, 10:00) -> MUST be blocked (whole 65m checked!)
        TimeSlotDto slot0800 = slotAt(oddDurationResp, "08:00");
        assertThat(slot0800.available()).isFalse();
        assertThat(slot0800.conflictingPetName()).isEqualTo("Luna");
        // 07:45 -> 08:50 does not overlap [09:00, 10:00) -> available (Case 3)
        assertThat(slotAt(oddDurationResp, "07:45").available()).isTrue();
        // 10:00 -> 11:05 is adjacent to [09:00, 10:00) -> available (Case 5)
        assertThat(slotAt(oddDurationResp, "10:00").available()).isTrue();

        // Case 6: TIME_FIRST at 09:30 (30m) marks memberA busy due to Luna (other pet in same Household), owner free
        CareScheduleAvailabilityResponse timeOverlap = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.TIME_FIRST,
                baseDate, List.of(cat30m.getId()), null, LocalTime.of(9, 30), null
        );
        MemberAvailabilityDto memberAStatus = memberIn(timeOverlap, memberA.getId());
        MemberAvailabilityDto ownerStatus = memberIn(timeOverlap, owner.getId());
        assertThat(memberAStatus.available()).isFalse();
        assertThat(memberAStatus.busyPetName()).isEqualTo("Luna");
        assertThat(memberAStatus.busyStart()).isEqualTo(baseDate.atTime(9, 0));
        assertThat(memberAStatus.busyEnd()).isEqualTo(baseDate.atTime(10, 0));
        assertThat(ownerStatus.available()).isTrue();

        // Case 5 (TIME_FIRST): Adjacent 10:00 - 10:30 is available for memberA
        CareScheduleAvailabilityResponse timeAdjacent = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.TIME_FIRST,
                baseDate, List.of(cat30m.getId()), null, LocalTime.of(10, 0), null
        );
        assertThat(memberIn(timeAdjacent, memberA.getId()).available()).isTrue();
    }

    @Test
    void case7_to_case10_otherHouseholdAndNonPendingStatusesDoNotBlock() {
        // Case 7: Task in OTHER household for same memberA at 09:00-10:00 -> must NOT block or leak
        createTask(otherHousehold, otherPet, memberA, otherOwner, "Lịch nhà hàng xóm",
                baseDate, null, LocalTime.of(9, 0), 60, RecurrenceType.NONE, 1, CareTaskStatus.PENDING);

        // Case 8, 9, 10: COMPLETED, CANCELLED, MISSED in current household -> must NOT block
        createTask(household, petMilo, memberA, owner, "Đã xong",
                baseDate, null, LocalTime.of(10, 0), 60, RecurrenceType.NONE, 1, CareTaskStatus.COMPLETED);
        createTask(household, petMilo, memberA, owner, "Đã hủy",
                baseDate, null, LocalTime.of(11, 0), 60, RecurrenceType.NONE, 1, CareTaskStatus.CANCELLED);
        createTask(household, petMilo, memberA, owner, "Bỏ lỡ",
                baseDate, null, LocalTime.of(12, 0), 60, RecurrenceType.NONE, 1, CareTaskStatus.MISSED);

        CareScheduleAvailabilityResponse resp = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(cat30m.getId()), memberA.getId(), null, null
        );

        assertThat(resp.busyIntervals()).isEmpty();
        assertThat(slotAt(resp, "09:00").available()).isTrue();
        assertThat(slotAt(resp, "10:00").available()).isTrue();
        assertThat(slotAt(resp, "11:00").available()).isTrue();
        assertThat(slotAt(resp, "12:00").available()).isTrue();
    }

    @Test
    void case11_recurringTasksOccurOnFutureDatesIncludingMonthEnd() {
        // DAILY every 2 days starting Dec 10 (occurs on Dec 10, 12, 14, 16 - NOT Dec 15)
        createTask(household, petMilo, memberA, owner, "Đi dạo cách ngày",
                LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 20),
                LocalTime.of(8, 0), 30, RecurrenceType.CUSTOM_DAYS, 2, CareTaskStatus.PENDING);

        // WEEKLY starting Dec 8 (occurs on Dec 15)
        createTask(household, petLuna, memberA, owner, "Tắm hàng tuần",
                LocalDate.of(2026, 12, 8), null,
                LocalTime.of(14, 0), 45, RecurrenceType.WEEKLY, 1, CareTaskStatus.PENDING);

        // MONTHLY starting Jan 31 -> must occur on Mar 31 (month-end anchor preserved!)
        createTask(household, petMilo, memberA, owner, "Tẩy giun cuối tháng",
                LocalDate.of(2026, 1, 31), null,
                LocalTime.of(16, 0), 30, RecurrenceType.MONTHLY, 1, CareTaskStatus.PENDING);

        CareScheduleAvailabilityResponse dec15 = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                LocalDate.of(2026, 12, 15), List.of(cat30m.getId()), memberA.getId(), null, null
        );
        assertThat(slotAt(dec15, "08:00").available()).isTrue();  // CUSTOM_DAYS 2 does not occur on Dec 15
        assertThat(slotAt(dec15, "14:00").available()).isFalse(); // WEEKLY occurs on Dec 15

        CareScheduleAvailabilityResponse dec16 = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                LocalDate.of(2026, 12, 16), List.of(cat30m.getId()), memberA.getId(), null, null
        );
        assertThat(slotAt(dec16, "08:00").available()).isFalse(); // CUSTOM_DAYS 2 occurs on Dec 16

        CareScheduleAvailabilityResponse mar31 = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.TIME_FIRST,
                LocalDate.of(2026, 3, 31), List.of(cat30m.getId()), null, LocalTime.of(16, 0), null
        );
        assertThat(memberIn(mar31, memberA.getId()).available()).isFalse();
    }

    @Test
    void case12_overnightTaskBlocksNextMorningAndDetectsMidnightSpillover() {
        // Task starting Dec 14 at 23:30 for 60m -> [Dec 14 23:30, Dec 15 00:30)
        createTask(household, petMilo, memberA, owner, "Chăm sóc đêm",
                baseDate.minusDays(1), null, LocalTime.of(23, 30), 60,
                RecurrenceType.NONE, 1, CareTaskStatus.PENDING);

        // Checking Dec 15 at 00:15 (30m) in TIME_FIRST -> memberA must be busy due to D-1 overnight task!
        CareScheduleAvailabilityResponse nextMorning = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.TIME_FIRST,
                baseDate, List.of(cat30m.getId()), null, LocalTime.of(0, 15), null
        );
        MemberAvailabilityDto mStatus = memberIn(nextMorning, memberA.getId());
        assertThat(mStatus.available()).isFalse();
        assertThat(mStatus.busyStart()).isEqualTo(baseDate.minusDays(1).atTime(23, 30));
        assertThat(mStatus.busyEnd()).isEqualTo(baseDate.atTime(0, 30));

        // Checking Dec 15 at 00:30 (adjacent) -> available!
        CareScheduleAvailabilityResponse adjacentAfterMidnight = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.TIME_FIRST,
                baseDate, List.of(cat30m.getId()), null, LocalTime.of(0, 30), null
        );
        assertThat(memberIn(adjacentAfterMidnight, memberA.getId()).available()).isTrue();
    }

    @Test
    void case13_excludeTaskIdAllowsEditingOwnTaskButBlocksUnauthorizedExclusion() {
        CareTask ownTask = createTask(household, petMilo, memberA, owner, "Lịch đang sửa",
                baseDate, null, LocalTime.of(9, 0), 30, RecurrenceType.NONE, 1, CareTaskStatus.PENDING);
        CareTask otherHhTask = createTask(otherHousehold, otherPet, otherOwner, otherOwner, "Lịch hộ khác",
                baseDate, null, LocalTime.of(9, 0), 30, RecurrenceType.NONE, 1, CareTaskStatus.PENDING);

        // Without excludeTaskId: 09:00 is busy
        CareScheduleAvailabilityResponse withoutExclude = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(cat30m.getId()), memberA.getId(), null, null
        );
        assertThat(slotAt(withoutExclude, "09:00").available()).isFalse();

        // With valid excludeTaskId (owner editing own household task): 09:00 becomes available
        CareScheduleAvailabilityResponse withExclude = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(cat30m.getId()), memberA.getId(), null, ownTask.getId()
        );
        assertThat(slotAt(withExclude, "09:00").available()).isTrue();

        // Excluding another household's task -> 403 AccessDeniedHouseholdException
        assertThatThrownBy(() -> availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(cat30m.getId()), memberA.getId(), null, otherHhTask.getId()
        )).isInstanceOf(AccessDeniedHouseholdException.class);

        // MEMBER trying to exclude a task created by OWNER -> 403 AccessDeniedHouseholdException
        assertThatThrownBy(() -> availabilityService.checkAvailability(
                memberA.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(cat30m.getId()), memberA.getId(), null, ownTask.getId()
        )).isInstanceOf(AccessDeniedHouseholdException.class);
    }

    @Test
    void case14_inactiveMemberIsRejectedAndExcludedFromTimeFirst() {
        assertThatThrownBy(() -> availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(cat30m.getId()), memberInactive.getId(), null, null
        )).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("đang hoạt động");

        CareScheduleAvailabilityResponse timeResp = availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.TIME_FIRST,
                baseDate, List.of(cat30m.getId()), null, LocalTime.of(9, 0), null
        );
        assertThat(timeResp.members())
                .extracting(MemberAvailabilityDto::userId)
                .doesNotContain(memberInactive.getId());
    }

    @Test
    void case15_invalidDurationAndCatalogsRejectedAndApiIgnoresClientDurationParam() throws Exception {
        // Empty catalogIds without excludeTaskId -> BusinessRuleException
        assertThatThrownBy(() -> availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(), memberA.getId(), null, null
        )).isInstanceOf(BusinessRuleException.class);

        // Pet Shop only catalog -> rejected
        assertThatThrownBy(() -> availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(catPetShopOnly.getId()), memberA.getId(), null, null
        )).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Pet Shop");

        // Inactive catalog -> rejected
        assertThatThrownBy(() -> availabilityService.checkAvailability(
                owner.getId(), household.getId(), AvailabilityMode.ASSIGNEE_FIRST,
                baseDate, List.of(catInactive.getId()), memberA.getId(), null, null
        )).isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ngừng sử dụng");

        // MockMvc API test: even if attacker passes fake durationMinutes=5 and fake householdId,
        // backend ignores both and computes exact 45m (30 + 15) from DB in active session household!
        CustomUserDetails ownerPrincipal = new CustomUserDetails(owner);
        mockMvc.perform(get("/care/api/availability")
                        .with(user(ownerPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId())
                        .param("mode", "TIME_FIRST")
                        .param("date", baseDate.toString())
                        .param("startTime", "09:00")
                        .param("catalogIds", cat30m.getId().toString(), cat15m.getId().toString())
                        .param("durationMinutes", "5")
                        .param("householdId", otherHousehold.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode", is("TIME_FIRST")))
                .andExpect(jsonPath("$.durationMinutes", is(45)))
                .andExpect(jsonPath("$.startTime", is("09:00")))
                .andExpect(jsonPath("$.endTime", is("09:45")));

        // MockMvc API test: MEMBER requesting ASSIGNEE_FIRST for owner -> 403 JSON error (not HTML)
        CustomUserDetails memberPrincipal = new CustomUserDetails(memberA);
        mockMvc.perform(get("/care/api/availability")
                        .with(user(memberPrincipal))
                        .sessionAttr(ActiveHouseholdResolver.SESSION_KEY, household.getId())
                        .param("mode", "ASSIGNEE_FIRST")
                        .param("date", baseDate.toString())
                        .param("assignedTo", owner.getId().toString())
                        .param("catalogIds", cat30m.getId().toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code", is("FORBIDDEN")));
    }

    private TimeSlotDto slotAt(CareScheduleAvailabilityResponse resp, String startTime) {
        return resp.slots().stream()
                .filter(s -> s.startTime().equals(startTime))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Slot not found: " + startTime));
    }

    private MemberAvailabilityDto memberIn(CareScheduleAvailabilityResponse resp, Long userId) {
        return resp.members().stream()
                .filter(m -> m.userId().equals(userId))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Member not found: " + userId));
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.saveAndFlush(u);
    }

    private Household createHousehold(String name, User creator) {
        Household h = new Household();
        h.setName(name);
        h.setCreatedBy(creator);
        h.setStatus(HouseholdStatus.ACTIVE);
        return householdRepository.saveAndFlush(h);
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

    private CareTaskCatalog createCatalog(
            String code,
            String name,
            int minutes,
            CatalogAudienceScope scope,
            CatalogItemStatus status
    ) {
        CareTaskCatalog c = new CareTaskCatalog();
        c.setOrganization(null);
        c.setCode(code);
        c.setName(name);
        c.setDefaultDurationMinutes(minutes);
        c.setBasePrice(BigDecimal.ZERO);
        c.setAudienceScope(scope);
        c.setStatus(status);
        return catalogRepository.saveAndFlush(c);
    }

    private CareTask createTask(
            Household hh,
            Pet pet,
            User assignee,
            User creator,
            String title,
            LocalDate startDate,
            LocalDate endDate,
            LocalTime time,
            int durationMinutes,
            RecurrenceType recurrenceType,
            int interval,
            CareTaskStatus status
    ) {
        CareTask t = new CareTask();
        t.setHousehold(hh);
        t.setPet(pet);
        t.setTitle(title);
        t.setTaskType(CareTaskType.OTHER);
        t.setPriority(TaskPriority.MEDIUM);
        t.setRecurrenceType(recurrenceType);
        t.setRecurrenceInterval(interval);
        t.setStartDate(startDate);
        t.setEndDate(endDate);
        t.setNextOccurrenceDate(startDate);
        t.setScheduledTime(time);
        t.setDurationMinutes(durationMinutes);
        t.setAssignedTo(assignee);
        t.setCreatedBy(creator);
        t.setStatus(status);
        return careTaskRepository.saveAndFlush(t);
    }
}
