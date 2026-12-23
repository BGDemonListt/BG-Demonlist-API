package com.bgdl.bgdl.integration;

import com.bgdl.bgdl.config.FrontendConfig;
import com.bgdl.bgdl.config.SecurityConfiguration;
import com.bgdl.bgdl.controllers.BadgeController;
import com.bgdl.bgdl.controllers.DemonController;
import com.bgdl.bgdl.controllers.EventController;
import com.bgdl.bgdl.controllers.GuidelinesController;
import com.bgdl.bgdl.controllers.MapPackController;
import com.bgdl.bgdl.controllers.MapPackTierController;
import com.bgdl.bgdl.controllers.PlayerClaimController;
import com.bgdl.bgdl.controllers.PlayerController;
import com.bgdl.bgdl.controllers.RecordSubmissionController;
import com.bgdl.bgdl.controllers.SkillsetTagController;
import com.bgdl.bgdl.controllers.StatsController;
import com.bgdl.bgdl.controllers.UserController;
import com.bgdl.bgdl.controllers.auth.AuthenticationController;
import com.bgdl.bgdl.models.request.EventRequest;
import com.bgdl.bgdl.models.request.GuidelinesRequest;
import com.bgdl.bgdl.models.request.RecordOrderRequest;
import com.bgdl.bgdl.models.response.AdminUserResponse;
import com.bgdl.bgdl.models.response.CurrentPlayerClaimResponse;
import com.bgdl.bgdl.models.response.EventResponse;
import com.bgdl.bgdl.models.response.GuidelinesResponse;
import com.bgdl.bgdl.models.response.PlayerClaimRequestResponse;
import com.bgdl.bgdl.models.response.PlayerDetailsResponse;
import com.bgdl.bgdl.models.response.PublicUserResponse;
import com.bgdl.bgdl.security.cookies.AuthCookieService;
import com.bgdl.bgdl.security.filter.JwtAuthenticationFilter;
import com.bgdl.bgdl.services.BadgeService;
import com.bgdl.bgdl.services.DemonService;
import com.bgdl.bgdl.services.EventService;
import com.bgdl.bgdl.services.ExceptionService;
import com.bgdl.bgdl.services.GuidelinesService;
import com.bgdl.bgdl.services.MapPackService;
import com.bgdl.bgdl.services.impl.MapPackTierService;
import com.bgdl.bgdl.services.PlayerClaimService;
import com.bgdl.bgdl.services.PlayerService;
import com.bgdl.bgdl.services.RecordSubmissionService;
import com.bgdl.bgdl.services.SkillsetTagService;
import com.bgdl.bgdl.services.StatsService;
import com.bgdl.bgdl.services.UserService;
import com.bgdl.bgdl.services.auth.AuthenticationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {UserController.class, RecordSubmissionController.class, SkillsetTagController.class,
        DemonController.class, PlayerController.class, PlayerClaimController.class, AuthenticationController.class,
        BadgeController.class, EventController.class, StatsController.class, GuidelinesController.class,
        MapPackController.class, MapPackTierController.class},
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = {SecurityConfiguration.class, JwtAuthenticationFilter.class}))
@Import(BackendSecurityTest.SecurityConfig.class)
class BackendSecurityTest {
    private static final String ID = "00000000-0000-0000-0000-000000000001";
    private static final String RECORD = """
            {"demonId":"00000000-0000-0000-0000-000000000001","progress":100,
             "youtubeUrl":"https://youtube.com/watch?v=test","rawFootageUrl":"https://example.com/raw"}
            """;

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @MockBean private UserService userService;
    @MockBean private RecordSubmissionService recordService;
    @MockBean private SkillsetTagService tagService;
    @MockBean private DemonService demonService;
    @MockBean private PlayerService playerService;
    @MockBean private PlayerClaimService claimService;
    @MockBean private AuthenticationService authenticationService;
    @MockBean private AuthCookieService cookieService;
    @MockBean private FrontendConfig frontendConfig;
    @MockBean private BadgeService badgeService;
    @MockBean private EventService eventService;
    @MockBean private StatsService statsService;
    @MockBean private ExceptionService exceptionService;
    @MockBean private GuidelinesService guidelinesService;
    @MockBean private MapPackService mapPackService;
    @MockBean private MapPackTierService mapPackTierService;

    @Test
    void mapPackCatalogAndProgressArePublic() throws Exception {
        mvc.perform(get("/api/v1/map-packs")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/map-pack-tiers")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/map-packs/" + ID)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/players/" + ID + "/map-packs")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser
    void mapPackWritesRequireAdmin() throws Exception {
        String path = "/api/v1/map-packs";
        String pack = """
                {"name":"Pack","tierId":"%s","demonIds":["%s","%s","%s"]}
                """.formatted(ID, ID, UUID.randomUUID(), UUID.randomUUID());

        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(pack))
                .andExpect(status().isForbidden());
        mvc.perform(put(path + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(pack))
                .andExpect(status().isForbidden());
        mvc.perform(delete(path + "/" + ID)).andExpect(status().isForbidden());
        String tierPath = "/api/v1/map-pack-tiers";
        String tier = "{\"name\":\"Tier\",\"color\":\"#00AAFF\"}";
        mvc.perform(post(tierPath).contentType(MediaType.APPLICATION_JSON).content(tier))
                .andExpect(status().isForbidden());
        mvc.perform(put(tierPath + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(tier))
                .andExpect(status().isForbidden());
        mvc.perform(put(tierPath + "/" + ID + "/order").param("direction", "UP"))
                .andExpect(status().isForbidden());
        mvc.perform(delete(tierPath + "/" + ID)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void mapPackAdminCanWriteAndRequestsEnforceMinimumSize() throws Exception {
        String path = "/api/v1/map-packs";
        String pack = """
                {"name":"Pack","tierId":"%s","demonIds":["%s","%s","%s"]}
                """.formatted(ID, ID, UUID.randomUUID(), UUID.randomUUID());
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(pack))
                .andExpect(status().isCreated());
        mvc.perform(put(path + "/" + ID).contentType(MediaType.APPLICATION_JSON).content(pack))
                .andExpect(status().isOk());
        mvc.perform(delete(path + "/" + ID)).andExpect(status().isNoContent());
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Pack\",\"tierId\":\"" + ID + "\",\"demonIds\":[]}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .content(pack.replace("\"tierId\":\"" + ID + "\",", "")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void guidelinesArePublicAndReturnBothMarkdownTranslationsWithoutHttpCaching() throws Exception {
        LocalDateTime updatedAt = LocalDateTime.of(2026, 12, 19, 12, 0);
        when(guidelinesService.get()).thenReturn(new GuidelinesResponse("# BG\n\n- Rule", "# EN\n\n- Rule", updatedAt));

        mvc.perform(get("/api/v1/guidelines"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.markdownBg").value("# BG\n\n- Rule"))
                .andExpect(jsonPath("$.markdownEn").value("# EN\n\n- Rule"))
                .andExpect(jsonPath("$.updatedAt").value("2026-12-19T12:00:00"));
    }

    @Test
    void anonymousCannotUpdateGuidelines() throws Exception {
        mvc.perform(put("/api/v1/guidelines").contentType(MediaType.APPLICATION_JSON)
                .content("{\"markdownBg\":\"# BG\",\"markdownEn\":\"# EN\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(guidelinesService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanReplaceGuidelinesAndReceiveBothTranslations() throws Exception {
        GuidelinesRequest body = new GuidelinesRequest("# BG\n\n- Rule  ", "# EN\n\n- Rule");
        when(guidelinesService.update(body)).thenReturn(new GuidelinesResponse(body.markdownBg(), body.markdownEn(),
                LocalDateTime.of(2026, 12, 19, 12, 0)));
        mvc.perform(put("/api/v1/guidelines").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.markdownBg").value(body.markdownBg()))
                .andExpect(jsonPath("$.markdownEn").value(body.markdownEn()));
        verify(guidelinesService).update(body);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void rejectsMissingBlankAndOversizedMarkdownInEitherLanguage() throws Exception {
        for (String invalid : new String[]{null, "", " \n\t", "x".repeat(100001)}) {
            for (GuidelinesRequest body : new GuidelinesRequest[]{new GuidelinesRequest(invalid, "# EN"),
                    new GuidelinesRequest("# BG", invalid)}) {
                mvc.perform(put("/api/v1/guidelines").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
            }
        }
        mvc.perform(put("/api/v1/guidelines").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(guidelinesService);
    }

    static Stream<MockHttpServletRequestBuilder> adminReads() {
        return Stream.of(get("/api/v1/users/" + ID + "/admin"), get("/api/v1/users/all"),
                get("/api/v1/records"), get("/api/v1/player-claims"), get("/api/v1/players/all"),
                get("/api/v1/events/admin"), get("/api/v1/demons/123/records/order"));
    }

    @ParameterizedTest
    @MethodSource("adminReads")
    void anonymousCannotReadAdminData(MockHttpServletRequestBuilder request) throws Exception {
        mvc.perform(request).andExpect(status().isForbidden());
        verifyNoInteractions(userService, recordService, claimService, playerService, eventService);
    }

    @ParameterizedTest
    @MethodSource("adminReads")
    @WithMockUser(roles = "USER")
    void ordinaryUserCannotReadAdminData(MockHttpServletRequestBuilder request) throws Exception {
        mvc.perform(request).andExpect(status().isForbidden());
        verifyNoInteractions(userService, recordService, claimService, playerService, eventService);
    }

    @ParameterizedTest
    @MethodSource("adminReads")
    @WithMockUser(roles = "ADMIN")
    void adminCanReadAdminData(MockHttpServletRequestBuilder request) throws Exception {
        mvc.perform(request).andExpect(status().isOk());
    }

    static Stream<String> publicPaths() {
        return Stream.of("/api/v1/demons", "/api/v1/demons/options", "/api/v1/demons/123/records",
                "/api/v1/skillset-tags", "/api/v1/players/claimable", "/api/v1/stats", "/api/v1/events",
                "/api/v1/badges");
    }

    @ParameterizedTest
    @MethodSource("publicPaths")
    void publicFlowsWorkWithoutAuthentication(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk());
    }

    @Test
    void anonymousCannotSubmitRecordsOrReadOwnData() throws Exception {
        mvc.perform(post("/api/v1/records").contentType(MediaType.APPLICATION_JSON).content(RECORD))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/records/me")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/player-claims/me")).andExpect(status().isForbidden());
        verifyNoInteractions(recordService, claimService);
    }

    @Test
    @WithMockUser(roles = "USER")
    void submissionAndOwnListsUseAuthenticatedAccountId() throws Exception {
        PublicUserResponse user = new PublicUserResponse();
        user.setId(UUID.fromString(ID));
        mvc.perform(post("/api/v1/records").requestAttr(JwtAuthenticationFilter.USER_KEY, user)
                .contentType(MediaType.APPLICATION_JSON).content(RECORD)).andExpect(status().isOk());
        verify(recordService).createForUser(eq(user.getId()), any());
        mvc.perform(get("/api/v1/records/me").requestAttr(JwtAuthenticationFilter.USER_KEY, user))
                .andExpect(status().isOk());
        verify(recordService).getOwn(user.getId(), 1, 20);
        mvc.perform(get("/api/v1/player-claims/me").requestAttr(JwtAuthenticationFilter.USER_KEY, user))
                .andExpect(status().isOk());
        verify(claimService).getCurrent(user.getId());
    }

    @Test
    @WithMockUser(roles = {"USER", "ADMIN"})
    void ownClaimResponseContainsOnlyCurrentPlayerAndPendingClaim() throws Exception {
        PublicUserResponse user = new PublicUserResponse();
        user.setId(UUID.fromString(ID));
        PlayerDetailsResponse player = new PlayerDetailsResponse();
        player.setId(UUID.randomUUID());
        player.setName("Current Player");
        PlayerClaimRequestResponse pending = new PlayerClaimRequestResponse();
        pending.setId(UUID.randomUUID());
        when(claimService.getCurrent(user.getId())).thenReturn(new CurrentPlayerClaimResponse(player, pending));

        mvc.perform(get("/api/v1/player-claims/me").requestAttr(JwtAuthenticationFilter.USER_KEY, user)
                .param("userId", UUID.randomUUID().toString()).param("status", "REJECTED")
                .param("page", "2").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.player.id").value(player.getId().toString()))
                .andExpect(jsonPath("$.pendingClaim.id").value(pending.getId().toString()))
                .andExpect(jsonPath("$.content").doesNotExist())
                .andExpect(jsonPath("$.totalElements").doesNotExist());
        verify(claimService).getCurrent(user.getId());
    }

    @Test
    @WithMockUser(roles = "USER")
    void ownClaimResponseSupportsNoLinkedPlayerOrPendingClaim() throws Exception {
        PublicUserResponse user = new PublicUserResponse();
        user.setId(UUID.fromString(ID));
        when(claimService.getCurrent(user.getId())).thenReturn(new CurrentPlayerClaimResponse(null, null));

        mvc.perform(get("/api/v1/player-claims/me").requestAttr(JwtAuthenticationFilter.USER_KEY, user))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.player").isEmpty())
                .andExpect(jsonPath("$.pendingClaim").isEmpty());
    }

    @Test
    @WithMockUser(roles = "USER")
    void invalidSubmissionsFailBeforePersistence() throws Exception {
        for (String body : new String[]{"{}", RECORD.replace("100", "101"),
                RECORD.replace("https://example.com/raw", ""),
                RECORD.replace("https://example.com/raw", "https://example.com/" + "x".repeat(256)),
                RECORD.replace("https://youtube.com/watch?v=test", "https://youtube.com/" + "x".repeat(256))}) {
            mvc.perform(post("/api/v1/records").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(recordService);
    }

    static Stream<MockHttpServletRequestBuilder> adminWrites() {
        return Stream.of(put("/api/v1/guidelines").content("{\"markdownBg\":\"# BG\",\"markdownEn\":\"# EN\"}"),
                request(HttpMethod.POST, "/api/v1/badges").content("{\"code\":\"TEST\",\"name\":\"Test\"}"),
                request(HttpMethod.PATCH, "/api/v1/demons/123/thumbnail").content("{\"enabled\":true}"),
                put("/api/v1/demons/123/records/order")
                        .content("{\"revision\":0,\"recordIds\":[]}"),
                request(HttpMethod.PUT, "/api/v1/badges/" + ID).content("{\"code\":\"TEST\",\"name\":\"Test\"}"),
                request(HttpMethod.DELETE, "/api/v1/badges/" + ID),
                request(HttpMethod.PUT, "/api/v1/badges/" + ID + "/players/" + ID),
                request(HttpMethod.DELETE, "/api/v1/badges/" + ID + "/players/" + ID),
                request(HttpMethod.DELETE, "/api/v1/events/" + ID),
                request(HttpMethod.DELETE, "/api/v1/users/" + ID + "/player"),
                post("/api/v1/events").content("""
                        {"titleBg":"BG","titleEn":"EN","startedAt":"2026-12-01T00:00:00"}
                        """),
                request(HttpMethod.PUT, "/api/v1/events/" + ID).content("""
                        {"titleBg":"BG","titleEn":"EN","startedAt":"2026-12-01T00:00:00"}
                        """));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanSaveRecordOrderAndInvalidPayloadsAreRejected() throws Exception {
        String path = "/api/v1/demons/123/records/order";
        RecordOrderRequest body = new RecordOrderRequest(0L, List.of(UUID.fromString(ID)));
        when(recordService.replaceOrder(123L, body)).thenReturn(1L);
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isOk()).andExpect(jsonPath("$").value(1));
        verify(recordService).replaceOrder(123L, body);

        for (String invalid : List.of("{}", "{\"revision\":-1,\"recordIds\":[]}",
                "{\"revision\":0,\"recordIds\":[null]}")) {
            mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
        verifyNoMoreInteractions(recordService);
    }

    @Test
    void anonymousCannotReplaceRecordOrder() throws Exception {
        mvc.perform(put("/api/v1/demons/123/records/order").contentType(MediaType.APPLICATION_JSON)
                .content("{\"revision\":0,\"recordIds\":[]}")).andExpect(status().isForbidden());
        verifyNoInteractions(recordService);
    }

    @Test
    void anonymousCannotUnlinkOwnOrAnotherPlayer() throws Exception {
        mvc.perform(delete("/api/v1/users/me/player")).andExpect(status().is4xxClientError());
        mvc.perform(delete("/api/v1/users/" + ID + "/player")).andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(roles = "USER")
    void ordinaryUserCannotUnlinkOwnPlayerThroughEitherRoute() throws Exception {
        PublicUserResponse user = new PublicUserResponse();
        user.setId(UUID.fromString(ID));
        mvc.perform(delete("/api/v1/users/me/player").requestAttr(JwtAuthenticationFilter.USER_KEY, user)
                .param("userId", UUID.randomUUID().toString())).andExpect(status().is4xxClientError());
        mvc.perform(delete("/api/v1/users/" + user.getId() + "/player")
                .requestAttr(JwtAuthenticationFilter.USER_KEY, user)).andExpect(status().isForbidden());
        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanUnlinkTargetAndOwnPlayer() throws Exception {
        UUID targetId = UUID.randomUUID();
        mvc.perform(delete("/api/v1/users/" + targetId + "/player")).andExpect(status().isNoContent());
        verify(userService).unlinkPlayerFromUser(targetId);
        PublicUserResponse user = new PublicUserResponse();
        user.setId(UUID.fromString(ID));
        mvc.perform(delete("/api/v1/users/" + user.getId() + "/player")
                .requestAttr(JwtAuthenticationFilter.USER_KEY, user))
                .andExpect(status().isNoContent());
        verify(userService).unlinkPlayerFromUser(user.getId());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCannotUseRemovedSelfServiceUnlinkRoute() throws Exception {
        mvc.perform(delete("/api/v1/users/me/player")).andExpect(status().is4xxClientError());
        verifyNoInteractions(userService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void ongoingEventAcceptsOmittedEndAndReturnsImages() throws Exception {
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 0, 0);
        when(eventService.save(eq(null), any(EventRequest.class))).thenReturn(new EventResponse(
                UUID.fromString(ID), "BG", "EN", null, null, null, null,
                "/files/events/event-lucid.png", "/files/events/badge-extended.png", start, null, true));
        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content("""
                {"titleBg":"BG","titleEn":"EN","startedAt":"2026-12-01T00:00:00","active":true,
                 "bannerImage":"/files/events/event-lucid.png","badgeImage":"/files/events/badge-extended.png"}
                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("bannerImage").value("/files/events/event-lucid.png"))
                .andExpect(jsonPath("badgeImage").value("/files/events/badge-extended.png"))
                .andExpect(jsonPath("endsAt").isEmpty());
        verify(eventService).save(null, new EventRequest("BG", "EN", null, null, null, null,
                "/files/events/event-lucid.png", "/files/events/badge-extended.png", start, null, true));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void oversizedEventImagesAndMissingStartFailBeforePersistence() throws Exception {
        String base = """
                {"titleBg":"BG","titleEn":"EN","startedAt":"2026-12-01T00:00:00","endsAt":null}
                """;
        for (String body : new String[]{base.replace("}", ",\"bannerImage\":\"" + "x".repeat(2049) + "\"}"),
                base.replace("}", ",\"badgeImage\":\"" + "x".repeat(256) + "\"}"),
                base.replace("\"2026-12-01T00:00:00\"", "null")}) {
            mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(eventService);
    }

    @Test
    void anonymousCannotToggleThumbnailOverride() throws Exception {
        mvc.perform(request(HttpMethod.PATCH, "/api/v1/demons/123/thumbnail")
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(demonService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanToggleThumbnailAndMissingToggleValueIsRejected() throws Exception {
        mvc.perform(request(HttpMethod.PATCH, "/api/v1/demons/123/thumbnail")
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}"))
                .andExpect(status().isOk());
        verify(demonService).setThumbnailOverrideEnabled(123L, true);
        mvc.perform(request(HttpMethod.PATCH, "/api/v1/demons/123/thumbnail")
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void malformedThumbnailUrlsAndEnablingWithoutUrlFailBeforePersistence() throws Exception {
        for (String body : new String[]{"{\"overrideThumbnail\":\"javascript:alert(1)\"}",
                "{\"overrideThumbnailEnabled\":true}"}) {
            mvc.perform(post("/api/v1/demons").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(demonService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void legacyFlagCannotBypassRawFootageValidationThroughEitherHttpCreationPath() throws Exception {
        String body = """
                {"playerId":"00000000-0000-0000-0000-000000000001",
                 "demonId":"00000000-0000-0000-0000-000000000001","progress":100,
                 "youtubeUrl":"https://youtube.com/watch?v=test","legacyImported":true}
                """;
        mvc.perform(post("/api/v1/records").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/records/admin").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(recordService);
    }

    @ParameterizedTest
    @MethodSource("adminWrites")
    @WithMockUser(roles = "USER")
    void domainWritesRequireAdmin(MockHttpServletRequestBuilder request) throws Exception {
        mvc.perform(request.contentType(MediaType.APPLICATION_JSON)).andExpect(status().isForbidden());
        verifyNoInteractions(badgeService, eventService, guidelinesService, recordService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void eventAndBadgeValidationRejectMalformedBodies() throws Exception {
        mvc.perform(post("/api/v1/events").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/badges").contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"bad code\",\"name\":\"Test\",\"color\":\"red\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(badgeService, eventService);
    }

    @Test
    @WithMockUser(roles = "USER")
    void changePasswordClearsCookiesAndRejectsShortPasswords() throws Exception {
        PublicUserResponse user = new PublicUserResponse();
        user.setId(UUID.fromString(ID));
        mvc.perform(post("/api/v1/auth/change-password").requestAttr(JwtAuthenticationFilter.USER_KEY, user)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"old-password\",\"newPassword\":\"new-password\"}"))
                .andExpect(status().isNoContent());
        verify(authenticationService).changePassword(eq(user.getId()), any());
        verify(cookieService).clearAuthenticationCookies(any());
        mvc.perform(post("/api/v1/auth/change-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"old-password\",\"newPassword\":\"short\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void passwordIsAcceptedAsInputButNeverSerialized() throws Exception {
        AdminUserResponse user = mapper.readValue("{\"password\":\"secret\"}", AdminUserResponse.class);
        assertEquals("secret", user.getPassword());
        assertFalse(mapper.readTree(mapper.writeValueAsString(user)).has("password"));
    }

    @TestConfiguration
    @EnableMethodSecurity
    static class SecurityConfig {
        @Bean
        SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
            return http.csrf(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(requests -> requests.anyRequest().permitAll()).build();
        }
    }
}
