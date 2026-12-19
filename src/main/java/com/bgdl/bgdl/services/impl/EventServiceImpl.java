package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.common.NoSuchElementException;
import com.bgdl.bgdl.exceptions.demon.DemonNotFoundException;
import com.bgdl.bgdl.models.entity.CommunityEvent;
import com.bgdl.bgdl.models.request.EventRequest;
import com.bgdl.bgdl.models.response.EventResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.repositories.BadgeRepository;
import com.bgdl.bgdl.repositories.DemonRepository;
import com.bgdl.bgdl.repositories.EventRepository;
import com.bgdl.bgdl.services.EventService;
import com.bgdl.bgdl.utils.Pagination;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventServiceImpl implements EventService {
    private final EventRepository eventRepository;
    private final DemonRepository demonRepository;
    private final BadgeRepository badgeRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<EventResponse> getPage(Boolean active, String search, int page, int size) {
        String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        Specification<CommunityEvent> filters = (root, query, cb) -> cb.and(
                cb.isNull(root.get("deletedAt")),
                active == null ? cb.conjunction() : cb.equal(root.get("active"), active),
                cb.or(cb.like(cb.lower(root.get("titleBg")), pattern), cb.like(cb.lower(root.get("titleEn")), pattern)));
        return PageResponse.from(eventRepository.findAll(filters,
                Pagination.of(page, size, Sort.by("startedAt").descending().and(Sort.by("id")))), this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public EventResponse getPublic(UUID id) {
        CommunityEvent event = findEvent(id);
        if (!event.isActive()) {
            throw new NoSuchElementException("Event not found.");
        }
        return toResponse(event);
    }

    @Override
    @Transactional
    public EventResponse save(UUID id, EventRequest request) {
        if (request.startedAt() == null) {
            throw new BadRequestException("Event start date is required.");
        }
        if (request.endsAt() != null && !request.endsAt().isAfter(request.startedAt())) {
            throw new BadRequestException("Event end must be after its start.");
        }
        CommunityEvent event = id == null ? new CommunityEvent() : findEvent(id);
        event.setTitleBg(request.titleBg().trim());
        event.setTitleEn(request.titleEn().trim());
        event.setDescriptionBg(request.descriptionBg());
        event.setDescriptionEn(request.descriptionEn());
        event.setBannerImage(normalizeBlank(request.bannerImage()));
        event.setBadgeImage(normalizeBlank(request.badgeImage()));
        event.setStartedAt(request.startedAt());
        event.setEndsAt(request.endsAt());
        event.setActive(request.active());
        event.setDemon(request.demonId() == null ? null : demonRepository.findById(request.demonId())
                .filter(demon -> demon.getDeletedAt() == null).orElseThrow(DemonNotFoundException::new));
        event.setBadge(request.badgeId() == null ? null : badgeRepository.findByIdAndDeletedAtIsNull(request.badgeId())
                .orElseThrow(() -> new NoSuchElementException("Badge not found.")));
        return toResponse(eventRepository.save(event));
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        CommunityEvent event = findEvent(id);
        event.delete();
        eventRepository.save(event);
    }

    private CommunityEvent findEvent(UUID id) {
        return eventRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new NoSuchElementException("Event not found."));
    }

    private EventResponse toResponse(CommunityEvent event) {
        return new EventResponse(event.getId(), event.getTitleBg(), event.getTitleEn(), event.getDescriptionBg(),
                event.getDescriptionEn(), event.getDemon() == null || event.getDemon().getDeletedAt() != null
                ? null : event.getDemon().getId(), event.getBadge() == null || event.getBadge().getDeletedAt() != null
                ? null : event.getBadge().getId(), event.getBannerImage(), event.getBadgeImage(),
                event.getStartedAt(), event.getEndsAt(), event.isActive());
    }

    private String normalizeBlank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
