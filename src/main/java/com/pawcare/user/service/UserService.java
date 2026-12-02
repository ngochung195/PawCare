package com.pawcare.user.service;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.common.exception.ResourceNotFoundException;
import com.pawcare.user.dto.ChangePasswordForm;
import com.pawcare.user.dto.ProfileUpdateForm;
import com.pawcare.user.dto.RegisterForm;
import com.pawcare.user.dto.UserProfileDto;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserProfileDto register(RegisterForm form) {
        String normalizedEmail = normalizeEmail(form.getEmail());
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BusinessRuleException("Email này đã được đăng ký. Vui lòng sử dụng email khác hoặc đăng nhập.");
        }

        User user = new User();
        user.setEmail(normalizedEmail);
        user.setFullName(form.getFullName().trim());
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        user.setRole(SystemRole.USER);
        user.setStatus(UserStatus.ACTIVE);

        User saved = userRepository.save(user);
        return UserProfileDto.from(saved);
    }

    public UserProfileDto getProfileById(Long userId) {
        User user = findUserOrThrow(userId);
        return UserProfileDto.from(user);
    }

    @Transactional
    public UserProfileDto updateProfile(Long authenticatedUserId, ProfileUpdateForm form) {
        User user = findUserOrThrow(authenticatedUserId);
        user.setFullName(form.getFullName().trim());
        user.setPhone(blankToNull(form.getPhone()));
        user.setAvatarUrl(blankToNull(form.getAvatarUrl()));

        User saved = userRepository.save(user);
        return UserProfileDto.from(saved);
    }

    @Transactional
    public void changePassword(Long authenticatedUserId, ChangePasswordForm form) {
        User user = findUserOrThrow(authenticatedUserId);

        if (!passwordEncoder.matches(form.getCurrentPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException("Mật khẩu hiện tại không chính xác.");
        }
        if (passwordEncoder.matches(form.getNewPassword(), user.getPasswordHash())) {
            throw new BusinessRuleException("Mật khẩu mới phải khác mật khẩu hiện tại.");
        }

        user.setPasswordHash(passwordEncoder.encode(form.getNewPassword()));
        userRepository.save(user);
    }

    public List<UserProfileDto> listAllUsers() {
        return userRepository.findAll(Sort.by(Sort.Direction.ASC, "id"))
                .stream()
                .map(UserProfileDto::from)
                .toList();
    }

    public Page<UserProfileDto> listUsersPage(int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(size, 1), 50);
        Pageable pageable = PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.ASC, "id"));
        return userRepository.findAll(pageable).map(UserProfileDto::from);
    }

    @Transactional
    public void updateUserStatus(Long targetUserId, Long currentAdminId, UserStatus newStatus) {
        if (targetUserId.equals(currentAdminId) && newStatus == UserStatus.LOCKED) {
            throw new BusinessRuleException("Quản trị viên không thể tự khóa tài khoản của chính mình.");
        }
        User target = findUserOrThrow(targetUserId);
        target.setStatus(newStatus);
        userRepository.save(target);
    }

    private User findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài khoản người dùng."));
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
