package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.common.NoSuchElementException;
import com.bgdl.bgdl.exceptions.recordSubmissions.RecordSubmissionCreateException;
import com.bgdl.bgdl.exceptions.recordSubmissions.RecordSubmissionsNotFoundException;
import com.bgdl.bgdl.exceptions.user.UserNotFoundException;
import com.bgdl.bgdl.models.dto.DemonBaseDTO;
import com.bgdl.bgdl.models.entity.Demon;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.models.entity.RecordSubmission;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.models.request.RecordSubmissionRequest;
import com.bgdl.bgdl.models.response.DemonRecordsResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.PlayerSummaryResponse;
import com.bgdl.bgdl.models.response.PublicRecordResponse;
import com.bgdl.bgdl.models.response.RecordSubmissionResponse;
import com.bgdl.bgdl.repositories.RecordSubmissionRepository;
import com.bgdl.bgdl.repositories.UserRepository;
import com.bgdl.bgdl.services.BadgeService;
import com.bgdl.bgdl.services.DemonService;
import com.bgdl.bgdl.services.LeaderboardService;
import com.bgdl.bgdl.services.PlayerService;
import com.bgdl.bgdl.services.RecordSubmissionService;
import com.bgdl.bgdl.utils.Pagination;
import com.bgdl.bgdl.utils.ResponseMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RecordSubmissionServiceImpl extends BaseService<RecordSubmission, UUID> implements RecordSubmissionService {
    private final RecordSubmissionRepository recordSubmissionRepository;
    private final DemonService demonService;
    private final PlayerService playerService;
    private final LeaderboardService leaderboardService;
    private final EntityManager entityManager;
    private final UserRepository userRepository;
    private final BadgeService badgeService;

    @Override
    @Transactional(readOnly = true)
    public DemonRecordsResponse getPublicRecords(long levelId, int page, int size) {
        UUID demonId = demonService.getDemonByLevelId(levelId).getId();
        var pageable = Pagination.of(page, size, Sort.by("createdAt").and(Sort.by("id")));
        Specification<RecordSubmission> accepted = (root, query, cb) -> cb.and(
                cb.equal(root.get("demon").get("id"), demonId),
                cb.equal(root.get("status"), RecordSubmissionStatus.ACCEPTED),
                cb.isNull(root.get("deletedAt")), cb.isNull(root.get("holder").get("deletedAt")),
                cb.isNull(root.get("demon").get("deletedAt")));
        var records = recordSubmissionRepository.findAll(accepted, pageable);
        Specification<RecordSubmission> completed = accepted.and((root, query, cb) ->
                cb.equal(root.get("progress"), 100));
        var first = recordSubmissionRepository.findAll(completed,
                Pagination.of(1, 1, pageable.getSort())).stream().findFirst();
        PageResponse<PublicRecordResponse> response = PageResponse.from(records, record -> new PublicRecordResponse(
                record.getId(), record.getProgress(), record.getYoutubeUrl(), record.getCreatedAt(),
                ResponseMapper.playerSummary(record.getHolder())));
        PlayerSummaryResponse firstVictor = first.map(record -> ResponseMapper.playerSummary(record.getHolder()))
                .orElse(null);
        List<PlayerSummaryResponse> holders = new ArrayList<>(response.getContent().stream()
                .map(PublicRecordResponse::holder).toList());
        if (firstVictor != null) {
            holders.add(firstVictor);
        }
        badgeService.enrich(holders);
        return new DemonRecordsResponse(response, recordSubmissionRepository.countVictors(demonId), firstVictor);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RecordSubmissionResponse> getOwn(UUID userId, int page, int size) {
        User user = userRepository.findById(userId).filter(current -> current.getDeletedAt() == null)
                .orElseThrow(UserNotFoundException::new);
        if (user.getPlayer() == null) {
            throw new BadRequestException("The account has no linked player.");
        }
        Specification<RecordSubmission> own = (root, query, cb) -> cb.and(
                cb.isNull(root.get("deletedAt")), cb.equal(root.get("holder").get("id"), user.getPlayer().getId()));
        return PageResponse.from(recordSubmissionRepository.findAll(own,
                Pagination.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id")))), this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RecordSubmissionResponse> getPage(RecordSubmissionStatus status, String search,
            int page, int size) {
        String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        Specification<RecordSubmission> filters = (root, query, cb) -> cb.and(
                cb.isNull(root.get("deletedAt")),
                status == null ? cb.conjunction() : cb.equal(root.get("status"), status),
                cb.or(cb.like(cb.lower(root.get("holder").get("name")), pattern),
                        cb.like(cb.lower(root.get("demon").get("levelTitle")), pattern)));
        return PageResponse.from(recordSubmissionRepository.findAll(filters,
                Pagination.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id")))), this::toResponse);
    }

    @Override
    @Transactional
    public RecordSubmissionResponse createForUser(UUID userId, RecordSubmissionRequest request) {
        User user = userRepository.findActiveByIdForUpdate(userId).orElseThrow(UserNotFoundException::new);
        if (user.getPlayer() == null) {
            playerService.createPlayer(user);
        } else if (user.getPlayer().getDeletedAt() != null) {
            throw new BadRequestException("The account has no active linked player.");
        }
        request.setPlayerId(user.getPlayer().getId());
        return createWithStatus(request, RecordSubmissionStatus.PENDING);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecordSubmissionResponse> getAll() {
        return recordSubmissionRepository.findAllByDeletedAtIsNull()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public RecordSubmissionResponse create(RecordSubmissionRequest request) {
        return createWithStatus(request, RecordSubmissionStatus.PENDING);
    }

    @Override
    @Transactional
    public RecordSubmissionResponse createAccepted(RecordSubmissionRequest request) {
        return createWithStatus(request, RecordSubmissionStatus.ACCEPTED);
    }

    private RecordSubmissionResponse createWithStatus(RecordSubmissionRequest request, RecordSubmissionStatus status) {
        Player player = playerService.getById(request.getPlayerId());
        entityManager.lock(player, LockModeType.PESSIMISTIC_WRITE);
        boolean isDuplicate = recordSubmissionRepository.findByDeletedAtIsNullAndHolderIdAndDemonId(
                request.getPlayerId(),
                request.getDemonId()
        ).isPresent();

        if (isDuplicate) {
            throw new RecordSubmissionCreateException(true);
        }

        Demon demon = demonService.getById(request.getDemonId());

        RecordSubmission recordSubmission = new RecordSubmission();
        recordSubmission.setProgress(request.getProgress());
        recordSubmission.setYoutubeUrl(request.getYoutubeUrl());
        recordSubmission.setRawFootageUrl(request.getRawFootageUrl());
        recordSubmission.setDescription(request.getDescription());
        recordSubmission.setStatus(status);
        recordSubmission.setDemon(demon);
        recordSubmission.setHolder(player);

        RecordSubmission savedRecordSubmission = recordSubmissionRepository.save(recordSubmission);
        if (status == RecordSubmissionStatus.ACCEPTED) {
            leaderboardService.requestRebuild(Set.of(), Set.of(player.getId()));
        }
        return toResponse(savedRecordSubmission);
    }

    @Override
    @Transactional
    public RecordSubmissionResponse update(RecordSubmissionRequest request) {
        RecordSubmission submission = recordSubmissionRepository.findByIdForUpdate(request.getId())
                .filter(record -> record.getDeletedAt() == null)
                .orElseThrow(this::notFoundException);
        RecordSubmissionStatus previousStatus = submission.getStatus();
        RecordSubmissionStatus nextStatus = request.getStatus();

        if (nextStatus != null) {
            submission.setStatus(nextStatus);
        }

        RecordSubmission savedSubmission = recordSubmissionRepository.save(submission);

        if (previousStatus == RecordSubmissionStatus.ACCEPTED ^ savedSubmission.getStatus() == RecordSubmissionStatus.ACCEPTED) {
            leaderboardService.requestRebuild(Set.of(), Set.of(savedSubmission.getHolder().getId()));
        }

        return toResponse(savedSubmission);
    }

    @Override
    @Transactional
    public void delete(UUID id) {
        RecordSubmission submission = recordSubmissionRepository.findByIdForUpdate(id)
                .orElseThrow(this::notFoundException);
        if (submission.getDeletedAt() != null) {
            entityManager.lock(submission.getHolder(), LockModeType.PESSIMISTIC_WRITE);
            if (recordSubmissionRepository.findByDeletedAtIsNullAndHolderIdAndDemonId(
                    submission.getHolder().getId(), submission.getDemon().getId()).isPresent()) {
                throw new RecordSubmissionCreateException(true);
            }
        }
        boolean affectsLeaderboard = submission.getStatus() == RecordSubmissionStatus.ACCEPTED;

        super.delete(id);

        if (affectsLeaderboard) {
            leaderboardService.requestRebuild(Set.of(), Set.of(submission.getHolder().getId()));
        }
    }

    @Override
    protected JpaRepository<RecordSubmission, UUID> getRepository() {
        return recordSubmissionRepository;
    }

    @Override
    protected NoSuchElementException notFoundException() {
        return new RecordSubmissionsNotFoundException();
    }

    private RecordSubmissionResponse toResponse(RecordSubmission submission) {
        RecordSubmissionResponse response = new RecordSubmissionResponse();
        response.setId(submission.getId());
        response.setCreatedAt(submission.getCreatedAt());
        response.setProgress(submission.getProgress());
        response.setYoutubeUrl(submission.getYoutubeUrl());
        response.setRawFootageUrl(submission.getRawFootageUrl());
        response.setDescription(submission.getDescription());
        response.setStatus(submission.getStatus());
        response.setHolder(ResponseMapper.playerSummary(submission.getHolder()));
        response.setDemon(toDemonBase(submission.getDemon()));
        return response;
    }

    private DemonBaseDTO toDemonBase(Demon demon) {
        DemonBaseDTO response = new DemonBaseDTO();
        response.setId(demon.getId());
        response.setLevelTitle(demon.getLevelTitle());
        response.setLevelId(demon.getLevelId());
        return response;
    }
}
