package com.pawcare.admin;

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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminLayoutSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User adminUser;
    private User normalUser;

    @BeforeEach
    void setUp() {
        adminUser = createUser("admin-layout@test.local", "Quản Trị Viên", SystemRole.ADMIN);
        normalUser = createUser("user-layout@test.local", "Người Dùng Thường", SystemRole.USER);
    }

    @Test
    void adminCanAccessAdminLayoutWithIsolatedAdminCss() throws Exception {
        mockMvc.perform(get("/admin").with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/admin.css")))
                .andExpect(content().string(containsString("admin-sidebar")))
                .andExpect(content().string(containsString("admin-breadcrumb")));

        mockMvc.perform(get("/admin/users").with(user(new CustomUserDetails(adminUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/admin.css")))
                .andExpect(content().string(containsString("admin-sidebar")))
                .andExpect(content().string(containsString("admin-breadcrumb")));
    }

    @Test
    void normalUserIsForbiddenFromAdminAreaAndUserPagesRemainUnaffected() throws Exception {
        mockMvc.perform(get("/admin").with(user(new CustomUserDetails(normalUser))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/admin/users").with(user(new CustomUserDetails(normalUser))))
                .andExpect(status().isForbidden());

        // User area does not load Admin CSS
        mockMvc.perform(get("/households").with(user(new CustomUserDetails(normalUser))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/css/admin.css"))));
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
}
