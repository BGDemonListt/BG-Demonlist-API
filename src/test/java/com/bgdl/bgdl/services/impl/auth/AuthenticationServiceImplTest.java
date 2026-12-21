package com.bgdl.bgdl.services.impl.auth;

import com.bgdl.bgdl.enums.Provider;
import com.bgdl.bgdl.enums.TokenType;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.email.EmailNotVerified;
import com.bgdl.bgdl.exceptions.token.ExpiredTokenException;
import com.bgdl.bgdl.exceptions.token.InvalidTokenException;
import com.bgdl.bgdl.exceptions.user.UserLoginException;
import com.bgdl.bgdl.models.dto.auth.AuthenticationSession;
import com.bgdl.bgdl.models.entity.Token;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.models.entity.VerificationToken;
import com.bgdl.bgdl.models.request.auth.AuthenticationRequest;
import com.bgdl.bgdl.models.request.auth.ChangePasswordRequest;
import com.bgdl.bgdl.models.response.PublicUserResponse;
import com.bgdl.bgdl.models.response.auth.AuthenticationResponse;
import com.bgdl.bgdl.repositories.UserRepository;
import com.bgdl.bgdl.repositories.VerificationTokenRepository;
import com.bgdl.bgdl.services.PlayerService;
import com.bgdl.bgdl.services.UserService;
import com.bgdl.bgdl.services.auth.JwtService;
import com.bgdl.bgdl.services.auth.TokenService;
import io.jsonwebtoken.JwtException;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceImplTest {
    @Test
    void changePasswordVerifiesCurrentPasswordAndRevokesSessions() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setPassword("old-hash");
        when(userRepository.findActiveByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("old-password", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("new-password")).thenReturn("new-hash");

        authenticationService.changePassword(user.getId(),
                new ChangePasswordRequest("old-password", "new-password"));

        assertEquals("new-hash", user.getPassword());
        verify(userRepository).save(user);
        verify(tokenService).revokeAllUserTokens(user);
    }

    @Test
    void changePasswordRejectsExternalAccountsWithoutEncodingOrRevoking() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setProvider(Provider.GOOGLE);
        when(userRepository.findActiveByIdForUpdate(user.getId())).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class,
                () -> authenticationService.changePassword(user.getId(),
                        new ChangePasswordRequest("old", "new-password")));
        verifyNoInteractions(passwordEncoder, tokenService);
        verify(userRepository, never()).save(any());
    }

    @Test
    void changePasswordRejectsWrongCurrentPassword() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setPassword("old-hash");
        when(userRepository.findActiveByIdForUpdate(user.getId())).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class,
                () -> authenticationService.changePassword(user.getId(),
                        new ChangePasswordRequest("incorrect", "new-password")));
        verify(passwordEncoder, never()).encode(any());
        verifyNoInteractions(tokenService);
        verify(userRepository, never()).save(any());
    }

    @Test
    void changePasswordRejectsPasswordsBeyondBcryptByteLimit() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setPassword("old-hash");
        when(userRepository.findActiveByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("old-password", "old-hash")).thenReturn(true);

        assertThrows(BadRequestException.class,
                () -> authenticationService.changePassword(user.getId(),
                        new ChangePasswordRequest("old-password", "\u00e9".repeat(40))));
        verify(passwordEncoder, never()).encode(any());
        verifyNoInteractions(tokenService);
    }

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PlayerService playerService;

    @Mock
    private UserService userService;

    @Mock
    private TokenService tokenService;

    @Mock
    private JwtService jwtService;

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private VerificationTokenRepository verificationTokenRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private RegistrationConfirmationEmail registrationConfirmationEmail;

    @InjectMocks
    private AuthenticationServiceImpl authenticationService;

    @Test
    void authenticateThrowsUserLoginExceptionWhenEmailDoesNotExist() {
        AuthenticationRequest request = AuthenticationRequest.builder()
                .email("missing@example.com")
                .password("secret")
                .build();

        assertThrows(UserLoginException.class, () -> authenticationService.authenticate(request));

        verify(userRepository).findActiveByEmailForUpdate(request.getEmail());
        verifyNoInteractions(authenticationManager, tokenService);
    }

    @Test
    void authenticateThrowsEmailNotVerifiedWhenAuthenticationManagerRejectsDisabledAccount() {
        AuthenticationRequest request = AuthenticationRequest.builder()
                .email("user@example.com")
                .password("secret")
                .build();
        User user = user("user@example.com");
        user.setEnabled(false);

        when(userRepository.findActiveByEmailForUpdate(request.getEmail()))
                .thenReturn(Optional.of(user));
        when(authenticationManager.authenticate(any())).thenThrow(new DisabledException("disabled"));

        assertThrows(EmailNotVerified.class, () -> authenticationService.authenticate(request));

        verify(tokenService, never()).revokeAllUserTokens(any());
        verify(tokenService, never()).generateAuthenticationSession(any());
    }

    @Test
    void authenticateRevokesExistingTokensAndReturnsFreshAuthResponse() {
        AuthenticationRequest request = AuthenticationRequest.builder()
                .email("user@example.com")
                .password("secret")
                .build();
        User user = user("user@example.com");
        AuthenticationSession response = AuthenticationSession.builder()
                .accessToken("access-token")
                .refreshToken("refresh-token")
                .build();

        when(userRepository.findActiveByEmailForUpdate(request.getEmail()))
                .thenReturn(Optional.of(user));
        when(authenticationManager.authenticate(any())).thenReturn(mock(Authentication.class));
        when(tokenService.generateAuthenticationSession(user)).thenReturn(response);

        AuthenticationSession result = authenticationService.authenticate(request);

        assertSame(response, result);
        verify(tokenService).revokeAllUserTokens(user);
        verify(tokenService).generateAuthenticationSession(user);
    }

    @Test
    void refreshTokenRejectsStoredAccessTokens() {
        String refreshToken = "not-a-refresh-token";
        User user = user("user@example.com");
        Token storedToken = token(refreshToken, TokenType.ACCESS, user);

        when(jwtService.extractUsername(refreshToken)).thenReturn(user.getEmail());
        when(userRepository.findActiveByEmailForUpdate(user.getEmail()))
                .thenReturn(Optional.of(user));
        when(tokenService.findByToken(refreshToken)).thenReturn(storedToken);

        assertThrows(InvalidTokenException.class, () -> authenticationService.refreshToken(refreshToken));

        verify(tokenService, never()).generateAuthenticationSession(any());
    }

    @Test
    void refreshTokenRevokesStoredRefreshTokenWhenJwtValidationFails() {
        String refreshToken = "refresh-token";
        User user = user("user@example.com");
        Token storedToken = token(refreshToken, TokenType.REFRESH, user);

        when(jwtService.extractUsername(refreshToken)).thenReturn(user.getEmail());
        when(userRepository.findActiveByEmailForUpdate(user.getEmail()))
                .thenReturn(Optional.of(user));
        when(tokenService.findByToken(refreshToken)).thenReturn(storedToken);
        when(jwtService.isTokenValid(refreshToken, user)).thenReturn(false);

        assertThrows(InvalidTokenException.class, () -> authenticationService.refreshToken(refreshToken));

        verify(tokenService).revokeToken(storedToken);
        verify(tokenService, never()).saveToken(any(), any(), any());
    }

    @Test
    void refreshTokenReturnsNewAccessTokenAndPersistsTokenPair() {
        String refreshToken = "refresh-token";
        User user = user("user@example.com");
        Token storedToken = token(refreshToken, TokenType.REFRESH, user);
        AuthenticationSession response = AuthenticationSession.builder()
                .accessToken("new-access-token")
                .refreshToken("new-refresh-token")
                .build();

        when(jwtService.extractUsername(refreshToken)).thenReturn(user.getEmail());
        when(userRepository.findActiveByEmailForUpdate(user.getEmail()))
                .thenReturn(Optional.of(user));
        when(tokenService.findByToken(refreshToken)).thenReturn(storedToken);
        when(jwtService.isTokenValid(refreshToken, user)).thenReturn(true);
        when(tokenService.generateAuthenticationSession(user)).thenReturn(response);

        AuthenticationSession result = authenticationService.refreshToken(refreshToken);

        assertEquals("new-access-token", result.getAccessToken());
        assertEquals("new-refresh-token", result.getRefreshToken());
        verify(tokenService).revokeAllUserTokens(user);
        verify(tokenService).generateAuthenticationSession(user);
    }

    @Test
    void meRejectsStoredAccessTokenForDeletedUser() {
        String jwtToken = "access-token";
        User user = user("deleted@example.com");
        user.delete();
        Token storedToken = token(jwtToken, TokenType.ACCESS, user);
        when(tokenService.findByToken(jwtToken)).thenReturn(storedToken);

        assertThrows(InvalidTokenException.class, () -> authenticationService.me(jwtToken));

        verifyNoInteractions(jwtService, userService);
    }

    @Test
    void meRevokesAllUserTokensWhenAccessTokenCannotBeValidated() {
        String jwtToken = "access-token";
        User user = user("user@example.com");
        Token accessToken = token(jwtToken, TokenType.ACCESS, user);

        when(tokenService.findByToken(jwtToken)).thenReturn(accessToken);
        when(jwtService.isTokenValid(jwtToken, user)).thenThrow(new JwtException("invalid"));

        assertThrows(InvalidTokenException.class, () -> authenticationService.me(jwtToken));

        verify(tokenService).revokeAllUserTokens(user);
        verify(tokenService, never()).findByUser(any());
    }

    @Test
    void meReturnsCurrentUserWithoutReissuingTokens() {
        String jwtToken = "access-token";
        User user = user("user@example.com");
        Token accessToken = token(jwtToken, TokenType.ACCESS, user);
        PublicUserResponse publicUserResponse = PublicUserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .build();

        when(tokenService.findByToken(jwtToken)).thenReturn(accessToken);
        when(jwtService.isTokenValid(jwtToken, user)).thenReturn(true);
        when(userService.toPublicUserResponse(user)).thenReturn(publicUserResponse);

        AuthenticationResponse response = authenticationService.me(jwtToken);

        assertSame(publicUserResponse, response.getUser());
        verify(tokenService, never()).findByUser(any());
        verify(tokenService, never()).saveToken(any(), any(), any());
    }

    @Test
    void resetPasswordVerifiesTheMailboxAndRevokesSessionsForAnUnverifiedAccount() {
        String resetToken = "reset-token";
        User user = user("user@example.com");
        user.setPassword("old-password");
        VerificationToken verificationToken = verificationToken(resetToken, user, new Date(System.currentTimeMillis() + 60_000L));

        when(verificationTokenRepository.findUserIdByToken(resetToken)).thenReturn(Optional.of(user.getId()));
        when(verificationTokenRepository.findByToken(resetToken)).thenReturn(verificationToken);
        when(userRepository.findActiveByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("new-password")).thenReturn("encoded-password");

        authenticationService.resetPassword(resetToken, "new-password");

        assertEquals("encoded-password", user.getPassword());
        assertEquals(true, user.isEmailVerified());
        verify(tokenService).revokeAllUserTokens(user);
        verify(userRepository).save(user);
        verify(verificationTokenRepository).delete(verificationToken);
    }

    @Test
    void confirmRegistrationEnablesUserCreatesPlayerAndDeletesVerificationToken() {
        String confirmationToken = "confirm-token";
        User user = user("user@example.com");
        user.setEnabled(false);
        VerificationToken verificationToken =
                verificationToken(confirmationToken, user, new Date(System.currentTimeMillis() + 60_000L));
        User savedUser = user("user@example.com");
        savedUser.setId(user.getId());
        savedUser.setEnabled(true);

        when(verificationTokenRepository.findUserIdByToken(confirmationToken)).thenReturn(Optional.of(user.getId()));
        when(verificationTokenRepository.findByToken(confirmationToken)).thenReturn(verificationToken);
        when(userRepository.findActiveByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(savedUser);

        authenticationService.confirmRegistration(confirmationToken);

        assertEquals(true, user.isEnabled());
        verify(userRepository).save(user);
        verify(playerService).createPlayer(savedUser);
        verify(verificationTokenRepository).delete(verificationToken);
    }

    @Test
    void verificationTokensCannotChangeDeletedAccounts() {
        String token = "deleted-user-token";
        User user = user("deleted@example.com");
        user.delete();
        when(verificationTokenRepository.findUserIdByToken(token)).thenReturn(Optional.of(user.getId()));

        assertThrows(InvalidTokenException.class,
                () -> authenticationService.resetPassword(token, "new-password"));
        assertThrows(ExpiredTokenException.class,
                () -> authenticationService.confirmRegistration(token));

        verify(userRepository, never()).save(any());
        verifyNoInteractions(passwordEncoder, playerService);
    }

    @Test
    void confirmRegistrationRejectsExpiredVerificationToken() {
        String confirmationToken = "expired-token";
        User user = user("user@example.com");
        user.setEnabled(false);
        VerificationToken verificationToken =
                verificationToken(confirmationToken, user, new Date(System.currentTimeMillis() - 60_000L));

        when(verificationTokenRepository.findUserIdByToken(confirmationToken)).thenReturn(Optional.of(user.getId()));
        when(userRepository.findActiveByIdForUpdate(user.getId())).thenReturn(Optional.of(user));
        when(verificationTokenRepository.findByToken(confirmationToken)).thenReturn(verificationToken);

        assertThrows(ExpiredTokenException.class, () -> authenticationService.confirmRegistration(confirmationToken));

        verify(userRepository, never()).save(any());
        verifyNoInteractions(playerService);
        verify(verificationTokenRepository, never()).delete(any());
    }

    private User user(String email) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setName("BGDL User");
        user.setProvider(Provider.LOCAL);
        user.setEnabled(true);
        return user;
    }

    private Token token(String value, TokenType tokenType, User user) {
        Token token = new Token();
        token.setToken(value);
        token.setTokenType(tokenType);
        token.setUser(user);
        return token;
    }

    private VerificationToken verificationToken(String tokenValue, User user, Date expiryDate) {
        VerificationToken verificationToken = new VerificationToken();
        verificationToken.setToken(tokenValue);
        verificationToken.setUser(user);
        verificationToken.setExpiryDate(expiryDate);
        verificationToken.setCreatedAt(LocalDateTime.now().minusDays(1));
        return verificationToken;
    }
}
