package com.bgdl.bgdl.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bgdl.bgdl.enums.gd.DemonDifficulty;
import com.bgdl.bgdl.models.dto.auth.OAuth2UserInfoDTO;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.models.request.PlayerCreateRequest;
import com.bgdl.bgdl.models.request.auth.RegisterRequest;
import com.bgdl.bgdl.repositories.DemonRepository;
import com.bgdl.bgdl.repositories.PlayerRepository;
import com.bgdl.bgdl.repositories.TokenRepository;
import com.bgdl.bgdl.repositories.UserRepository;
import com.bgdl.bgdl.repositories.VerificationTokenRepository;
import com.bgdl.bgdl.services.PlayerClaimService;
import com.bgdl.bgdl.services.PlayerService;
import com.bgdl.bgdl.services.UserService;
import com.bgdl.bgdl.services.auth.TokenService;
import com.bgdl.bgdl.services.impl.auth.GoogleSignInClient;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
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
class RegistrationWithoutConfirmationIntegrationTest {
    private static final String PASSWORD = "test-password";
    private static final String ACCESS_COOKIE = "BGDL_ACCESS_TOKEN";

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private DemonRepository demons;
    @Autowired private PlayerRepository players;
    @Autowired private PlayerService playerService;
    @Autowired private PlayerClaimService playerClaimService;
    @Autowired private UserService userService;
    @Autowired private TokenService tokenService;
    @Autowired private TokenRepository tokens;
    @Autowired private VerificationTokenRepository verificationTokens;

    @MockitoBean private JavaMailSender mailSender;
    @MockitoBean private GoogleSignInClient googleSignInClient;

    @Test
    void registrationEnablesPasswordSignInWithoutSendingAnEmailOrCreatingASession() throws Exception {
        String email = "register-without-smtp@example.com";
        register(email, PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationRequired").value(false))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

        User user = users.findByEmail(email).orElseThrow();
        assertTrue(user.isEnabled());
        assertFalse(user.isEmailVerified());
        assertNull(user.getPlayer());
        assertTrue(tokens.findAllByUser(user).isEmpty());
        verifyNoInteractions(mailSender);
        passwordSignIn(email).andExpect(status().isOk())
                .andExpect(header().exists(HttpHeaders.SET_COOKIE));
    }

    @Test
    void pendingRegistrationCanBeActivatedWithTheOriginalPassword() throws Exception {
        String email = "pending-without-smtp@example.com";
        RegisterRequest request = new RegisterRequest();
        request.setEmail(email);
        request.setName("Pending Player");
        request.setPassword(PASSWORD);
        User pending = userService.createUser(request);
        tokenService.createVerificationToken(pending, "previous-confirmation-token");

        register(email, "different-password").andExpect(status().isBadRequest());
        register(email, PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationRequired").value(false));

        User active = users.findByEmail(email).orElseThrow();
        assertEquals(pending.getId(), active.getId());
        assertTrue(active.isEnabled());
        assertFalse(active.isEmailVerified());
        assertNull(active.getPlayer());
        assertNull(verificationTokens.findByToken("previous-confirmation-token"));
        verifyNoInteractions(mailSender);
        passwordSignIn(email).andExpect(status().isOk());
    }

    @Test
    void verifiedGoogleSignInReplacesUnverifiedLocalCredentialsAndSessions() throws Exception {
        String email = "unverified-password@gmail.com";
        register(email, PASSWORD).andExpect(status().isOk());
        Cookie oldSession = passwordSignIn(email).andExpect(status().isOk())
                .andReturn().getResponse().getCookie(ACCESS_COOKIE);
        assertNotNull(oldSession);

        OAuth2UserInfoDTO profile = new OAuth2UserInfoDTO();
        profile.setEmail(email);
        profile.setEmailVerified(true);
        when(googleSignInClient.getUserInfo("test-code")).thenReturn(profile);

        mvc.perform(get("/api/v1/oauth2/authenticate/google").param("code", "test-code"))
                .andExpect(status().isOk()).andExpect(header().exists(HttpHeaders.SET_COOKIE));
        User user = users.findByEmail(email).orElseThrow();
        assertTrue(user.isEmailVerified());
        assertNull(user.getPlayer());
        assertNull(user.getPassword());
        passwordSignIn(email).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/auth/me").cookie(oldSession)).andExpect(status().isUnauthorized());
    }

    @Test
    void firstSuccessfulRecordCreatesAPlayerAndLaterSubmissionsUseIt() throws Exception {
        String email = "first-record@example.com";
        long initialPlayerCount = players.count();
        register(email, PASSWORD).andExpect(status().isOk());
        Cookie access = accessCookie(email);
        mvc.perform(get("/api/v1/auth/me").cookie(access))
                .andExpect(jsonPath("$.user.playerId").isEmpty())
                .andExpect(jsonPath("$.canRequestPlayerClaim").value(true));

        submit(access, UUID.randomUUID()).andExpect(status().isNotFound());
        assertNull(users.findByEmail(email).orElseThrow().getPlayer());
        assertEquals(initialPlayerCount, players.count());

        submit(access, createDemon(810001L, 1)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.holder.name").value("Test Player"));
        UUID playerId = users.findByEmail(email).orElseThrow().getPlayer().getId();
        submit(access, createDemon(810002L, 2)).andExpect(status().isOk())
                .andExpect(jsonPath("$.holder.id").value(playerId.toString()));
        assertEquals(initialPlayerCount + 1, players.count());
        mvc.perform(get("/api/v1/auth/me").cookie(access))
                .andExpect(jsonPath("$.user.playerId").value(playerId.toString()))
                .andExpect(jsonPath("$.canRequestPlayerClaim").value(false));
    }

    @Test
    void firstRecordUsesAnApprovedClaimWithoutCreatingAnotherPlayer() throws Exception {
        String email = "claim-before-first-record@example.com";
        register(email, PASSWORD).andExpect(status().isOk());
        Cookie access = accessCookie(email);
        PlayerCreateRequest profile = new PlayerCreateRequest();
        profile.setName("Existing Leaderboard Player");
        UUID playerId = playerService.createUnownedPlayer(profile).getId();
        UUID userId = users.findByEmail(email).orElseThrow().getId();
        UUID adminId = users.findByEmail("admin@example.com").orElseThrow().getId();

        var claim = playerClaimService.requestClaim(userId, playerId);
        playerClaimService.decide(claim.getId(), adminId, true);
        long playerCount = players.count();
        submit(access, createDemon(810003L, 3)).andExpect(status().isOk())
                .andExpect(jsonPath("$.holder.id").value(playerId.toString()));
        assertEquals(playerCount, players.count());
    }

    private UUID createDemon(long levelId, int position) {
        Demon demon = Demon.builder()
                .levelId(levelId).levelTitle("Test Demon " + levelId)
                .creatorId(1L).creatorName("Creator").description("Test demon")
                .musicId(1L).musicName("Song").musicCreatorName("Artist")
                .difficulty(DemonDifficulty.EXTREME).requirement(100).position(position).points(1.0)
                .build();
        return demons.saveAndFlush(demon).getId();
    }

    private Cookie accessCookie(String email) throws Exception {
        Cookie access = passwordSignIn(email).andExpect(status().isOk())
                .andReturn().getResponse().getCookie(ACCESS_COOKIE);
        assertNotNull(access);
        return access;
    }

    private ResultActions submit(Cookie access, UUID demonId) throws Exception {
        String json = """
                {"demonId":"%s","progress":100,"youtubeUrl":"https://youtube.com/watch?v=test",
                 "rawFootageUrl":"https://example.com/raw"}
                """.formatted(demonId);
        return mvc.perform(post("/api/v1/records").cookie(access)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions register(String email, String password) throws Exception {
        String json = """
                {"email":"%s","password":"%s","name":"Test Player"}
                """.formatted(email, password);
        return mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions passwordSignIn(String email) throws Exception {
        String json = "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD);
        return mvc.perform(post("/api/v1/auth/authenticate").contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}
