package com.bgdl.bgdl.integration;

import com.bgdl.bgdl.enums.PlayerClaimStatus;
import com.bgdl.bgdl.enums.Provider;
import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.enums.Role;
import com.bgdl.bgdl.enums.gd.DemonDifficulty;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.user.UserNotFoundException;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.models.entity.PlayerClaimRequest;
import com.bgdl.bgdl.models.entity.RecordSubmission;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.repositories.PlayerClaimRequestRepository;
import com.bgdl.bgdl.repositories.DemonRepository;
import com.bgdl.bgdl.repositories.PlayerRepository;
import com.bgdl.bgdl.repositories.RecordSubmissionRepository;
import com.bgdl.bgdl.repositories.UserRepository;
import com.bgdl.bgdl.services.PlayerClaimService;
import com.bgdl.bgdl.services.UserService;
import com.bgdl.bgdl.services.LeaderboardService;
import com.bgdl.bgdl.services.impl.BadgeServiceImpl;
import com.bgdl.bgdl.services.impl.PlayerClaimServiceImpl;
import com.bgdl.bgdl.services.impl.PlayerServiceImpl;
import com.bgdl.bgdl.services.impl.UserServiceImpl;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.modelmapper.ModelMapper;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest(properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.datasource.url=jdbc:h2:mem:player-claims;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PlayerClaimServiceImpl.class, UserServiceImpl.class, PlayerServiceImpl.class, BadgeServiceImpl.class})
class PlayerClaimIntegrationTest {
    @Autowired
    private EntityManager entityManager;
    @Autowired
    private PlayerClaimService playerClaimService;
    @Autowired
    private UserService userService;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RecordSubmissionRepository recordSubmissionRepository;
    @Autowired
    private DemonRepository demonRepository;
    @Autowired
    private PlayerClaimRequestRepository claimRepository;

    @MockBean
    private PasswordEncoder passwordEncoder;
    @MockBean
    private ModelMapper modelMapper;
    @MockBean
    private LeaderboardService leaderboardService;

    @Test
    void currentClaimTracksOwnershipAndPendingRequestWithoutReturningHistory() {
        Player original = playerRepository.saveAndFlush(player("Original Player"));
        Player target = playerRepository.saveAndFlush(player("Target Player"));
        User requester = userRepository.saveAndFlush(user("current@example.com", Role.USER, original));
        User admin = userRepository.saveAndFlush(user("current-admin@example.com", Role.ADMIN, null));
        User other = userRepository.saveAndFlush(user("other-current@example.com", Role.USER, null));
        Player otherTarget = playerRepository.saveAndFlush(player("Other Target"));
        var otherPending = playerClaimService.requestClaim(other.getId(), otherTarget.getId());
        var otherCurrent = playerClaimService.getCurrent(other.getId());
        assertNull(otherCurrent.getPlayer());
        assertEquals(otherPending.getId(), otherCurrent.getPendingClaim().getId());

        var initial = playerClaimService.getCurrent(requester.getId());
        assertEquals(original.getId(), initial.getPlayer().getId());
        assertNull(initial.getPendingClaim());

        var rejected = playerClaimService.requestClaim(requester.getId(), target.getId());
        var pending = playerClaimService.getCurrent(requester.getId());
        assertEquals(original.getId(), pending.getPlayer().getId());
        assertEquals(rejected.getId(), pending.getPendingClaim().getId());
        assertEquals(target.getId(), pending.getPendingClaim().getPlayer().getId());
        playerClaimService.decide(rejected.getId(), admin.getId(), false);
        assertNull(playerClaimService.getCurrent(requester.getId()).getPendingClaim());

        var accepted = playerClaimService.requestClaim(requester.getId(), target.getId());
        playerClaimService.decide(accepted.getId(), admin.getId(), true);
        entityManager.flush();
        entityManager.clear();
        var current = playerClaimService.getCurrent(requester.getId());
        assertEquals(target.getId(), current.getPlayer().getId());
        assertEquals("Target Player", current.getPlayer().getName());
        assertNotNull(current.getPlayer().getCreatedAt());
        assertNotNull(current.getPlayer().getBadges());
        assertNotNull(current.getPlayer().getCompletedDemons());
        assertNull(current.getPendingClaim());

        userService.unlinkPlayerFromUser(requester.getId());
        var unlinked = playerClaimService.getCurrent(requester.getId());
        assertNull(unlinked.getPlayer());
        assertNull(unlinked.getPendingClaim());
    }

    @Test
    void currentClaimExcludesSoftDeletedPendingRequests() {
        User requester = userRepository.saveAndFlush(user("deleted-pending@example.com", Role.USER, null));
        Player target = playerRepository.saveAndFlush(player("Deleted Claim Target"));
        PlayerClaimRequest deleted = new PlayerClaimRequest();
        deleted.setRequester(requester);
        deleted.setPlayer(target);
        claimRepository.saveAndFlush(deleted);
        deleted.delete();
        claimRepository.saveAndFlush(deleted);
        entityManager.clear();

        var current = playerClaimService.getCurrent(requester.getId());

        assertNull(current.getPlayer());
        assertNull(current.getPendingClaim());
    }

    @Test
    void unlinkPersistsAndAllowsAnotherClaimWhilePreservingPlayerAndRecords() {
        Player previous = playerRepository.saveAndFlush(player("Previous Player"));
        Player target = playerRepository.saveAndFlush(player("New Target"));
        User requester = userRepository.saveAndFlush(user("unlink@example.com", Role.USER, previous));
        User admin = userRepository.saveAndFlush(user("unlink-admin@example.com", Role.ADMIN, null));
        var record = recordSubmissionRepository.saveAndFlush(record(previous, recordDemon(),
                RecordSubmissionStatus.ACCEPTED));
        assertFalse(userService.canRequestPlayerClaim(requester));

        userService.unlinkPlayerFromUser(requester.getId());
        entityManager.flush();
        entityManager.clear();

        User unlinked = userRepository.findById(requester.getId()).orElseThrow();
        assertNull(unlinked.getPlayer());
        assertTrue(userService.canRequestPlayerClaim(unlinked));
        assertFalse(userRepository.existsByPlayer_Id(previous.getId()));
        assertNull(playerRepository.findById(previous.getId()).orElseThrow().getDeletedAt());
        assertEquals(previous.getId(), recordSubmissionRepository.findById(record.getId()).orElseThrow()
                .getHolder().getId());
        userService.unlinkPlayerFromUser(requester.getId());

        var claim = playerClaimService.requestClaim(requester.getId(), target.getId());
        assertEquals(PlayerClaimStatus.PENDING, claim.getStatus());
        playerClaimService.decide(claim.getId(), admin.getId(), true);
        entityManager.flush();
        entityManager.clear();
        assertEquals(target.getId(), userRepository.findById(requester.getId()).orElseThrow().getPlayer().getId());
    }

    @Test
    void unlinkRejectsDeletedAndMissingAccountsAndKeepsDeletedAccountOwnership() {
        Player player = playerRepository.saveAndFlush(player("Retained Player"));
        User deleted = userRepository.saveAndFlush(user("deleted-unlink@example.com", Role.USER, player));
        deleted.delete();
        userRepository.saveAndFlush(deleted);
        entityManager.clear();

        assertThrows(UserNotFoundException.class, () -> userService.unlinkPlayerFromUser(deleted.getId()));
        assertThrows(UserNotFoundException.class, () -> userService.unlinkPlayerFromUser(UUID.randomUUID()));
        assertTrue(userRepository.existsByPlayer_Id(player.getId()));
    }

    @Test
    void acceptingClaimPersistsNewOwnerAndDetachesPreviousPlayer() {
        Player previousPlayer = playerRepository.saveAndFlush(player("Default Player"));
        Player claimedPlayer = playerRepository.saveAndFlush(player("Claimed Player"));
        User requester = userRepository.saveAndFlush(user("claimant@example.com", Role.USER, previousPlayer));
        User admin = userRepository.saveAndFlush(user("admin@example.com", Role.ADMIN, null));

        var request = playerClaimService.requestClaim(requester.getId(), claimedPlayer.getId());
        var result = playerClaimService.decide(request.getId(), admin.getId(), true);

        assertEquals(PlayerClaimStatus.ACCEPTED, result.getStatus());
        assertEquals(admin.getId(), result.getReviewedById());
        assertNotNull(result.getReviewedAt());
        assertEquals(claimedPlayer.getId(), userRepository.findById(requester.getId()).orElseThrow()
                .getPlayer().getId());
        assertFalse(userRepository.existsByPlayer_Id(previousPlayer.getId()));
        assertTrue(userRepository.existsByPlayer_Id(claimedPlayer.getId()));
        assertEquals(PlayerClaimStatus.ACCEPTED, claimRepository.findById(request.getId()).orElseThrow().getStatus());
    }

    @Test
    void rejectedClaimLeavesCurrentPlayerAttachedAndTargetUnowned() {
        Player currentPlayer = playerRepository.saveAndFlush(player("Current Player"));
        Player targetPlayer = playerRepository.saveAndFlush(player("Target Player"));
        User requester = userRepository.saveAndFlush(user("reject@example.com", Role.USER, currentPlayer));
        User admin = userRepository.saveAndFlush(user("reviewer@example.com", Role.ADMIN, null));

        var request = playerClaimService.requestClaim(requester.getId(), targetPlayer.getId());
        var result = playerClaimService.decide(request.getId(), admin.getId(), false);

        assertEquals(PlayerClaimStatus.REJECTED, result.getStatus());
        assertEquals(currentPlayer.getId(), userRepository.findById(requester.getId()).orElseThrow()
                .getPlayer().getId());
        assertTrue(userRepository.existsByPlayer_Id(currentPlayer.getId()));
        assertFalse(userRepository.existsByPlayer_Id(targetPlayer.getId()));
    }

    @Test
    void anyRecordSubmissionStatusMakesClaimIneligible() {
        Demon demon = recordDemon();
        for (RecordSubmissionStatus status : RecordSubmissionStatus.values()) {
            Player currentPlayer = playerRepository.saveAndFlush(player("Current " + status));
            Player targetPlayer = playerRepository.saveAndFlush(player("Target " + status));
            User requester = userRepository.saveAndFlush(user(status.name().toLowerCase() + "@example.com",
                    Role.USER, currentPlayer));
            recordSubmissionRepository.saveAndFlush(record(currentPlayer, demon, status));

            assertFalse(userService.canRequestPlayerClaim(requester));
            assertThrows(BadRequestException.class,
                    () -> playerClaimService.requestClaim(requester.getId(), targetPlayer.getId()));
        }
    }

    private Player player(String name) {
        Player player = new Player();
        player.setName(name);
        player.setPoints(0.0);
        return player;
    }

    private User user(String email, Role role, Player player) {
        User user = new User();
        user.setName("Test User");
        user.setEmail(email);
        user.setPassword("password");
        user.setRole(role);
        user.setProvider(Provider.LOCAL);
        user.setEnabled(true);
        user.setPlayer(player);
        return user;
    }

    private Demon recordDemon() {
        Demon demon = new Demon();
        demon.setLevelTitle("Integration Demon");
        demon.setLevelId(123L);
        demon.setCreatorName("Creator");
        demon.setCreatorId(456L);
        demon.setDescription("A test demon");
        demon.setLevelPassword("password");
        demon.setMusicName("Track");
        demon.setMusicId(789L);
        demon.setMusicCreatorName("Artist");
        demon.setMusicUrl("https://example.com/music");
        demon.setRequirement(100);
        demon.setPosition(1);
        demon.setPoints(323.0);
        demon.setDifficulty(DemonDifficulty.EXTREME);
        return demonRepository.saveAndFlush(demon);
    }

    private RecordSubmission record(Player player, Demon demon, RecordSubmissionStatus status) {
        RecordSubmission submission = new RecordSubmission();
        submission.setProgress(100);
        submission.setYoutubeUrl("https://youtube.com/watch?v=integration");
        submission.setRawFootageUrl("https://example.com/raw");
        submission.setDescription("Integration test record");
        submission.setStatus(status);
        submission.setHolder(player);
        submission.setDemon(demon);
        return submission;
    }
}
