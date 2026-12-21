package com.bgdl.bgdl.config.schedulers;

import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.repositories.TokenRepository;
import com.bgdl.bgdl.repositories.UserRepository;
import com.bgdl.bgdl.repositories.VerificationTokenRepository;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@EnableScheduling
@RequiredArgsConstructor
public class UserCleanupScheduler {
    private final UserRepository userRepository;
    private final TokenRepository tokenRepository;
    private final VerificationTokenRepository verificationTokenRepository;

    @Scheduled(cron = "0 0 0 * * *")
    @Transactional
    public void deleteUnconfirmedUsers() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(24);
        List<UUID> candidateIds = userRepository.findUnconfirmedUserIdsCreatedBefore(cutoff);
        Date now = new Date();
        for (UUID id : candidateIds) {
            User user = userRepository.findActiveByIdForUpdate(id).orElse(null);
            if (user != null && !user.isEnabled()
                    && !verificationTokenRepository.existsByUserAndExpiryDateAfter(user, now)) {
                verificationTokenRepository.deleteAllByUser(user);
                tokenRepository.deleteAllByUser(user);
                userRepository.delete(user);
            }
        }
    }
}
