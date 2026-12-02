package com.pawcare.admin.service;

import com.pawcare.admin.dto.AdminHouseholdDetailDto;
import com.pawcare.admin.dto.AdminHouseholdListItemDto;
import com.pawcare.admin.dto.AdminOwnerOptionDto;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.expense.entity.ExpenseStatus;
import com.pawcare.expense.repository.ExpenseRepository;
import com.pawcare.health.repository.HealthRecordRepository;
import com.pawcare.household.entity.Household;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdRole;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.household.repository.HouseholdRepository;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminHouseholdService {

    private static final int MAX_PAGE_SIZE = 50;

    private final HouseholdRepository householdRepository;
    private final HouseholdMemberRepository householdMemberRepository;
    private final PetRepository petRepository;
    private final CareTaskRepository careTaskRepository;
    private final HealthRecordRepository healthRecordRepository;
    private final ExpenseRepository expenseRepository;

    public AdminHouseholdService(
            HouseholdRepository householdRepository,
            HouseholdMemberRepository householdMemberRepository,
            PetRepository petRepository,
            CareTaskRepository careTaskRepository,
            HealthRecordRepository healthRecordRepository,
            ExpenseRepository expenseRepository
    ) {
        this.householdRepository = householdRepository;
        this.householdMemberRepository = householdMemberRepository;
        this.petRepository = petRepository;
        this.careTaskRepository = careTaskRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.expenseRepository = expenseRepository;
    }

    @Transactional(readOnly = true)
    public Page<AdminHouseholdListItemDto> searchHouseholds(
            String keyword,
            Long ownerId,
            HouseholdStatus status,
            String sortKey,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        Pageable pageable = PageRequest.of(safePage, safeSize, resolveSort(sortKey));
        Page<Household> householdPage = householdRepository.searchHouseholds(
                normalizedKeyword, ownerId, status, pageable
        );

        List<Household> households = householdPage.getContent();
        if (households.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, householdPage.getTotalElements());
        }

        List<Long> householdIds = households.stream().map(Household::getId).toList();

        // Batch fetch counts & active owners in 3 lightweight queries (ZERO N+1)
        Map<Long, Long> memberCountMap = new HashMap<>();
        for (HouseholdMemberRepository.HouseholdCountProjection row :
                householdMemberRepository.countActiveMembersByHouseholdIds(householdIds)) {
            memberCountMap.put(row.getHouseholdId(), row.getTotalCount());
        }

        Map<Long, Long> petCountMap = new HashMap<>();
        for (PetRepository.HouseholdPetCountProjection row :
                petRepository.countByHouseholdIds(householdIds)) {
            petCountMap.put(row.getHouseholdId(), row.getTotalCount());
        }

        Map<Long, User> activeOwnerMap = new HashMap<>();
        for (HouseholdMember ownerMember :
                householdMemberRepository.findActiveOwnersByHouseholdIds(householdIds)) {
            activeOwnerMap.putIfAbsent(ownerMember.getHousehold().getId(), ownerMember.getUser());
        }

        List<AdminHouseholdListItemDto> items = households.stream()
                .map(h -> {
                    User owner = activeOwnerMap.getOrDefault(h.getId(), h.getCreatedBy());
                    return new AdminHouseholdListItemDto(
                            h.getId(),
                            h.getName(),
                            owner != null ? owner.getId() : null,
                            owner != null ? owner.getFullName() : "—",
                            owner != null ? owner.getEmail() : "—",
                            memberCountMap.getOrDefault(h.getId(), 0L),
                            petCountMap.getOrDefault(h.getId(), 0L),
                            h.getStatus(),
                            h.getCreatedAt()
                    );
                })
                .toList();

        return new PageImpl<>(items, pageable, householdPage.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<AdminOwnerOptionDto> listOwnerOptions() {
        return householdRepository.findDistinctOwners().stream()
                .map(u -> new AdminOwnerOptionDto(u.getId(), u.getFullName(), u.getEmail()))
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminHouseholdDetailDto getHouseholdDetail(Long householdId) {
        if (householdId == null || householdId <= 0) {
            throw new ResourceNotFoundException("Không tìm thấy hộ gia đình.");
        }

        Household household = householdRepository.findByIdWithCreator(householdId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hộ gia đình #" + householdId + "."));

        List<HouseholdMember> activeMembers = householdMemberRepository.findMembersByHouseholdAndStatus(
                householdId, MemberStatus.ACTIVE
        );

        User owner = activeMembers.stream()
                .filter(hm -> hm.getRole() == HouseholdRole.OWNER)
                .map(HouseholdMember::getUser)
                .findFirst()
                .orElse(household.getCreatedBy());

        List<AdminHouseholdDetailDto.MemberItem> memberItems = activeMembers.stream()
                .map(hm -> new AdminHouseholdDetailDto.MemberItem(
                        hm.getUser().getId(),
                        hm.getUser().getFullName(),
                        hm.getUser().getEmail(),
                        hm.getRole(),
                        hm.getUser().getStatus(),
                        hm.getJoinedAt()
                ))
                .toList();

        List<Pet> pets = petRepository.findByHouseholdIdOrderByIdAsc(householdId);
        List<AdminHouseholdDetailDto.PetItem> petItems = pets.stream()
                .map(p -> new AdminHouseholdDetailDto.PetItem(
                        p.getId(),
                        p.getName(),
                        p.getSpecies(),
                        p.getBreed(),
                        p.getGender(),
                        p.getStatus(),
                        p.getCreatedAt()
                ))
                .toList();

        long totalCareTasks = careTaskRepository.countByHouseholdId(householdId);
        long totalHealthRecords = healthRecordRepository.countByHouseholdId(householdId);
        long totalExpensesCount = expenseRepository.countByHouseholdIdAndStatus(householdId, ExpenseStatus.ACTIVE);
        BigDecimal totalExpenseAmount = expenseRepository.sumAllActiveAmountByHousehold(householdId);

        return new AdminHouseholdDetailDto(
                household.getId(),
                household.getName(),
                household.getDescription(),
                household.getStatus(),
                household.getCreatedAt(),
                household.getArchivedAt(),
                owner != null ? owner.getId() : null,
                owner != null ? owner.getFullName() : "—",
                owner != null ? owner.getEmail() : "—",
                memberItems,
                petItems,
                totalCareTasks,
                totalHealthRecords,
                totalExpensesCount,
                totalExpenseAmount == null ? BigDecimal.ZERO : totalExpenseAmount
        );
    }

    private Sort resolveSort(String sortKey) {
        if (sortKey == null) {
            return Sort.by(Sort.Direction.ASC, "id");
        }
        return switch (sortKey) {
            case "id_desc" -> Sort.by(Sort.Direction.DESC, "id");
            case "name_asc" -> Sort.by(Sort.Direction.ASC, "name").and(Sort.by(Sort.Direction.ASC, "id"));
            case "created_desc" -> Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
            case "created_asc" -> Sort.by(Sort.Direction.ASC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"));
            default -> Sort.by(Sort.Direction.ASC, "id");
        };
    }
}
