package com.pawcare.admin.service;

import com.pawcare.admin.dto.AdminUserDetailDto;
import com.pawcare.admin.dto.AdminUserListItemDto;
import com.pawcare.admin.entity.AuditAction;
import com.pawcare.admin.entity.AuditResult;
import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.household.entity.HouseholdMember;
import com.pawcare.household.entity.HouseholdStatus;
import com.pawcare.household.entity.MemberStatus;
import com.pawcare.household.repository.HouseholdMemberRepository;
import com.pawcare.pet.repository.PetRepository;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@PreAuthorize("hasRole('ADMIN')")
@Transactional(readOnly = true)
public class AdminUserService {

    private final UserRepository userRepository;
    private final HouseholdMemberRepository householdMemberRepository;
    private final PetRepository petRepository;
    private final AdminAuditLogService auditLogService;

    public AdminUserService(
            UserRepository userRepository,
            HouseholdMemberRepository householdMemberRepository,
            PetRepository petRepository,
            AdminAuditLogService auditLogService
    ) {
        this.userRepository = userRepository;
        this.householdMemberRepository = householdMemberRepository;
        this.petRepository = petRepository;
        this.auditLogService = auditLogService;
    }

    public Page<AdminUserListItemDto> searchUsers(
            String keyword,
            SystemRole role,
            UserStatus status,
            String sortKey,
            int page,
            int size
    ) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(size, 1), 50);
        String effectiveKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        Sort sort = resolveSort(sortKey);
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        return userRepository.searchUsers(effectiveKeyword, role, status, pageable)
                .map(AdminUserListItemDto::from);
    }

    public AdminUserDetailDto getUserDetail(Long userId) {
        if (userId == null || userId <= 0) {
            throw new ResourceNotFoundException("Mã tài khoản người dùng không hợp lệ.");
        }
        User user = findUserOrThrow(userId);
        List<HouseholdMember> memberships = householdMemberRepository.findUserHouseholdsByStatuses(
                userId,
                MemberStatus.ACTIVE,
                List.of(HouseholdStatus.ACTIVE, HouseholdStatus.LOCKED)
        );
        List<Long> householdIds = memberships.stream()
                .map(m -> m.getHousehold().getId())
                .distinct()
                .toList();
        long relatedPetsCount = householdIds.isEmpty() ? 0L : petRepository.countByHouseholdIdIn(householdIds);
        return AdminUserDetailDto.from(user, memberships, relatedPetsCount);
    }

    @Transactional(noRollbackFor = BusinessRuleException.class)
    public void updateUserStatus(Long targetUserId, Long currentAdminId, UserStatus newStatus) {
        AuditAction action = (newStatus == UserStatus.LOCKED) ? AuditAction.USER_LOCK : AuditAction.USER_UNLOCK;
        if (targetUserId == null || targetUserId <= 0 || newStatus == null) {
            auditLogService.record(currentAdminId, action, "USER", targetUserId, AuditResult.FAILURE,
                    "Yêu cầu cập nhật trạng thái tài khoản không hợp lệ.");
            throw new BusinessRuleException("Yêu cầu cập nhật trạng thái không hợp lệ.");
        }
        if (targetUserId.equals(currentAdminId) && newStatus == UserStatus.LOCKED) {
            auditLogService.record(currentAdminId, action, "USER", targetUserId, AuditResult.FAILURE,
                    "Từ chối tự khóa tài khoản Quản trị viên hiện tại.");
            throw new BusinessRuleException("Quản trị viên không thể tự khóa tài khoản của chính mình.");
        }

        User target = findUserOrThrow(targetUserId);
        if (target.getStatus() == newStatus) {
            return;
        }

        if (newStatus == UserStatus.LOCKED
                && target.getRole() == SystemRole.ADMIN
                && target.getStatus() == UserStatus.ACTIVE) {
            long activeAdmins = userRepository.countByRoleAndStatus(SystemRole.ADMIN, UserStatus.ACTIVE);
            if (activeAdmins <= 1) {
                auditLogService.record(currentAdminId, action, "USER", targetUserId, AuditResult.FAILURE,
                        "Từ chối khóa tài khoản Quản trị viên hoạt động cuối cùng (" + target.getEmail() + ").");
                throw new BusinessRuleException("Không thể khóa tài khoản Quản trị viên đang hoạt động cuối cùng của hệ thống.");
            }
        }

        target.setStatus(newStatus);
        userRepository.save(target);

        String desc = (newStatus == UserStatus.LOCKED)
                ? "Đã khóa tài khoản " + target.getEmail() + "."
                : "Đã mở khóa tài khoản " + target.getEmail() + ".";
        auditLogService.record(currentAdminId, action, "USER", target.getId(), AuditResult.SUCCESS, desc);
    }

    @Transactional(noRollbackFor = BusinessRuleException.class)
    public void updateUserRole(Long targetUserId, Long currentAdminId, SystemRole newRole) {
        if (targetUserId == null || targetUserId <= 0 || newRole == null) {
            auditLogService.record(currentAdminId, AuditAction.USER_ROLE_CHANGE, "USER", targetUserId, AuditResult.FAILURE,
                    "Yêu cầu cập nhật vai trò không hợp lệ.");
            throw new BusinessRuleException("Yêu cầu cập nhật vai trò không hợp lệ.");
        }
        if (targetUserId.equals(currentAdminId)) {
            auditLogService.record(currentAdminId, AuditAction.USER_ROLE_CHANGE, "USER", targetUserId, AuditResult.FAILURE,
                    "Từ chối tự thay đổi vai trò của Quản trị viên hiện tại.");
            throw new BusinessRuleException("Quản trị viên không thể tự thay đổi vai trò của chính mình.");
        }

        User target = findUserOrThrow(targetUserId);
        if (target.getRole() == newRole) {
            return;
        }

        if (target.getRole() == SystemRole.ADMIN
                && newRole == SystemRole.USER
                && target.getStatus() == UserStatus.ACTIVE) {
            long activeAdmins = userRepository.countByRoleAndStatus(SystemRole.ADMIN, UserStatus.ACTIVE);
            if (activeAdmins <= 1) {
                auditLogService.record(currentAdminId, AuditAction.USER_ROLE_CHANGE, "USER", targetUserId, AuditResult.FAILURE,
                        "Từ chối hạ quyền Quản trị viên cuối cùng (" + target.getEmail() + ").");
                throw new BusinessRuleException("Không thể hạ quyền Quản trị viên cuối cùng của hệ thống.");
            }
        }

        if (newRole == SystemRole.ADMIN && target.getStatus() == UserStatus.LOCKED) {
            auditLogService.record(currentAdminId, AuditAction.USER_ROLE_CHANGE, "USER", targetUserId, AuditResult.FAILURE,
                    "Từ chối nâng quyền ADMIN cho tài khoản đang bị khóa (" + target.getEmail() + ").");
            throw new BusinessRuleException("Không thể nâng quyền Quản trị viên cho tài khoản đang bị khóa.");
        }

        SystemRole oldRole = target.getRole();
        target.setRole(newRole);
        userRepository.save(target);

        auditLogService.record(currentAdminId, AuditAction.USER_ROLE_CHANGE, "USER", target.getId(), AuditResult.SUCCESS,
                "Đã đổi vai trò tài khoản " + target.getEmail() + " từ " + oldRole.name() + " sang " + newRole.name() + ".");
    }

    private User findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));
    }

    private Sort resolveSort(String sortKey) {
        if (sortKey == null) {
            return Sort.by(Sort.Direction.ASC, "id");
        }
        return switch (sortKey) {
            case "id_desc" -> Sort.by(Sort.Direction.DESC, "id");
            case "name_asc" -> Sort.by(Sort.Direction.ASC, "fullName").and(Sort.by(Sort.Direction.ASC, "id"));
            case "created_desc" -> Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"));
            case "created_asc" -> Sort.by(Sort.Direction.ASC, "createdAt").and(Sort.by(Sort.Direction.ASC, "id"));
            default -> Sort.by(Sort.Direction.ASC, "id");
        };
    }
}
