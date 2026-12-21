package com.bgdl.bgdl.services.impl.auth;

import com.bgdl.bgdl.config.DiscordOAuth2Properties;
import com.bgdl.bgdl.config.FrontendConfig;
import com.bgdl.bgdl.enums.Provider;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.email.EmailNotVerified;
import com.bgdl.bgdl.exceptions.token.InvalidTokenException;
import com.bgdl.bgdl.exceptions.user.InvalidDiscordAuthorizationException;
import com.bgdl.bgdl.models.dto.auth.AuthenticationSession;
import com.bgdl.bgdl.models.dto.auth.DiscordTokenResponse;
import com.bgdl.bgdl.models.dto.auth.DiscordUserInfoDTO;
import com.bgdl.bgdl.models.dto.auth.OAuth2UserInfoDTO;
import com.bgdl.bgdl.models.entity.DiscordProfile;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.models.response.PublicUserResponse;
import com.bgdl.bgdl.services.PlayerService;
import com.bgdl.bgdl.services.UserService;
import com.bgdl.bgdl.services.auth.DiscordLinkStateService;
import com.bgdl.bgdl.services.auth.OAuth2AuthenticationService;
import com.bgdl.bgdl.services.auth.TokenService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Handles third-party OAuth flows used by the application.
 */
@Service
@RequiredArgsConstructor
public class OAuth2AuthenticationServiceImpl implements OAuth2AuthenticationService {
    private static final String DISCORD_CDN_BASE_URL = "https://cdn.discordapp.com";
    private static final List<String> DISCORD_SCOPES = List.of("identify");

    private final FrontendConfig frontendConfig;
    private final GoogleSignInClient googleSignInClient;
    private final UserService userService;
    private final PlayerService playerService;
    private final TokenService tokenService;
    private final DiscordOAuth2Properties discordOAuth2Properties;
    private final DiscordLinkStateService discordLinkStateService;
    private final TransactionTemplate transactionTemplate;

    @Override
    public String getOAuthGoogleLoginUrl() {
        return googleSignInClient.getLoginUrl();
    }

    @Override
    public AuthenticationSession processOAuthGoogleLogin(String code) {
        OAuth2UserInfoDTO profile = googleSignInClient.getUserInfo(code);
        if (profile == null || !profile.isEmailVerified()
                || !StringUtils.hasText(profile.getEmail())) {
            throw new EmailNotVerified();
        }
        // Account lookup is by email, so Google must still be authoritative for that mailbox.
        if (!profile.getEmail().toLowerCase(Locale.ROOT).endsWith("@gmail.com")
                && !StringUtils.hasText(profile.getHostedDomain())) {
            throw new BadRequestException(
                    "Google sign-in requires a Gmail or Google Workspace address.");
        }
        profile.setProvider(Provider.GOOGLE);

        return transactionTemplate.execute(status -> {
            User user = userService.processOAuthUser(profile);
            if (!user.isEmailVerified()) {
                // Discard sign-in credentials and account links established before mailbox proof.
                user.setPassword(null);
                user.setDiscord(null);
                user.setProvider(Provider.GOOGLE);
                user.setEmailVerified(true);
                tokenService.clearVerificationTokensByUser(user);
            }
            if (!user.isEnabled()) {
                userService.enableUser(user);
            }
            playerService.createPlayer(user);
            tokenService.revokeAllUserTokens(user);
            return tokenService.generateAuthenticationSession(user);
        });
    }

    @Override
    public String getDiscordLinkUrl(UUID userId) {
        return UriComponentsBuilder
                .fromUriString(discordOAuth2Properties.getAuthorizationUri())
                .queryParam("response_type", "code")
                .queryParam("client_id", discordOAuth2Properties.getClientId())
                .queryParam("scope", String.join(" ", DISCORD_SCOPES))
                .queryParam("redirect_uri", frontendConfig.getDiscordLinkRedirectUrl())
                .queryParam("state", discordLinkStateService.generateState(userId))
                .build(true)
                .toUriString();
    }

    @Override
    public PublicUserResponse linkDiscordAccount(UUID userId, String code, String state) {
        discordLinkStateService.validateState(state, userId);

        String discordAccessToken = authorizeWithDiscord(code);
        DiscordUserInfoDTO discordUserInfo = getDiscordUserInfo(discordAccessToken);
        DiscordProfile discordProfile = buildDiscordProfile(discordUserInfo);

        return userService.linkDiscordAccount(userId, discordProfile);
    }

    @Override
    public PublicUserResponse unlinkDiscordAccount(UUID userId) {
        return userService.unlinkDiscordAccount(userId);
    }

    private String authorizeWithDiscord(String code) {
        MultiValueMap<String, String> requestBody = new LinkedMultiValueMap<>();
        requestBody.add("client_id", discordOAuth2Properties.getClientId());
        requestBody.add("client_secret", discordOAuth2Properties.getClientSecret());
        requestBody.add("grant_type", "authorization_code");
        requestBody.add("code", code);
        requestBody.add("redirect_uri", frontendConfig.getDiscordLinkRedirectUrl());

        try {
            DiscordTokenResponse response = WebClient.builder()
                    .build()
                    .post()
                    .uri(discordOAuth2Properties.getTokenUri())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(BodyInserters.fromFormData(requestBody))
                    .retrieve()
                    .bodyToMono(DiscordTokenResponse.class)
                    .block();

            if (response == null || response.getAccessToken() == null || response.getAccessToken().isBlank()) {
                throw new InvalidDiscordAuthorizationException();
            }

            return response.getAccessToken();
        } catch (WebClientResponseException exception) {
            throw new InvalidDiscordAuthorizationException();
        }
    }

    private DiscordUserInfoDTO getDiscordUserInfo(String accessToken) {
        try {
            DiscordUserInfoDTO response = WebClient.builder()
                    .baseUrl(discordOAuth2Properties.getApiBaseUri())
                    .build()
                    .get()
                    .uri(discordOAuth2Properties.getUserInfoPath())
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .bodyToMono(DiscordUserInfoDTO.class)
                    .block();

            if (response == null || response.getId() == null || response.getUsername() == null) {
                throw new InvalidDiscordAuthorizationException();
            }

            return response;
        } catch (WebClientResponseException exception) {
            throw new InvalidDiscordAuthorizationException();
        }
    }

    private DiscordProfile buildDiscordProfile(DiscordUserInfoDTO discordUserInfo) {
        return DiscordProfile.builder()
                .id(discordUserInfo.getId())
                .username(discordUserInfo.getUsername())
                .avatarUrl(buildDiscordAvatarUrl(discordUserInfo.getId(), discordUserInfo.getAvatar()))
                .linkedAt(LocalDateTime.now())
                .build();
    }

    private String buildDiscordAvatarUrl(String userId, String avatarHash) {
        if (avatarHash == null || avatarHash.isBlank()) {
            long parsedUserId = Long.parseUnsignedLong(userId);
            long avatarIndex = (parsedUserId >>> 22) % 6;
            return String.format("%s/embed/avatars/%d.png", DISCORD_CDN_BASE_URL, avatarIndex);
        }

        StringBuilder avatarUrl = new StringBuilder(
                String.format("%s/avatars/%s/%s.webp?size=256", DISCORD_CDN_BASE_URL, userId, avatarHash)
        );

        if (avatarHash.startsWith("a_")) {
            avatarUrl.append("&animated=true");
        }

        return avatarUrl.toString();
    }
}
