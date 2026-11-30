package com.pawcare.security;

import com.pawcare.user.entity.SystemRole;
import com.pawcare.user.entity.User;
import com.pawcare.user.entity.UserStatus;
import com.pawcare.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuthAndSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User normalUser;
    private User otherUser;
    private User adminUser;
    private User lockedUser;

    @BeforeEach
    void setUp() {
        normalUser = createUser("user@pawcare.test", "User One", "Password123", SystemRole.USER, UserStatus.ACTIVE);
        otherUser = createUser("other@pawcare.test", "Other User", "Password123", SystemRole.USER, UserStatus.ACTIVE);
        adminUser = createUser("admin@pawcare.test", "Admin User", "Password123", SystemRole.ADMIN, UserStatus.ACTIVE);
        lockedUser = createUser("locked@pawcare.test", "Locked User", "Password123", SystemRole.USER, UserStatus.LOCKED);
    }

    @Test
    void unauthenticatedUserCannotAccessProtectedPages() throws Exception {
        mockMvc.perform(get("/profile"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/profile/password"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));

        mockMvc.perform(get("/admin/users"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void normalUserCannotAccessAdminPage() throws Exception {
        mockMvc.perform(get("/admin/users")
                        .with(user(new CustomUserDetails(normalUser))))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminUserCanAccessAdminPage() throws Exception {
        mockMvc.perform(get("/admin/users")
                        .with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users"));
    }

    @Test
    void wrongPasswordCannotLogin() throws Exception {
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", normalUser.getEmail())
                        .param("password", "WrongPassword"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=true"));
    }

    @Test
    void lockedAccountCannotLogin() throws Exception {
        mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", lockedUser.getEmail())
                        .param("password", "Password123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?locked=true"));
    }

    @Test
    void duplicateEmailCannotRegister() throws Exception {
        mockMvc.perform(post("/register")
                        .with(csrf())
                        .param("fullName", "Duplicate Person")
                        .param("email", normalUser.getEmail())
                        .param("password", "Password123")
                        .param("confirmPassword", "Password123"))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/register"))
                .andExpect(model().attributeHasFieldErrors("registerForm", "email"));
    }

    @Test
    void logoutShouldInvalidateSession() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/login")
                        .with(csrf())
                        .param("email", normalUser.getEmail())
                        .param("password", "Password123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profile"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        assertThat(session).isNotNull();

        mockMvc.perform(get("/profile").session(session))
                .andExpect(status().isOk());

        mockMvc.perform(post("/logout").session(session).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?logout=true"));

        assertThat(session.isInvalid()).isTrue();

        mockMvc.perform(get("/profile").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void userCannotModifyAnotherUserProfileByForgingIdParameter() throws Exception {
        mockMvc.perform(post("/profile")
                        .with(user(new CustomUserDetails(normalUser)))
                        .with(csrf())
                        .param("id", String.valueOf(otherUser.getId()))
                        .param("userId", String.valueOf(otherUser.getId()))
                        .param("fullName", "Updated Own Name")
                        .param("phone", "0909998888"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profile"));

        User reloadedSelf = userRepository.findById(normalUser.getId()).orElseThrow();
        User reloadedOther = userRepository.findById(otherUser.getId()).orElseThrow();

        assertThat(reloadedSelf.getFullName()).isEqualTo("Updated Own Name");
        assertThat(reloadedOther.getFullName()).isEqualTo("Other User");
        assertThat(reloadedOther.getPhone()).isNull();
    }

    @Test
    void postWithoutCsrfTokenIsRejected() throws Exception {
        mockMvc.perform(post("/profile")
                        .with(user(new CustomUserDetails(normalUser)))
                        .param("fullName", "No Csrf Attempt"))
                .andExpect(status().isForbidden());
    }

    @Test
    void userCanUploadAvatarFileOnProfile() throws Exception {
        MockMultipartFile avatarFile = new MockMultipartFile(
                "avatarFile",
                "avatar.png",
                "image/png",
                new byte[]{10, 20, 30, 40}
        );

        mockMvc.perform(multipart("/profile")
                        .file(avatarFile)
                        .with(user(new CustomUserDetails(normalUser)))
                        .with(csrf())
                        .param("fullName", "User With Avatar"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/profile"));

        User reloaded = userRepository.findById(normalUser.getId()).orElseThrow();
        assertThat(reloaded.getAvatarUrl()).startsWith("/uploads/avatars/").endsWith(".png");
    }

    @Test
    void invalidAvatarFileIsRejectedOnProfile() throws Exception {
        MockMultipartFile badFile = new MockMultipartFile(
                "avatarFile",
                "script.html",
                "text/html",
                "<script>alert(1)</script>".getBytes()
        );

        mockMvc.perform(multipart("/profile")
                        .file(badFile)
                        .with(user(new CustomUserDetails(normalUser)))
                        .with(csrf())
                        .param("fullName", "User One"))
                .andExpect(status().isOk())
                .andExpect(view().name("profile/index"))
                .andExpect(model().attributeHasFieldErrors("profileForm", "avatarUrl"));
    }

    private User createUser(String email, String fullName, String rawPassword, SystemRole role, UserStatus status) {
        User user = new User();
        user.setEmail(email);
        user.setFullName(fullName);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setStatus(status);
        return userRepository.saveAndFlush(user);
    }
}
