package com.pawcare.organization;

import com.pawcare.organization.dto.CreateOrganizationRequest;
import com.pawcare.organization.dto.OrganizationSummaryDto;
import com.pawcare.organization.entity.OrganizationType;
import com.pawcare.organization.service.OrganizationService;
import com.pawcare.security.ActiveHouseholdResolver;
import com.pawcare.security.ActiveOrganizationResolver;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class WorkspaceSwitcherAndRoutingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private OrganizationService organizationService;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private User multiOrgUser;
    private User singleHouseholdUser;
    private User otherShopOwner;

    private OrganizationSummaryDto myHousehold;
    private OrganizationSummaryDto myShop;
    private OrganizationSummaryDto singleHousehold;
    private OrganizationSummaryDto otherShop;

    @BeforeEach
    void setUp() {
        multiOrgUser = createUser("ws-multi@test.local", "Chủ Đa Workspace");
        singleHouseholdUser = createUser("ws-single@test.local", "Chủ Một Hộ");
        otherShopOwner = createUser("ws-other@test.local", "Chủ Shop Khác");

        myHousehold = createOrg(multiOrgUser.getId(), "Nhà Gia Đình Của Tôi", OrganizationType.HOUSEHOLD);
        myShop = createOrg(multiOrgUser.getId(), "PawSpa Quận 1", OrganizationType.PET_SHOP);
        singleHousehold = createOrg(singleHouseholdUser.getId(), "Nhà Độc Lập", OrganizationType.HOUSEHOLD);
        otherShop = createOrg(otherShopOwner.getId(), "Shop Đối Thủ Bí Mật", OrganizationType.PET_SHOP);
    }

    @Test
    void multiWorkspaceUserCanSwitchBetweenHouseholdAndPetShopWithoutStaleData() throws Exception {
        MockHttpSession session = new MockHttpSession();

        // 1. Switch to PET_SHOP -> redirects to /shop/dashboard and clears household session hint
        mockMvc.perform(post("/workspaces/switch")
                        .param("organizationId", String.valueOf(myShop.id()))
                        .session(session)
                        .with(user(new CustomUserDetails(multiOrgUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/shop/dashboard"));

        assertThat(session.getAttribute(ActiveOrganizationResolver.SESSION_KEY)).isEqualTo(myShop.id());
        assertThat(session.getAttribute(ActiveHouseholdResolver.SESSION_KEY)).isNull();

        // 2. Render /shop/dashboard -> displays PawSpa Quận 1, does NOT display otherShop
        mockMvc.perform(get("/shop/dashboard")
                        .session(session)
                        .with(user(new CustomUserDetails(multiOrgUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("shop/dashboard"))
                .andExpect(content().string(containsString("PawSpa Quận 1")))
                .andExpect(content().string(containsString(myShop.code())))
                .andExpect(content().string(not(containsString("Shop Đối Thủ Bí Mật"))));

        // 3. Switch back to HOUSEHOLD -> redirects to /dashboard and renders Household Dashboard cleanly
        mockMvc.perform(post("/workspaces/switch")
                        .param("organizationId", String.valueOf(myHousehold.id()))
                        .session(session)
                        .with(user(new CustomUserDetails(multiOrgUser)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        assertThat(session.getAttribute(ActiveOrganizationResolver.SESSION_KEY)).isEqualTo(myHousehold.id());
        assertThat(session.getAttribute(ActiveHouseholdResolver.SESSION_KEY)).isEqualTo(myHousehold.householdId());

        mockMvc.perform(get("/dashboard")
                        .session(session)
                        .with(user(new CustomUserDetails(multiOrgUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard/index"))
                .andExpect(content().string(containsString("Nhà Gia Đình Của Tôi")));
    }

    @Test
    void singleWorkspaceHouseholdUserWorksNormallyAndShopDashboardRedirectsSafely() throws Exception {
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(get("/dashboard")
                        .session(session)
                        .with(user(new CustomUserDetails(singleHouseholdUser))))
                .andExpect(status().isOk())
                .andExpect(view().name("dashboard/index"))
                .andExpect(content().string(containsString("Nhà Độc Lập")));

        // Trying to open /shop/dashboard while in HOUSEHOLD redirects safely to /dashboard
        mockMvc.perform(get("/shop/dashboard")
                        .session(session)
                        .with(user(new CustomUserDetails(singleHouseholdUser))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    void cannotSwitchToUnauthorizedWorkspace() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(ActiveOrganizationResolver.SESSION_KEY, myHousehold.id());

        mockMvc.perform(post("/workspaces/switch")
                        .param("organizationId", String.valueOf(otherShop.id()))
                        .session(session)
                        .with(user(new CustomUserDetails(multiOrgUser)))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        // Session active org remains untouched (still myHousehold)
        assertThat(session.getAttribute(ActiveOrganizationResolver.SESSION_KEY)).isEqualTo(myHousehold.id());
    }

    private OrganizationSummaryDto createOrg(Long ownerId, String name, OrganizationType type) {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName(name);
        req.setType(type);
        return organizationService.createOrganization(ownerId, req);
    }

    private User createUser(String email, String fullName) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName(fullName);
        u.setRole(SystemRole.USER);
        u.setStatus(UserStatus.ACTIVE);
        return userRepository.save(u);
    }
}
