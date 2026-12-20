package com.bgdl.bgdl.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration
public class DiscordBotSecurityConfiguration {
    public static final String BASE_PATH = "/api/v1/internal/discord";

    @Bean
    @Order(1)
    public SecurityFilterChain discordBotSecurityFilterChain(
            HttpSecurity http, @Value("${BGDL_DISCORD_BOT_TOKEN:}") String token) throws Exception {
        if (!token.isEmpty() && !token.matches("[\\x21-\\x7e]{32,256}")) {
            throw new IllegalArgumentException("BGDL_DISCORD_BOT_TOKEN must contain 32 to 256 printable ASCII characters");
        }
        byte[] expected = ("Bearer " + token).getBytes(StandardCharsets.UTF_8);
        return http.securityMatcher(BASE_PATH, BASE_PATH + "/**")
                .csrf(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(config -> config.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(config -> config.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(config -> config.anyRequest().access((authentication, context) -> {
                    String header = context.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                    return new AuthorizationDecision(!token.isEmpty() && header != null
                            && MessageDigest.isEqual(expected, header.getBytes(StandardCharsets.UTF_8)));
                }))
                .build();
    }
}
