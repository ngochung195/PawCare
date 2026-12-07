package com.pawcare.admin.service;

import com.pawcare.admin.dto.AdminHouseholdDetailDto;
import com.pawcare.admin.dto.AdminHouseholdListItemDto;
import com.pawcare.admin.dto.AdminOwnerOptionDto;
import com.pawcare.care.repository.CareTaskRepository;
import com.pawcare.common.exception.BusinessRuleException;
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
import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.entity.OrganizationStatus;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.pet.entity.Pet;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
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
    private final OrganizationService organizationService;
    private final UserRepository userRepository;

    @Autowired
    public AdminHouseholdService(
            HouseholdRepository householdRepository,
            HouseholdMemberRepository householdMemberRepository,
            PetRepository petRepository,
            CareTaskRepository careTaskRepository,
            HealthRecordRepository healthRecordRepository,
            ExpenseRepository expenseRepository,
            OrganizationService organizationService,
            UserRepository userRepository
    ) {
        this.householdRepository = householdRepository;
        this.householdMemberRepository = householdMemberRepository;
        this.petRepository = petRepository;
        this.careTaskRepository = careTaskRepository;
        this.healthRecordRepository = healthRecordRepository;
        this.expenseRepository = expenseRepository;
        this.organizationService = organizationService;
        this.userRepository = userRepository;
    }

    public AdminHouseholdService(
            HouseholdRepository householdRepository,
            HouseholdMemberRepository householdMemberRepository,
            PetRepository petRepository,
            CareTaskRepository careTaskRepository,
            HealthRecordRepository healthRecordRepository,
            ExpenseRepository expenseRepository
    ) {
        this(householdRepository, householdMemberRepository, petRepository, careTaskRepository,
                healthRecordRepository, expenseRepository, null, null);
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

    public List<User> listActiveUsersForOwner() {
        if (userRepository == null) {
            return List.of();
        }
        return userRepository.findAll(Sort.by(Sort.Direction.ASC, "id")).stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .toList();
    }

    @Transactional
    public Long createHousehold(Long ownerUserId, String name, String description) {
        if (organizationService == null) {
            throw new BusinessRuleException("Không thể tạo hộ gia đình ở chế độ hiện tại.");
        }
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setDescription(description);
        req.setType(OrganizationType.HOUSEHOLD);
        var summary = organizationService.createOrganization(ownerUserId, req);
        return summary.householdId();
    }

    @Transactional
    public void updateHousehold(Long adminUserId, Long householdId, String name, String description, HouseholdStatus status) {
        Household hh = householdRepository.findById(householdId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hộ gia đình #" + householdId + "."));
        String cleanName = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (cleanName.isBlank()) {
            throw new BusinessRuleException("Tên hộ gia đình không được để trống.");
        }
        hh.setName(cleanName);
        hh.setDescription(description == null || description.isBlank() ? null : description.trim());
        if (status != null) {
            hh.setStatus(status);
        }
        householdRepository.saveAndFlush(hh);

        if (hh.getOrganization() != null && organizationService != null) {
            organizationService.updateOrganization(hh.getOrganization().getId(), adminUserId, cleanName, null, null, null, null);
            if (status != null) {
                OrganizationStatus orgStatus = (status == HouseholdStatus.LOCKED) ? OrganizationStatus.LOCKED : OrganizationStatus.ACTIVE;
                if (hh.getOrganization().getStatus() != orgStatus) {
                    organizationService.updateOrganizationStatus(hh.getOrganization().getId(), adminUserId, orgStatus, "Cập nhật từ quản lý hộ gia đình");
                }
            }
        }
    }

    @Transactional
    public void deleteHousehold(Long householdId) {
        Household hh = householdRepository.findById(householdId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy hộ gia đình #" + householdId + "."));
        long petCount = petRepository.countByHouseholdIdIn(List.of(hh.getId()));
        if (petCount > 0) {
            throw new BusinessRuleException(
                    "Không thể xóa hộ gia đình đang có " + petCount + " thú cưng. Vui lòng chuyển sang trạng thái Đã khóa."
            );
        }
        try {
            householdRepository.delete(hh);
            householdRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException(
                    "Hộ gia đình \"" + hh.getName() + "\" đang có dữ liệu liên kết nên không thể xóa vĩnh viễn. Vui lòng chuyển sang trạng thái Đã khóa."
            );
        }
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
