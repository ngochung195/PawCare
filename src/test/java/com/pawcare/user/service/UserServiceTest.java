package com.pawcare.user.service;

import com.pawcare.common.exception.BusinessRuleException;
import com.pawcare.user.dto.ChangePasswordForm;
import com.pawcare.user.dto.ProfileUpdateForm;
import com.pawcare.user.dto.RegisterForm;
import com.pawcare.user.dto.UserProfileDto;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    private PasswordEncoder passwordEncoder;
    private UserService userService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        userService = new UserService(userRepository, passwordEncoder);
    }

    @Test
    void registerShouldHashPasswordAndAssignUserRole() {
        RegisterForm form = new RegisterForm();
        form.setFullName("Lan Phuong");
        form.setEmail("Lan@Example.com");
        form.setPassword("Secret1234");
        form.setConfirmPassword("Secret1234");

        when(userRepository.existsByEmailIgnoreCase("lan@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User u = invocation.getArgument(0);
            u.setId(1L);
            return u;
        });

        UserProfileDto result = userService.register(form);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();

        assertThat(saved.getEmail()).isEqualTo("lan@example.com");
        assertThat(saved.getPasswordHash()).isNotEqualTo("Secret1234");
        assertThat(passwordEncoder.matches("Secret1234", saved.getPasswordHash())).isTrue();
        assertThat(saved.getRole()).isEqualTo(SystemRole.USER);
        assertThat(saved.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(result.email()).isEqualTo("lan@example.com");
    }

    @Test
    void registerShouldRejectDuplicateEmail() {
        RegisterForm form = new RegisterForm();
        form.setFullName("Lan Phuong");
        form.setEmail("existing@example.com");
        form.setPassword("Secret1234");
        form.setConfirmPassword("Secret1234");

        when(userRepository.existsByEmailIgnoreCase("existing@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.register(form))
                .isInstanceOf(BusinessRuleException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void updateProfileShouldUpdateAuthenticatedUserFields() {
        User existing = new User();
        existing.setId(10L);
        existing.setEmail("user@example.com");
        existing.setFullName("Old Name");
        existing.setPasswordHash(passwordEncoder.encode("Secret1234"));

        ProfileUpdateForm form = new ProfileUpdateForm();
        form.setFullName("New Name");
        form.setPhone("0901234567");
        form.setAvatarUrl("https://example.com/avatar.png");

        when(userRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserProfileDto updated = userService.updateProfile(10L, form);

        assertThat(updated.fullName()).isEqualTo("New Name");
        assertThat(updated.phone()).isEqualTo("0901234567");
        assertThat(updated.avatarUrl()).isEqualTo("https://example.com/avatar.png");
    }

    @Test
    void changePasswordShouldRejectWrongCurrentPassword() {
        User existing = new User();
        existing.setId(10L);
        existing.setPasswordHash(passwordEncoder.encode("CorrectPass1"));

        ChangePasswordForm form = new ChangePasswordForm();
        form.setCurrentPassword("WrongPass1");
        form.setNewPassword("NewPass1234");
        form.setConfirmNewPassword("NewPass1234");

        when(userRepository.findById(10L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> userService.changePassword(10L, form))
                .isInstanceOf(BusinessRuleException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void changePasswordShouldEncodeAndSaveNewPassword() {
        User existing = new User();
        existing.setId(10L);
        existing.setPasswordHash(passwordEncoder.encode("OldPass1234"));

        ChangePasswordForm form = new ChangePasswordForm();
        form.setCurrentPassword("OldPass1234");
        form.setNewPassword("NewPass5678");
        form.setConfirmNewPassword("NewPass5678");

        when(userRepository.findById(10L)).thenReturn(Optional.of(existing));

        userService.changePassword(10L, form);

        assertThat(passwordEncoder.matches("NewPass5678", existing.getPasswordHash())).isTrue();
        verify(userRepository).save(existing);
    }

    @Test
    void adminCannotLockOwnAccount() {
        assertThatThrownBy(() -> userService.updateUserStatus(1L, 1L, UserStatus.LOCKED))
                .isInstanceOf(BusinessRuleException.class);
        verify(userRepository, never()).save(any());
    }
}
