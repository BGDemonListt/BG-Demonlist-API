package com.bgdl.bgdl.integration;

import com.bgdl.bgdl.enums.Provider;
import com.bgdl.bgdl.enums.Role;
import com.bgdl.bgdl.exceptions.user.UserOAuth2DisabledException;
import com.bgdl.bgdl.models.dto.auth.OAuth2UserInfoDTO;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.repositories.TokenRepository;
import com.bgdl.bgdl.repositories.UserRepository;
import com.bgdl.bgdl.services.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.datasource.url=jdbc:h2:mem:user-deletion;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "FRONTEND_URL=http://localhost:3000",
    "BACKEND_URL=http://localhost:8080",
    "spring.security.jwt.secret-key=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
    "spring.security.jwt.expiration=60000",
    "spring.security.jwt.refresh-token.expiration=300000",
    "spring.mail.username=test@example.com",
    "spring.mail.password=test",
    "GOOGLE_CLIENT_ID=test",
    "GOOGLE_CLIENT_SECRET=test",
    "DISCORD_CLIENT_ID=test",
    "DISCORD_CLIENT_SECRET=test"
})
@AutoConfigureMockMvc
class UserDeletionAuthenticationIntegrationTest {
    private static final String PASSWORD = "test-password";
    private static final String ACCESS_COOKIE = "BGDL_ACCESS_TOKEN";
    private static final String REFRESH_COOKIE = "BGDL_REFRESH_TOKEN";

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private TokenRepository tokens;
    @Autowired private UserService userService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    void onlySuperAdminsChangeAdminMembershipAndExistingSessionsUseTheNewRole() throws Exception {
        User superAdmin = createUser("role-super-admin@example.com", Role.SUPER_ADMIN);
        User admin = createUser("role-admin@example.com", Role.ADMIN);
        User member = createUser("role-member@example.com", Role.USER);
        Cookie[] superAdminCookies = signIn(superAdmin);
        Cookie[] adminCookies = signIn(admin);
        Cookie[] memberCookies = signIn(member);

        mvc.perform(get("/api/v1/auth/me").cookie(superAdminCookies))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("SUPER_ADMIN"));
        mvc.perform(get("/api/v1/users/all").param("role", "SUPER_ADMIN").cookie(superAdminCookies))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].role").value("SUPER_ADMIN"));
        mvc.perform(changeRole(member, Role.ADMIN).cookie(memberCookies))
                .andExpect(status().isForbidden());
        mvc.perform(changeRole(member, Role.ADMIN).cookie(adminCookies))
                .andExpect(status().isForbidden());
        mvc.perform(changeRole(admin, Role.USER).cookie(adminCookies))
                .andExpect(status().isForbidden());

        mvc.perform(changeRole(member, Role.ADMIN).cookie(superAdminCookies))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/all").cookie(memberCookies)).andExpect(status().isOk());
        mvc.perform(changeRole(member, Role.USER).cookie(superAdminCookies))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/all").cookie(memberCookies))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auth/me").cookie(memberCookies))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.role").value("USER"));
    }

    @Test
    void superAdminRoleAndSignInStateAreProtectedFromAdministrativeWrites() throws Exception {
        User superAdmin = createUser("protected-super-admin@example.com", Role.SUPER_ADMIN);
        User otherSuperAdmin = createUser("other-super-admin@example.com", Role.SUPER_ADMIN);
        User admin = createUser("protected-admin@example.com", Role.ADMIN);
        Cookie[] superAdminCookies = signIn(superAdmin);
        Cookie[] adminCookies = signIn(admin);

        mvc.perform(changeRole(admin, Role.SUPER_ADMIN).cookie(superAdminCookies))
                .andExpect(status().isForbidden());
        mvc.perform(changeRole(otherSuperAdmin, Role.ADMIN).cookie(superAdminCookies))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/users/{id}", admin.getId()).cookie(superAdminCookies)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/users/{id}", superAdmin.getId()).cookie(adminCookies)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"other-password\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/users/{id}", superAdmin.getId()).cookie(adminCookies))
                .andExpect(status().isForbidden());

        mvc.perform(put("/api/v1/users/{id}", admin.getId()).cookie(superAdminCookies)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Edited Admin\",\"email\":\"protected-admin@example.com\","
                                + "\"enabled\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void adminDeletionRetainsAccountAndRequiresFreshLoginAfterRestore() throws Exception {
        User admin = createUser("admin@example.com", Role.ADMIN);
        User target = createUser("target@example.com", Role.USER);
        Cookie adminCookie = signIn(admin)[0];
        Cookie[] oldCookies = signIn(target);
        mvc.perform(get("/api/v1/auth/me").cookie(oldCookies)).andExpect(status().isOk());

        mvc.perform(delete("/api/v1/users/{id}", target.getId()).cookie(adminCookie))
                .andExpect(status().isOk());

        User deleted = users.findById(target.getId()).orElseThrow();
        assertNotNull(deleted.getDeletedAt());
        assertTrue(deleted.isEnabled());
        assertTrue(tokens.findAllByUser(deleted).isEmpty());
        mvc.perform(loginRequest(deleted)).andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        assertCookiesRejected(oldCookies);

        OAuth2UserInfoDTO googleUser = new OAuth2UserInfoDTO();
        googleUser.setEmail(target.getEmail());
        googleUser.setProvider(Provider.GOOGLE);
        assertThrows(UserOAuth2DisabledException.class,
                () -> userService.processOAuthUser(googleUser));

        mvc.perform(delete("/api/v1/users/{id}", target.getId()).cookie(adminCookie))
                .andExpect(status().isOk());

        assertNull(users.findById(target.getId()).orElseThrow().getDeletedAt());
        assertEquals(target.getId(), userService.processOAuthUser(googleUser).getId());
        mvc.perform(get("/api/v1/auth/me").cookie(signIn(target))).andExpect(status().isOk());
        assertCookiesRejected(oldCookies);
    }

    @Test
    void existingSoftDeletedAccountCannotUseCookiesStillStoredInDatabase() throws Exception {
        User target = createUser("previously-deleted@example.com", Role.ADMIN);
        final Cookie[] cookies = signIn(target);
        target.delete();
        users.saveAndFlush(target);
        assertEquals(2, tokens.findAllByUser(target).size());

        assertCookiesRejected(cookies);
        mvc.perform(get("/api/v1/users/all").cookie(cookies)).andExpect(status().isForbidden());

        User admin = createUser("restore-admin@example.com", Role.ADMIN);
        Cookie adminCookie = signIn(admin)[0];
        mvc.perform(delete("/api/v1/users/{id}", target.getId()).cookie(adminCookie))
                .andExpect(status().isOk());

        assertNull(users.findById(target.getId()).orElseThrow().getDeletedAt());
        assertCookiesRejected(cookies);
    }

    @Test
    void savingProfileChangesStartedBeforeDeletionDoesNotRestoreTheAccount() {
        User admin = createUser("concurrent-admin@example.com", Role.ADMIN);
        User target = createUser("concurrent-target@example.com", Role.USER);
        TransactionTemplate profileUpdate = new TransactionTemplate(transactionManager);
        TransactionTemplate deletion = new TransactionTemplate(transactionManager);
        deletion.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        profileUpdate.executeWithoutResult(status -> {
            User editing = users.findById(target.getId()).orElseThrow();
            deletion.executeWithoutResult(deleting -> userService.deleteUserById(target.getId(),
                    userService.toPublicUserResponse(admin)));
            editing.setName("Updated Name");
        });

        User deleted = users.findById(target.getId()).orElseThrow();
        assertNotNull(deleted.getDeletedAt());
        assertEquals("Updated Name", deleted.getName());
    }

    private User createUser(String email, Role role) {
        return users.saveAndFlush(User.builder()
                .email(email)
                .name("Test User")
                .password(passwordEncoder.encode(PASSWORD))
                .provider(Provider.LOCAL)
                .role(role)
                .enabled(true)
                .build());
    }

    private MockHttpServletRequestBuilder changeRole(User user, Role role) {
        return patch("/api/v1/users/{id}/role", user.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"%s\"}".formatted(role));
    }

    private Cookie[] signIn(User user) throws Exception {
        ResultActions result = mvc.perform(loginRequest(user)).andExpect(status().isOk());
        return new Cookie[] {
            result.andReturn().getResponse().getCookie(ACCESS_COOKIE),
            result.andReturn().getResponse().getCookie(REFRESH_COOKIE)
        };
    }

    private MockHttpServletRequestBuilder loginRequest(User user) {
        String body = "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(user.getEmail(), PASSWORD);
        return post("/api/v1/auth/authenticate")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private void assertCookiesRejected(Cookie[] cookies) throws Exception {
        mvc.perform(get("/api/v1/auth/me").cookie(cookies)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh-token").cookie(cookies))
                .andExpect(status().isUnauthorized());
    }
}
