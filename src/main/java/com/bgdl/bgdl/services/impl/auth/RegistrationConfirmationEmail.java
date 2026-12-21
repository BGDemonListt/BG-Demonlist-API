package com.bgdl.bgdl.services.impl.auth;

import com.bgdl.bgdl.exceptions.email.ConfirmationEmailUnavailableException;
import com.bgdl.bgdl.models.entity.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
@Slf4j
public class RegistrationConfirmationEmail {
    private final JavaMailSender mailSender;
    private final String senderAddress;
    private final String apiBaseUrl;

    public RegistrationConfirmationEmail(JavaMailSender mailSender,
            @Value("${spring.mail.username}") String senderAddress,
            @Value("${server.backend.baseUrl}") String backendUrl) {
        this.mailSender = mailSender;
        this.senderAddress = senderAddress;
        String baseUrl = backendUrl.replaceFirst("/+$", "");
        this.apiBaseUrl = baseUrl.endsWith("/api/v1") ? baseUrl : baseUrl + "/api/v1";
    }

    public void send(User user, String token) {
        String confirmationUrl = UriComponentsBuilder.fromUriString(apiBaseUrl)
                .path("/auth/registrationConfirm")
                .queryParam("token", token)
                .toUriString();

        SimpleMailMessage email = new SimpleMailMessage();
        email.setFrom(senderAddress);
        email.setTo(user.getEmail());
        email.setSubject("BGDL Registration Confirmation");
        email.setText("Dear " + user.getName() + ",\n\n"
                + "Thank you for registering with BGDL! Confirm your email using this link:\n"
                + confirmationUrl + "\n\n"
                + "If you did not create an account with us, please ignore this email.\n\n"
                + "The BGDL team");

        try {
            mailSender.send(email);
        } catch (MailException exception) {
            log.error("Registration confirmation email failed ({})",
                    exception.getClass().getSimpleName());
            throw new ConfirmationEmailUnavailableException();
        }
    }
}
