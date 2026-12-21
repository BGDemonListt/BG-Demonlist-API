package com.bgdl.bgdl.services.impl.auth;

import com.bgdl.bgdl.config.FrontendConfig;
import com.bgdl.bgdl.exceptions.token.InvalidTokenException;
import com.bgdl.bgdl.models.dto.auth.OAuth2UserInfoDTO;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeRequestUrl;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeTokenRequest;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
@RequiredArgsConstructor
public class GoogleSignInClient {
    private static final List<String> SCOPES = List.of("email", "profile", "openid");

    private final FrontendConfig frontendConfig;
    private final WebClient userInfoClient;

    @Value("${spring.security.oauth2.resourceserver.opaquetoken.client-id}")
    private String clientId;

    @Value("${spring.security.oauth2.resourceserver.opaquetoken.client-secret}")
    private String clientSecret;

    public String getLoginUrl() {
        return new GoogleAuthorizationCodeRequestUrl(
                clientId, frontendConfig.getOauth2RedirectUrl(), SCOPES).build();
    }

    public OAuth2UserInfoDTO getUserInfo(String code) {
        String accessToken = exchangeCode(code);
        return userInfoClient.get()
                .uri("/oauth2/v3/userinfo")
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .bodyToMono(OAuth2UserInfoDTO.class)
                .block();
    }

    private String exchangeCode(String code) {
        try {
            return new GoogleAuthorizationCodeTokenRequest(
                    new NetHttpTransport(),
                    new GsonFactory(),
                    clientId,
                    clientSecret,
                    code,
                    frontendConfig.getOauth2RedirectUrl())
                    .execute()
                    .getAccessToken();
        } catch (IOException exception) {
            throw new InvalidTokenException();
        }
    }
}
