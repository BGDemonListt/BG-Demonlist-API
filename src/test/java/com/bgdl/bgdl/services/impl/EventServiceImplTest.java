package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.common.NoSuchElementException;
import com.bgdl.bgdl.exceptions.demon.DemonNotFoundException;
import com.bgdl.bgdl.models.entity.Badge;
import com.bgdl.bgdl.models.entity.CommunityEvent;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.request.EventRequest;
import com.bgdl.bgdl.repositories.BadgeRepository;
import com.bgdl.bgdl.repositories.DemonRepository;
import com.bgdl.bgdl.repositories.EventRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceImplTest {
    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 1, 0, 0);

    @Mock private EventRepository eventRepository;
    @Mock private DemonRepository demonRepository;
    @Mock private BadgeRepository badgeRepository;
    @InjectMocks private EventServiceImpl service;

    @Test
    void createsOngoingEventAndNormalizesImagesInResponseAndStorage() {
        when(eventRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.save(null, request(START, null, " /files/events/banner.png ", " badge.png "));

        assertNull(response.endsAt());
        assertEquals(START, response.startedAt());
        assertEquals("/files/events/banner.png", response.bannerImage());
        assertEquals("badge.png", response.badgeImage());
        verify(eventRepository).save(argThat(event ->
                event.getEndsAt() == null && "/files/events/banner.png".equals(event.getBannerImage())
                        && "badge.png".equals(event.getBadgeImage())));
    }

    @Test
    void replacementClearsImagesAndCanSwitchBetweenOngoingAndDated() {
        CommunityEvent event = new CommunityEvent();
        event.setId(UUID.randomUUID());
        event.setBannerImage("old.png");
        event.setBadgeImage("old-badge.png");
        when(eventRepository.findByIdAndDeletedAtIsNull(event.getId())).thenReturn(Optional.of(event));
        when(eventRepository.save(event)).thenReturn(event);

        var dated = service.save(event.getId(), request(START, START.plusDays(1), "  ", null));
        assertEquals(START.plusDays(1), dated.endsAt());
        assertNull(dated.bannerImage());
        assertNull(dated.badgeImage());
        assertNull(event.getBannerImage());
        assertNull(event.getBadgeImage());

        assertNull(service.save(event.getId(), request(START, null, null, "\t")).endsAt());
    }

    @Test
    void rejectsMissingStartAndNonIncreasingEndDatesBeforeSaving() {
        assertThrows(BadRequestException.class, () -> service.save(null, request(null, null, null, null)));
        assertThrows(BadRequestException.class, () -> service.save(null, request(null, START, null, null)));
        assertThrows(BadRequestException.class, () -> service.save(null, request(START, START, null, null)));
        assertThrows(BadRequestException.class,
                () -> service.save(null, request(START, START.minusSeconds(1), null, null)));
        verify(eventRepository, never()).save(any());
    }

    @Test
    void publicReadReturnsImagesAndNullEndWhileHidingDeletedReferences() {
        CommunityEvent event = new CommunityEvent();
        event.setId(UUID.randomUUID());
        event.setActive(true);
        event.setBannerImage("banner.png");
        event.setBadgeImage("badge.png");
        Demon demon = new Demon();
        demon.delete();
        event.setDemon(demon);
        Badge badge = new Badge();
        badge.delete();
        event.setBadge(badge);
        when(eventRepository.findByIdAndDeletedAtIsNull(event.getId())).thenReturn(Optional.of(event));

        var response = service.getPublic(event.getId());

        assertEquals("banner.png", response.bannerImage());
        assertEquals("badge.png", response.badgeImage());
        assertNull(response.endsAt());
        assertNull(response.demonId());
        assertNull(response.badgeId());
    }

    @Test
    void ongoingEventsStillRequireActiveLinkedEntities() {
        UUID reference = UUID.randomUUID();
        Demon deleted = new Demon();
        deleted.delete();
        when(demonRepository.findById(reference)).thenReturn(Optional.of(deleted));
        assertThrows(DemonNotFoundException.class, () -> service.save(null,
                new EventRequest("BG", "EN", null, null, reference, null, null, null, START, null, true)));
        when(badgeRepository.findByIdAndDeletedAtIsNull(reference)).thenReturn(Optional.empty());
        assertThrows(NoSuchElementException.class, () -> service.save(null,
                new EventRequest("BG", "EN", null, null, null, reference, null, null, START, null, true)));
        verify(eventRepository, never()).save(any());
    }

    private EventRequest request(LocalDateTime start, LocalDateTime end, String banner, String badge) {
        return new EventRequest("BG", "EN", null, null, null, null, banner, badge, start, end, true);
    }
}
