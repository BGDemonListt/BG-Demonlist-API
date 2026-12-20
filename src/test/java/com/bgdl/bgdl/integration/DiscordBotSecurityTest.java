package com.bgdl.bgdl.integration;

import com.bgdl.bgdl.config.DiscordBotSecurityConfiguration;
import com.bgdl.bgdl.config.FrontendConfig;
import com.bgdl.bgdl.config.SecurityConfiguration;
import com.bgdl.bgdl.controllers.DiscordBotController;
import com.bgdl.bgdl.security.filter.JwtAuthenticationFilter;
import com.bgdl.bgdl.services.ExceptionService;
import com.bgdl.bgdl.services.impl.DiscordBotService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = DiscordBotController.class,
        properties = "BGDL_DISCORD_BOT_TOKEN=test-only-discord-bot-secret-0123456789",
        excludeFilters = @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = {SecurityConfiguration.class, JwtAuthenticationFilter.class}))
@Import(DiscordBotSecurityConfiguration.class)
class DiscordBotSecurityTest {
    private static final String PATH = "/api/v1/internal/discord";
    private static final String TOKEN = "Bearer test-only-discord-bot-secret-0123456789";

    @Autowired private MockMvc mvc;
    @MockitoBean private DiscordBotService service;
    @MockitoBean private ExceptionService exceptionService;
    @MockitoBean private FrontendConfig frontendConfig;

    @Test
    void onlyTheServiceTokenCanAccessDiscordLinkData() throws Exception {
        mvc.perform(get(PATH + "/players").cookie(new Cookie("BGDL_ACCESS_TOKEN", "user-session")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get(PATH + "/players").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);

        mvc.perform(get(PATH + "/players").header(HttpHeaders.AUTHORIZATION, TOKEN))
                .andExpect(status().isOk());
        verify(service).listPlayers("");
    }

    @Test
    void malformedIdsAndInvalidRewardRulesAreRejectedBeforeWriting() throws Exception {
        mvc.perform(get(PATH + "/players/0000").header(HttpHeaders.AUTHORIZATION, TOKEN))
                .andExpect(status().isBadRequest());
        mvc.perform(put(PATH + "/guilds/123456789012345671/rules/123456789012345672")
                        .header(HttpHeaders.AUTHORIZATION, TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"minPoints\":-1}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
