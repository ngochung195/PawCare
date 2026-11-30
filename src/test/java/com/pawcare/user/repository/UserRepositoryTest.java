package com.pawcare.user.repository;

import com.pawcare.config.JpaAuditingConfig;
import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(JpaAuditingConfig.class)
@ActiveProfiles("test")
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void shouldSaveUserWithAuditFieldsAndCaseInsensitiveEmailLookup() {
        User user = new User();
        user.setEmail("  Minh.Anh@Example.COM ");
        user.setPasswordHash("$2a$10$hashedPasswordPlaceholder1234567890");
        user.setFullName("  Minh Anh ");
        user.setRole(SystemRole.USER);
        user.setStatus(UserStatus.ACTIVE);

        User saved = userRepository.saveAndFlush(user);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getEmail()).isEqualTo("minh.anh@example.com");
        assertThat(saved.getFullName()).isEqualTo("Minh Anh");
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(userRepository.existsByEmailIgnoreCase("MINH.ANH@EXAMPLE.COM")).isTrue();
        assertThat(userRepository.findByEmailIgnoreCase("Minh.Anh@Example.com")).isPresent();
    }

    @Test
    void shouldRejectDuplicateEmailConstraint() {
        User first = new User();
        first.setEmail("dup@example.com");
        first.setPasswordHash("hash1");
        first.setFullName("User One");
        userRepository.saveAndFlush(first);

        User second = new User();
        second.setEmail("DUP@example.com");
        second.setPasswordHash("hash2");
        second.setFullName("User Two");

        assertThatThrownBy(() -> userRepository.saveAndFlush(second))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
