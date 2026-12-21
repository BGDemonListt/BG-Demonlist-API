package com.bgdl.bgdl.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bgdl.bgdl.config.schedulers.UserCleanupScheduler;
import com.bgdl.bgdl.enums.Provider;
import com.bgdl.bgdl.models.dto.auth.AuthenticationSession;
import com.bgdl.bgdl.models.dto.auth.OAuth2UserInfoDTO;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.repositories.TokenRepository;
import com.bgdl.bgdl.repositories.UserRepository;
import com.bgdl.bgdl.repositories.VerificationTokenRepository;
import com.bgdl.bgdl.services.PlayerService;
import com.bgdl.bgdl.services.auth.TokenService;
import com.bgdl.bgdl.services.impl.auth.GoogleSignInClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest(properties = {
    "application.security.registration.require-email-verification=true",
    "spring.flyway.enabled=false",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.datasource.url=jdbc:h2:mem:registration;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "FRONTEND_URL=http://localhost:3000",
    "BACKEND_URL=http://localhost:8080",
    "spring.security.jwt.secret-key=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
    "spring.security.jwt.expiration=60000",
    "spring.security.jwt.refresh-token.expiration=300000",
    "spring.mail.username=sender@example.com",
    "spring.mail.password=test",
    "GOOGLE_CLIENT_ID=test",
    "GOOGLE_CLIENT_SECRET=test",
    "DISCORD_CLIENT_ID=test",
    "DISCORD_CLIENT_SECRET=test"
})
@AutoConfigureMockMvc
class RegistrationAuthenticationIntegrationTest {
    private static final String PASSWORD = "test-password";
    private static final String ACCESS_COOKIE = "BGDL_ACCESS_TOKEN";
    private static final String REFRESH_COOKIE = "BGDL_REFRESH_TOKEN";

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private TokenRepository tokens;
    @Autowired private VerificationTokenRepository verificationTokens;
    @Autowired private TokenService tokenService;
    @Autowired private PlayerService playerService;
    @Autowired private UserCleanupScheduler cleanupScheduler;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private JavaMailSender mailSender;
    @MockitoBean private GoogleSignInClient googleSignInClient;

    @Test
    void registrationSendsConfirmationLinkAndRequiresSignInAfterConfirmation() throws Exception {
        String email = "register@example.com";
        register(email, PASSWORD).andExpect(status().isNoContent())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        User user = users.findByEmail(email).orElseThrow();
        assertFalse(user.isEnabled());
        assertNull(user.getPlayer());
        assertTrue(tokens.findAllByUser(user).isEmpty());

        assertPasswordSignInRejected(email);
        AuthenticationSession oldSession = tokenService.generateAuthenticationSession(user);
        mvc.perform(get("/api/v1/auth/me")
                .cookie(new Cookie(ACCESS_COOKIE, oldSession.getAccessToken())))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh-token")
                .cookie(new Cookie(REFRESH_COOKIE, oldSession.getRefreshToken())))
                .andExpect(status().isUnauthorized());

        SimpleMailMessage mail = lastMail(1);
        assertEquals("sender@example.com", mail.getFrom());
        assertEquals(email, mail.getTo()[0]);
        URI link = confirmationLink(mail);
        assertEquals("/api/v1/auth/registrationConfirm", link.getPath());
        mvc.perform(get(link.getRawPath() + "?" + link.getRawQuery()))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("http://localhost:3000/login"))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        User confirmed = users.findById(user.getId()).orElseThrow();
        assertTrue(confirmed.isEnabled());
        assertTrue(confirmed.isEmailVerified());
        assertNull(confirmed.getPlayer());
        assertTrue(tokens.findAllByUser(confirmed).isEmpty());
        passwordSignIn(email).andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));
    }

    @Test
    void failedSmtpSendRollsBackRegistrationSoItCanBeRetried() throws Exception {
        String email = "smtp-failure@example.com";
        doThrow(new MailAuthenticationException("test failure")).doNothing()
                .when(mailSender).send(any(SimpleMailMessage.class));

        register(email, PASSWORD).andExpect(status().isServiceUnavailable())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        assertTrue(users.findByEmail(email).isEmpty());
        assertNull(verificationTokens.findByToken(confirmationToken(lastMail(1))));

        register(email, PASSWORD).andExpect(status().isNoContent());
        assertFalse(users.findByEmail(email).orElseThrow().isEnabled());
    }

    @Test
    void pendingRegistrationCanRequestFreshLinkWithItsOriginalPassword() throws Exception {
        String email = "resend@example.com";
        register(email, PASSWORD).andExpect(status().isNoContent());
        User user = users.findByEmail(email).orElseThrow();
        final String originalToken = confirmationToken(lastMail(1));
        jdbc.update("UPDATE users SET created_at = ? WHERE id = ?",
                LocalDateTime.now().minusDays(2), user.getId());

        register(email, "different-password").andExpect(status().isBadRequest());
        register(email, PASSWORD).andExpect(status().isNoContent())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        final String freshToken = confirmationToken(lastMail(2));
        assertNull(verificationTokens.findByToken(originalToken));

        cleanupScheduler.deleteUnconfirmedUsers();
        assertEquals(user.getId(), users.findByEmail(email).orElseThrow().getId());
        confirm(freshToken).andExpect(status().isFound());
    }

    @Test
    void failedResendPreservesTheExistingConfirmationLink() throws Exception {
        String email = "resend-failure@example.com";
        register(email, PASSWORD).andExpect(status().isNoContent());
        String originalToken = confirmationToken(lastMail(1));
        doThrow(new MailAuthenticationException("test failure"))
                .when(mailSender).send(any(SimpleMailMessage.class));

        register(email, PASSWORD).andExpect(status().isServiceUnavailable());
        confirm(originalToken).andExpect(status().isFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{\"email\":\"unverified@gmail.com\",\"email_verified\":false}",
        "{\"email\":\"third-party@example.com\",\"email_verified\":true}"
    })
    void googleRejectsProfilesWithoutCurrentProofOfMailboxOwnership(String json) throws Exception {
        OAuth2UserInfoDTO profile = objectMapper.readValue(json, OAuth2UserInfoDTO.class);
        when(googleSignInClient.getUserInfo("test-code")).thenReturn(profile);

        googleSignIn().andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
        assertTrue(users.findByEmail(profile.getEmail()).isEmpty());
    }

    @Test
    void googleSignInCreatesEnabledAccountWithoutAssigningAPlayer() throws Exception {
        String email = "new-workspace@example.com";
        mockGoogleProfile(email, ",\"hd\":\"example.com\"");

        googleSignIn().andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));
        User user = users.findByEmail(email).orElseThrow();
        assertTrue(user.isEnabled());
        assertEquals(Provider.GOOGLE, user.getProvider());
        assertNull(user.getPlayer());
    }

    @Test
    void verifiedGmailEnablesPendingAccountAndClearsUnverifiedPassword() throws Exception {
        String email = "pending-google@gmail.com";
        register(email, PASSWORD).andExpect(status().isNoContent());
        User pending = users.findByEmail(email).orElseThrow();
        final String registrationToken = confirmationToken(lastMail(1));
        mockGoogleProfile(email, "");

        googleSignIn().andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));
        User user = users.findByEmail(email).orElseThrow();
        assertEquals(pending.getId(), user.getId());
        assertTrue(user.isEnabled());
        assertEquals(Provider.GOOGLE, user.getProvider());
        assertNull(user.getPlayer());
        assertNull(user.getPassword());
        assertNull(verificationTokens.findByToken(registrationToken));
        assertPasswordSignInRejected(email);
    }

    @Test
    void verifiedGmailSignInPreservesTheConfirmedLocalPasswordAndLinkedPlayer() throws Exception {
        String email = "confirmed-google@gmail.com";
        register(email, PASSWORD).andExpect(status().isNoContent());
        confirm(confirmationToken(lastMail(1))).andExpect(status().isFound());
        User confirmed = users.findByEmail(email).orElseThrow();
        playerService.createPlayer(confirmed);
        mockGoogleProfile(email, "");

        googleSignIn().andExpect(status().isOk());
        User user = users.findByEmail(email).orElseThrow();
        assertEquals(confirmed.getId(), user.getId());
        assertEquals(confirmed.getPlayer().getId(), user.getPlayer().getId());
        assertTrue(user.isEnabled());
        passwordSignIn(email).andExpect(status().isOk());
    }

    private void mockGoogleProfile(String email, String extraFields) throws Exception {
        String json = "{\"email\":\"%s\",\"email_verified\":true%s}".formatted(email, extraFields);
        OAuth2UserInfoDTO profile = objectMapper.readValue(json, OAuth2UserInfoDTO.class);
        when(googleSignInClient.getUserInfo("test-code")).thenReturn(profile);
    }

    private ResultActions register(String email, String password) throws Exception {
        String json = "{\"email\":\"%s\",\"password\":\"%s\",\"name\":\"Test Player\"}".formatted(email, password);
        return mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions passwordSignIn(String email) throws Exception {
        String json = "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD);
        return mvc.perform(post("/api/v1/auth/authenticate").contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private void assertPasswordSignInRejected(String email) throws Exception {
        passwordSignIn(email).andExpect(status().isBadRequest())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
    }

    private ResultActions confirm(String token) throws Exception {
        return mvc.perform(get("/api/v1/auth/registrationConfirm").param("token", token));
    }

    private ResultActions googleSignIn() throws Exception {
        return mvc.perform(get("/api/v1/oauth2/authenticate/google").param("code", "test-code"));
    }

    private SimpleMailMessage lastMail(int count) {
        ArgumentCaptor<SimpleMailMessage> messages = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(count)).send(messages.capture());
        return messages.getValue();
    }

    private URI confirmationLink(SimpleMailMessage mail) {
        return mail.getText().lines()
                .filter(line -> line.startsWith("http://"))
                .map(URI::create)
                .findFirst()
                .orElseThrow();
    }

    private String confirmationToken(SimpleMailMessage mail) {
        return confirmationLink(mail).getQuery().substring("token=".length());
    }
}
