package com.bgdl.bgdl.integration;

import com.bgdl.bgdl.enums.BadgeRule;
import com.bgdl.bgdl.enums.BulgarianRegion;
import com.bgdl.bgdl.enums.DemonSort;
import com.bgdl.bgdl.enums.PlayerClaimStatus;
import com.bgdl.bgdl.enums.Provider;
import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.enums.Role;
import com.bgdl.bgdl.enums.TagMatch;
import com.bgdl.bgdl.enums.gd.DemonDifficulty;
import com.bgdl.bgdl.enums.gd.Length;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.common.NoSuchElementException;
import com.bgdl.bgdl.models.entity.Badge;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.models.entity.RecordSubmission;
import com.bgdl.bgdl.models.entity.SkillsetTag;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.models.request.BadgeRequest;
import com.bgdl.bgdl.models.request.DemonRequest;
import com.bgdl.bgdl.models.request.EventRequest;
import com.bgdl.bgdl.models.request.RecordSubmissionRequest;
import com.bgdl.bgdl.models.response.BadgeResponse;
import com.bgdl.bgdl.models.response.PlayerSummaryResponse;
import com.bgdl.bgdl.repositories.BadgeRepository;
import com.bgdl.bgdl.repositories.DemonRepository;
import com.bgdl.bgdl.repositories.MapPackRepository;
import com.bgdl.bgdl.repositories.PlayerRepository;
import com.bgdl.bgdl.repositories.RecordOrderRepository;
import com.bgdl.bgdl.repositories.RecordSubmissionRepository;
import com.bgdl.bgdl.repositories.SkillsetTagRepository;
import com.bgdl.bgdl.repositories.UserRepository;
import com.bgdl.bgdl.services.BadgeService;
import com.bgdl.bgdl.services.DemonService;
import com.bgdl.bgdl.services.EventService;
import com.bgdl.bgdl.services.LeaderboardService;
import com.bgdl.bgdl.services.PlayerClaimService;
import com.bgdl.bgdl.services.PlayerService;
import com.bgdl.bgdl.services.RecordSubmissionService;
import com.bgdl.bgdl.services.StatsService;
import com.bgdl.bgdl.services.UserService;
import com.bgdl.bgdl.services.impl.BadgeServiceImpl;
import com.bgdl.bgdl.services.impl.DemonServiceImpl;
import com.bgdl.bgdl.services.impl.EventServiceImpl;
import com.bgdl.bgdl.services.impl.LeaderboardDatabaseLock;
import com.bgdl.bgdl.services.impl.PlayerClaimServiceImpl;
import com.bgdl.bgdl.services.impl.PlayerServiceImpl;
import com.bgdl.bgdl.services.impl.RecordSubmissionServiceImpl;
import com.bgdl.bgdl.services.impl.StatsServiceImpl;
import com.bgdl.bgdl.services.impl.UserServiceImpl;
import com.bgdl.bgdl.utils.ResponseMapper;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({DemonServiceImpl.class, PlayerServiceImpl.class, RecordSubmissionServiceImpl.class,
        RecordOrderRepository.class,
        UserServiceImpl.class, PlayerClaimServiceImpl.class, BadgeServiceImpl.class, EventServiceImpl.class,
        StatsServiceImpl.class, BackendGapContract.MappingConfig.class})
@Transactional
abstract class BackendGapContract {
    @Autowired private DemonService demons;
    @Autowired private PlayerService players;
    @Autowired private RecordSubmissionService records;
    @Autowired private PlayerClaimService claims;
    @Autowired private UserService users;
    @Autowired private BadgeService badges;
    @Autowired private EventService events;
    @Autowired private StatsService stats;
    @Autowired private DemonRepository demonRepository;
    @Autowired private PlayerRepository playerRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private RecordSubmissionRepository recordRepository;
    @Autowired private BadgeRepository badgeRepository;
    @Autowired private SkillsetTagRepository tagRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;
    @MockBean private LeaderboardService leaderboard;
    @MockBean private LeaderboardDatabaseLock databaseLock;
    @MockBean private MapPackRepository mapPackRepository;

    @Test
    void catalogFiltersAndMetadataSupportPublicCardsWithoutExternalLookups() {
        SkillsetTag wave = tagRepository.saveAndFlush(SkillsetTag.builder().name("Wave").build());
        SkillsetTag timing = tagRepository.saveAndFlush(SkillsetTag.builder().name("Timing").build());
        Demon first = demon(90001, 1);
        first.getSkillsetTags().addAll(List.of(wave, timing));
        Demon second = demon(90002, 51);
        second.getSkillsetTags().add(wave);
        demon(90003, 151);
        entityManager.flush();
        entityManager.clear();

        assertEquals(2, demons.getAllDemons("Contract", Set.of(wave.getId(), timing.getId()), 1, 20,
                null, null, DemonSort.POSITION, TagMatch.ANY).getTotalElements());
        var all = demons.getAllDemons("", Set.of(wave.getId(), timing.getId()), 1, 20,
                null, null, DemonSort.POSITION, TagMatch.ALL);
        assertEquals(List.of(90001L), all.getContent().stream().map(item -> item.getLevelId()).toList());
        assertEquals(2, all.getContent().getFirst().getSkillsetTags().size());
        assertEquals(90002L, demons.getAllDemons("", null, 1, 20,
                51, 150, DemonSort.POSITION, TagMatch.ANY).getContent().getFirst().getLevelId());
        assertEquals(90003L, demons.getAllDemons("", null, 1, 1,
                null, null, DemonSort.NEWEST, TagMatch.ANY).getContent().getFirst().getLevelId());
        assertEquals(1, demons.getOptions(151, null).size());
        assertThrows(BadRequestException.class, () -> demons.getOptions(151, 50));
        assertThrows(BadRequestException.class, () -> demons.getAllDemons("", null, 1, 101,
                null, null, DemonSort.POSITION, TagMatch.ANY));
    }

    @Test
    void demonCreateAndUpdateRoundTripOptionalMetadata() {
        DemonRequest request = demonRequest(91001L);
        request.setLength(Length.XL);
        request.setDurationLabel("2m:43s");
        request.setGameVersion(21);
        var created = demons.createDemon(request);
        assertEquals(Length.XL, created.getLength());
        entityManager.flush();
        entityManager.clear();
        var loaded = demons.getDemonByLevelId(91001L);
        assertEquals("2m:43s", loaded.getDurationLabel());
        assertEquals(21, loaded.getGameVersion());
        request.setDurationLabel("2m:44s");
        assertEquals("2m:44s", demons.update(91001L, request).getDurationLabel());
    }

    @Test
    void demonPasswordCanBeUnknownSetAndClearedAcrossPersistence() {
        DemonRequest request = demonRequest(91201L);
        request.setLevelPassword(null);
        assertNull(demons.createDemon(request).getLevelPassword());
        entityManager.flush();
        entityManager.clear();
        assertNull(demons.getDemonByLevelId(91201L).getLevelPassword());

        request.setLevelPassword("123456");
        assertEquals("123456", demons.update(91201L, request).getLevelPassword());
        entityManager.flush();
        entityManager.clear();
        assertEquals("123456", demons.getDemonByLevelId(91201L).getLevelPassword());

        request.setLevelPassword(null);
        demons.update(91201L, request);
        entityManager.flush();
        entityManager.clear();
        assertNull(demons.getDemonByLevelId(91201L).getLevelPassword());
    }

    @Test
    void emptyDescriptionOfficialSongAndUnknownMusicRoundTripWithoutInventedValues() {
        DemonRequest request = demonRequest(91301L);
        request.setDescription("");
        request.setMusicId(0L);
        request.setMusicUrl(null);
        demons.createDemon(request);
        entityManager.flush();
        entityManager.clear();

        var loaded = demons.getDemonByLevelId(91301L);
        assertEquals("", loaded.getDescription());
        assertEquals(0L, loaded.getMusicId());
        assertNull(loaded.getMusicUrl());

        request.setMusicId(123L);
        request.setMusicUrl("https://example.com/song");
        demons.update(91301L, request);
        entityManager.flush();
        entityManager.clear();
        loaded = demons.getDemonByLevelId(91301L);
        assertEquals(123L, loaded.getMusicId());
        assertEquals("https://example.com/song", loaded.getMusicUrl());

        request.setMusicId(null);
        request.setMusicUrl(null);
        demons.update(91301L, request);
        entityManager.flush();
        entityManager.clear();
        loaded = demons.getDemonByLevelId(91301L);
        assertEquals("", loaded.getDescription());
        assertNull(loaded.getMusicId());
        assertNull(loaded.getMusicUrl());
    }

    @Test
    void thumbnailOverridePersistsAcrossReadsAndToggleRetainsConfiguredUrl() {
        DemonRequest request = demonRequest(91501L);
        request.setOverrideThumbnail("https://example.com/level-thumbnail.png");
        request.setOverrideThumbnailEnabled(true);
        demons.createDemon(request);
        entityManager.flush();
        entityManager.clear();

        var detail = demons.getDemonByLevelId(91501L);
        assertEquals("https://example.com/level-thumbnail.png", detail.getOverrideThumbnail());
        assertTrue(detail.isOverrideThumbnailEnabled());
        var summary = demons.getAllDemons("", null, 1, 20, null, null, DemonSort.POSITION, TagMatch.ANY)
                .getContent().getFirst();
        assertEquals(detail.getOverrideThumbnail(), summary.getOverrideThumbnail());
        assertTrue(summary.isOverrideThumbnailEnabled());

        demons.setThumbnailOverrideEnabled(91501L, false);
        entityManager.flush();
        entityManager.clear();
        detail = demons.getDemonByLevelId(91501L);
        assertFalse(detail.isOverrideThumbnailEnabled());
        assertEquals("https://example.com/level-thumbnail.png", detail.getOverrideThumbnail());
        request.setOverrideThumbnail(null);
        request.setOverrideThumbnailEnabled(false);
        demons.update(91501L, request);
        entityManager.flush();
        assertNull(demons.getDemonByLevelId(91501L).getOverrideThumbnail());
        assertThrows(BadRequestException.class, () -> demons.setThumbnailOverrideEnabled(91501L, true));
    }

    @Test
    void publicRecordsHidePrivateDataAndCountOnlyActiveFullVictors() {
        Demon demon = demon(92001, 1);
        Player partial = player("Partial", 0, null);
        Player victor = player("First Victor", 323, 1);
        victor.setRegion(BulgarianRegion.VARNA);
        Player later = player("Later Victor", 0, null);
        record(partial, demon, 95, RecordSubmissionStatus.ACCEPTED, 1);
        RecordSubmission first = record(victor, demon, 100, RecordSubmissionStatus.ACCEPTED, 2);
        record(later, demon, 100, RecordSubmissionStatus.ACCEPTED, 3);
        record(player("Pending", 0, null), demon, 100, RecordSubmissionStatus.PENDING, 0);
        RecordSubmission deleted = record(player("Deleted record", 0, null), demon, 100,
                RecordSubmissionStatus.ACCEPTED, 0);
        deleted.delete();
        Player deletedHolder = player("Deleted holder", 0, null);
        record(deletedHolder, demon, 100, RecordSubmissionStatus.ACCEPTED, 0);
        deletedHolder.delete();
        entityManager.flush();
        entityManager.clear();

        var result = records.getPublicRecords(92001, 1, 2);
        assertEquals(3, result.records().getTotalElements());
        assertEquals(2, result.records().getContent().size());
        assertEquals(2, result.totalVictors());
        assertEquals(victor.getId(), result.firstVictor().getId());
        assertEquals("VARNA", result.firstVictor().getRegion().getCode());
        assertEquals(first.getId(), result.records().getContent().get(1).id());
        assertNotNull(result.records().getContent().getFirst().createdAt());
        assertEquals(1, recordRepository.countFirstVictors(victor.getId()));
        assertEquals(0, recordRepository.countFirstVictors(partial.getId()));

        RecordSubmission managedFirst = recordRepository.findById(first.getId()).orElseThrow();
        managedFirst.setStatus(RecordSubmissionStatus.REJECTED);
        entityManager.flush();
        assertEquals(later.getId(), records.getPublicRecords(92001, 1, 20).firstVictor().getId());
        assertEquals(0, recordRepository.countFirstVictors(victor.getId()));
        assertEquals(1, recordRepository.countFirstVictors(later.getId()));
    }

    @Test
    void legacyRecordsWithoutRawFootageRemainReadableAndModeratable() {
        Demon demon = demon(92401, 1);
        Player holder = player("Legacy Victor", 0, null);
        RecordSubmission legacy = record(holder, demon, 100, RecordSubmissionStatus.ACCEPTED, 1);
        legacy.setLegacyImported(true);
        legacy.setRawFootageUrl(null);
        entityManager.flush();
        entityManager.clear();

        assertTrue(recordRepository.findById(legacy.getId()).orElseThrow().isLegacyImported());
        assertNull(records.getPage(null, "Legacy Victor", 1, 20).getContent().getFirst().getRawFootageUrl());
        assertEquals(1, records.getPublicRecords(92401, 1, 20).totalVictors());

        RecordSubmissionRequest decision = new RecordSubmissionRequest();
        decision.setId(legacy.getId());
        decision.setStatus(RecordSubmissionStatus.REJECTED);
        records.update(decision);
        entityManager.flush();
        assertEquals(0, records.getPublicRecords(92401, 1, 20).totalVictors());
    }

    @Test
    void timestampTiesUseUuidForExactlyOneFirstVictor() {
        Demon demon = demon(92501, 1);
        Player first = player("Tie Alpha", 0, null);
        Player second = player("Tie Beta", 0, null);
        RecordSubmission a = record(first, demon, 100, RecordSubmissionStatus.ACCEPTED, 1);
        RecordSubmission b = record(second, demon, 100, RecordSubmissionStatus.ACCEPTED, 1);
        boolean aWins = a.getId().toString().compareTo(b.getId().toString()) < 0;
        assertEquals(aWins ? first.getId() : second.getId(), records.getPublicRecords(92501, 1, 20).firstVictor().getId());
        assertEquals(1, recordRepository.countFirstVictors(first.getId())
                + recordRepository.countFirstVictors(second.getId()));
    }

    @Test
    void submissionsUseCurrentOwnershipAndAllowNullOrBlankNotes() {
        Player own = player("Own Player", 0, null);
        Player target = player("Spoofed Player", 0, null);
        User user = user("own@example.com", own);
        Demon firstDemon = demon(93001, 1);
        RecordSubmissionRequest request = new RecordSubmissionRequest();
        request.setPlayerId(target.getId());
        request.setDemonId(firstDemon.getId());
        request.setYoutubeUrl("https://youtube.com/watch?v=test");
        request.setRawFootageUrl("https://example.com/private-raw");
        request.setProgress(100);
        request.setStatus(RecordSubmissionStatus.ACCEPTED);
        var result = records.createForUser(user.getId(), request);
        entityManager.flush();
        assertEquals(own.getId(), result.getHolder().getId());
        assertEquals(RecordSubmissionStatus.PENDING, result.getStatus());
        assertNull(result.getDescription());
        request.setDemonId(demon(93002, 2).getId());
        request.setDescription("");
        records.createForUser(user.getId(), request);
        entityManager.flush();
        assertEquals(2, records.getOwn(user.getId(), 1, 20).getTotalElements());
        assertThrows(BadRequestException.class, () -> records.getOwn(user("no-player@example.com", null).getId(), 1, 20));
    }

    @Test
    void ownRecordsAndAdminFiltersAreBoundedAndIsolated() {
        Player own = player("Owner Filter", 0, null);
        User user = user("filter@example.com", own);
        Player other = player("Other Filter", 0, null);
        Demon demon = demon(94001, 1);
        var pending = record(own, demon, 100, RecordSubmissionStatus.PENDING, 1);
        var rejected = record(own, demon(94002, 2), 100, RecordSubmissionStatus.REJECTED, 2);
        record(own, demon(94003, 3), 100, RecordSubmissionStatus.ACCEPTED, 3);
        record(other, demon, 100, RecordSubmissionStatus.PENDING, 4);
        record(own, demon(94004, 4), 100, RecordSubmissionStatus.PENDING, 5).delete();
        entityManager.flush();
        assertEquals(3, records.getOwn(user.getId(), 1, 1).getTotalElements());
        assertEquals(rejected.getId(), records.getOwn(user.getId(), 2, 1).getContent().getFirst().getId());
        var admin = records.getPage(RecordSubmissionStatus.PENDING, "owner filter", 1, 1);
        assertEquals(1, admin.getTotalElements());
        assertEquals(pending.getId(), admin.getContent().getFirst().getId());
        assertNotNull(admin.getContent().getFirst().getCreatedAt());
        assertThrows(BadRequestException.class, () -> records.getPage(null, "", 0, 20));
    }

    @Test
    void claimableLookupIncludesZeroPointPlayersButExcludesOwnedAndDeleted() {
        Player available = player("Lookup Available", 0, null);
        Player owned = player("Lookup Owned", 0, null);
        user("lookup@example.com", owned);
        player("Lookup Deleted", 0, null).delete();
        entityManager.flush();
        var result = players.lookup("lookup", true, 1, 20);
        assertEquals(1, result.getTotalElements());
        assertEquals(available.getId(), result.getContent().getFirst().id());
        assertFalse(result.getContent().getFirst().owned());
        var admin = players.lookup("lookup", false, 1, 20);
        assertEquals(2, admin.getTotalElements());
        assertTrue(admin.getContent().stream().anyMatch(item -> item.id().equals(owned.getId()) && item.owned()));
    }

    @Test
    void ownClaimsAreScopedToRequesterAndSupportStatusFiltering() {
        User first = user("claim-first@example.com", player("First Requester", 0, null));
        User second = user("claim-second@example.com", player("Second Requester", 0, null));
        Player target = player("Claim Target", 0, null);
        var firstClaim = claims.requestClaim(first.getId(), target.getId());
        claims.requestClaim(second.getId(), target.getId());
        assertEquals(List.of(firstClaim.getId()), claims.getPage(PlayerClaimStatus.PENDING, "", first.getId(), 1, 20)
                .getContent().stream().map(item -> item.getId()).toList());
        assertEquals(0, claims.getPage(PlayerClaimStatus.REJECTED, "", first.getId(), 1, 20).getTotalElements());
        assertEquals(2, claims.getPage(null, "claim target", null, 1, 1).getTotalElements());
    }

    @Test
    void playerDetailsAndUserRegionExposeEnrichedData() {
        Player player = player("Profile Player", 323, 1);
        player.setRegion(BulgarianRegion.SOFIA);
        User user = user("profile@example.com", player);
        Demon completed = demon(95001, 1);
        player.setHardestDemon(completed);
        player.getCompletedDemons().add(completed);
        record(player, completed, 100, RecordSubmissionStatus.ACCEPTED, 1);
        entityManager.flush();
        entityManager.clear();
        var details = players.getPlayerDetails(player.getId());
        assertNotNull(details.getCreatedAt());
        assertEquals(1, details.getFirstVictorsCount());
        assertEquals(95001L, details.getHardestDemon().getLevelId());
        assertEquals("Creator", details.getCompletedDemons().getFirst().getCreator());
        assertEquals("SOFIA", users.toPublicUserResponse(userRepository.findById(user.getId()).orElseThrow())
                .getRegion().getCode());
        assertEquals(1, users.getPage("profile@example.com", Role.USER, true, 1, 20).getTotalElements());
    }

    @Test
    void migratedDatabasePersistsAndFiltersSuperAdminRoles() {
        User user = user("railway-super-admin@example.com", null);
        jdbc.update("UPDATE users SET role = 'SUPER_ADMIN' WHERE id = ?", user.getId());
        entityManager.clear();

        var page = users.getPage(user.getEmail(), Role.SUPER_ADMIN, true, 1, 20);
        assertEquals(1, page.getTotalElements());
        User promoted = userRepository.findById(user.getId()).orElseThrow();
        assertEquals(Role.SUPER_ADMIN, promoted.getRole());

        jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", user.getId());
        entityManager.clear();
        assertEquals(Role.ADMIN, userRepository.findById(user.getId()).orElseThrow().getRole());
    }

    @Test
    void sofiaCityPersistsAndAppearsInRegionResponses() {
        Player player = player("Sofia City Player", 0, null);
        player.setRegion(BulgarianRegion.SOFIA_CITY);
        entityManager.flush();
        entityManager.clear();

        var details = players.getPlayerDetails(player.getId());
        assertEquals("SOFIA_CITY", details.getRegion().getCode());
        assertEquals("Sofia City", details.getRegion().getName());
        assertEquals("/regions/flags/sofia.png", details.getRegion().getFlagPath());
        assertEquals(28, players.getAvailableRegions().size());
    }

    @Test
    void eventsValidateDatesHideDraftsAndPreserveSoftDelete() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 14, 12, 0);
        long publishedBefore = events.getPage(true, "", 1, 20).getTotalElements();
        long totalBefore = events.getPage(null, "", 1, 20).getTotalElements();
        var published = events.save(null, event("Published", start, start.plusDays(7), true));
        var draft = events.save(null, event("Draft", start, start.plusDays(7), false));
        assertEquals(publishedBefore + 1, events.getPage(true, "", 1, 20).getTotalElements());
        assertEquals(totalBefore + 2, events.getPage(null, "", 1, 1).getTotalElements());
        assertEquals(published.id(), events.getPublic(published.id()).id());
        assertThrows(NoSuchElementException.class, () -> events.getPublic(draft.id()));
        assertThrows(BadRequestException.class, () -> events.save(null, event("Invalid", start, start, true)));
        events.save(draft.id(), event("Now Published", start, start.plusDays(1), true));
        assertEquals(publishedBefore + 2, events.getPage(true, "", 1, 20).getTotalElements());
        events.delete(published.id());
        assertEquals(totalBefore + 1, events.getPage(null, "", 1, 20).getTotalElements());
        assertThrows(NoSuchElementException.class, () -> events.getPublic(published.id()));
    }

    @Test
    void ongoingEventImagesAndOptionalEndSurvivePersistenceAndReplacement() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 1, 0, 0);
        var saved = events.save(null, new EventRequest("BG", "EN", null, null, null, null,
                " /files/events/event-lucid.png ", " /files/events/badge-extended.png ", start, null, true));
        entityManager.flush();
        entityManager.clear();

        var read = events.getPublic(saved.id());
        assertNull(read.endsAt());
        assertEquals("/files/events/event-lucid.png", read.bannerImage());
        assertEquals("/files/events/badge-extended.png", read.badgeImage());
        events.save(saved.id(), event("Dated", start, start.plusDays(1), true));
        entityManager.flush();
        entityManager.clear();
        var replaced = events.getPublic(saved.id());
        assertEquals(start.plusDays(1), replaced.endsAt());
        assertNull(replaced.bannerImage());
        assertNull(replaced.badgeImage());
    }

    @Test
    void badgesSupportManualAwardsAndAutomaticRevocationFromCurrentData() {
        Badge manual = badgeRepository.findById(badges.save(null,
                new BadgeRequest("HELPER", "Helper", "Community helper", null, "#339988")).id()).orElseThrow();
        assertThrows(BadRequestException.class, () -> badges.save(null,
                new BadgeRequest("HELPER", "Duplicate", null, null, null)));
        Badge top = automaticBadge("TOP_DEMON", BadgeRule.TOP_DEMON);
        automaticBadge("TOP_PLAYER", BadgeRule.TOP_PLAYER);
        automaticBadge("TEN_MAIN_LIST", BadgeRule.TEN_MAIN_LIST);
        Player player = player("Badge Victor", 1000, 1);
        List<RecordSubmission> completions = new ArrayList<>();
        for (int position = 1; position <= 10; position++) {
            completions.add(record(player, demon(96000 + position, position), 100,
                    RecordSubmissionStatus.ACCEPTED, position));
        }
        badges.award(player.getId(), manual.getId());
        badges.award(player.getId(), manual.getId());
        entityManager.flush();
        PlayerSummaryResponse summary = ResponseMapper.playerSummary(player);
        badges.enrich(List.of(summary));
        assertEquals(List.of("HELPER", "TEN_MAIN_LIST", "TOP_DEMON", "TOP_PLAYER"),
                summary.getBadges().stream().map(BadgeResponse::code).toList());
        assertThrows(BadRequestException.class, () -> badges.award(player.getId(), top.getId()));
        completions.getFirst().setStatus(RecordSubmissionStatus.REJECTED);
        player.setRank(2);
        badges.revoke(player.getId(), manual.getId());
        entityManager.flush();
        badges.enrich(List.of(summary));
        assertTrue(summary.getBadges().isEmpty());
        badges.award(player.getId(), manual.getId());
        badges.delete(manual.getId());
        entityManager.flush();
        badges.enrich(List.of(summary));
        assertTrue(summary.getBadges().isEmpty());
    }

    @Test
    void statsExcludeDeletedEntitiesAndNonAcceptedRecords() {
        var before = stats.getStats();
        Player active = player("Stats Active", 323, 1);
        Player deleted = player("Stats Deleted", 200, 2);
        Demon demon = demon(97001, 1);
        record(active, demon, 100, RecordSubmissionStatus.ACCEPTED, 1);
        record(deleted, demon, 100, RecordSubmissionStatus.ACCEPTED, 2);
        record(active, demon(97002, 2), 100, RecordSubmissionStatus.PENDING, 3);
        deleted.delete();
        demon(97003, 3).delete();
        entityManager.flush();
        var after = stats.getStats();
        assertEquals(before.totalPlayers() + 1, after.totalPlayers());
        assertEquals(before.totalDemons() + 2, after.totalDemons());
        assertEquals(before.totalAcceptedRecords() + 1, after.totalAcceptedRecords());
        assertEquals(before.totalPoints() + 323, after.totalPoints());
    }

    protected Player player(String name, double points, Integer rank) {
        return playerRepository.saveAndFlush(Player.builder().name(name).points(points).rank(rank).build());
    }

    private User user(String email, Player player) {
        return userRepository.saveAndFlush(User.builder().name("Contract User").email(email).player(player)
                .provider(Provider.LOCAL).role(Role.USER).enabled(true).build());
    }

    protected Demon demon(long levelId, int position) {
        Demon demon = new Demon();
        DemonRequest request = demonRequest(levelId);
        demon.setLevelId(levelId);
        demon.setLevelTitle(request.getLevelTitle());
        demon.setCreatorId(1L);
        demon.setCreatorName("Creator");
        demon.setDescription("Test demon");
        demon.setLevelPassword("copyable");
        demon.setMusicId(1L);
        demon.setMusicName("Song");
        demon.setMusicCreatorName("Artist");
        demon.setMusicUrl("https://example.com/song");
        demon.setDifficulty(DemonDifficulty.EXTREME);
        demon.setRequirement(100);
        demon.setPosition(position);
        demon.setPoints(323.0);
        return demonRepository.saveAndFlush(demon);
    }

    private DemonRequest demonRequest(long levelId) {
        DemonRequest request = new DemonRequest();
        request.setLevelId(levelId);
        request.setLevelTitle("Contract Demon " + levelId);
        request.setCreatorName("Creator");
        request.setCreatorId(1L);
        request.setDescription("Test demon");
        request.setLevelPassword("copyable");
        request.setMusicName("Song");
        request.setMusicId(1L);
        request.setMusicCreatorName("Artist");
        request.setMusicUrl("https://example.com/song");
        request.setRequirement(100);
        request.setPosition(1);
        request.setDifficulty(DemonDifficulty.EXTREME);
        return request;
    }

    protected RecordSubmission record(
            Player player, Demon demon, int progress, RecordSubmissionStatus status, int day) {
        RecordSubmission record = RecordSubmission.builder().holder(player).demon(demon).progress(progress).status(status)
                .youtubeUrl("https://youtube.com/watch?v=test").rawFootageUrl("https://example.com/private-raw").build();
        RecordSubmission saved = recordRepository.saveAndFlush(record);
        jdbc.update("UPDATE record_submissions SET created_at = ? WHERE id = ?",
                Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 0, 0).plusDays(day)), saved.getId());
        entityManager.refresh(saved);
        return saved;
    }

    private EventRequest event(String title, LocalDateTime start, LocalDateTime end, boolean active) {
        return new EventRequest(title, title, null, null, null, null, null, null, start, end, active);
    }

    private Badge automaticBadge(String code, BadgeRule rule) {
        return badgeRepository.findByCodeAndDeletedAtIsNull(code).orElseGet(() -> {
            Badge badge = new Badge();
            badge.setCode(code);
            badge.setName(code);
            badge.setRule(rule);
            return badgeRepository.saveAndFlush(badge);
        });
    }

    @TestConfiguration
    static class MappingConfig {
        @Bean
        ModelMapper modelMapper() {
            return new ModelMapper();
        }

        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder();
        }
    }
}
