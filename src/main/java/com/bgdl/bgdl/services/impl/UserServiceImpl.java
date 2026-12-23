package com.bgdl.bgdl.services.impl;

import com.bgdl.bgdl.enums.BulgarianRegion;
import com.bgdl.bgdl.enums.Provider;
import com.bgdl.bgdl.enums.Role;
import com.bgdl.bgdl.exceptions.common.AccessDeniedException;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.exceptions.player.PlayerNotFoundException;
import com.bgdl.bgdl.exceptions.user.DiscordAccountAlreadyLinkedException;
import com.bgdl.bgdl.exceptions.user.UserCreateException;
import com.bgdl.bgdl.exceptions.user.UserNotFoundException;
import com.bgdl.bgdl.exceptions.user.UserOAuth2DisabledException;
import com.bgdl.bgdl.exceptions.user.UserValidationException;
import com.bgdl.bgdl.models.dto.auth.OAuth2UserInfoDTO;
import com.bgdl.bgdl.models.entity.DiscordProfile;
import com.bgdl.bgdl.models.entity.Player;
import com.bgdl.bgdl.models.entity.User;
import com.bgdl.bgdl.models.request.ProfileUpdateRequest;
import com.bgdl.bgdl.models.request.auth.RegisterRequest;
import com.bgdl.bgdl.models.response.AdminUserResponse;
import com.bgdl.bgdl.models.response.PageResponse;
import com.bgdl.bgdl.models.response.PublicUserResponse;
import com.bgdl.bgdl.models.response.RegionResponse;
import com.bgdl.bgdl.repositories.PlayerRepository;
import com.bgdl.bgdl.repositories.RecordSubmissionRepository;
import com.bgdl.bgdl.repositories.TokenRepository;
import com.bgdl.bgdl.repositories.UserRepository;
import com.bgdl.bgdl.services.LeaderboardService;
import com.bgdl.bgdl.services.UserService;
import com.bgdl.bgdl.utils.Pagination;
import jakarta.validation.ConstraintViolationException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@RequiredArgsConstructor
@Service
public class UserServiceImpl implements UserService {
    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;
    private final ModelMapper modelMapper;
    private final LeaderboardService leaderboardService;
    private final PlayerRepository playerRepository;
    private final RecordSubmissionRepository recordSubmissionRepository;
    private final TokenRepository tokenRepository;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> getPage(String search, Role role, Boolean enabled, int page, int size) {
        String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        Specification<User> filters = (root, query, cb) -> cb.and(
                role == null ? cb.conjunction() : cb.equal(root.get("role"), role),
                enabled == null ? cb.conjunction() : cb.equal(root.get("enabled"), enabled),
                cb.or(cb.like(cb.lower(root.get("name")), pattern), cb.like(cb.lower(root.get("email")), pattern)));
        return PageResponse.from(userRepository.findAll(filters,
                Pagination.of(page, size, Sort.by("createdAt").descending().and(Sort.by("id")))), this::toAdminUserResponse);
    }

    /**
     * Creates a new user based on the provided registration request.
     *
     * @param request The registration request containing user details.
     * @return The created user.
     * @throws UserCreateException             If there is an issue creating the user.
     * @throws DataIntegrityViolationException If there is a data integrity violation while creating the user.
     * @throws ConstraintViolationException    If there is a constraint violation while creating the user.
     */
    @Override
    public User createUser(RegisterRequest request) {
        if (userRepository.findByEmail(request.getEmail()).isPresent()) {
            throw new UserCreateException(true);
        }

        try {
            User user = buildUser(request);
            user.setRole(Role.USER);
            user.setProvider(Provider.LOCAL);
            user.setCreatedAt(LocalDateTime.now());
            user.setUpdatedAt(LocalDateTime.now());
            user.setEnabled(false);

            return userRepository.save(user);
        } catch (DataIntegrityViolationException exception) {
            throw new UserCreateException(true);
        } catch (ConstraintViolationException exception) {
            throw new UserValidationException(exception.getConstraintViolations());
        }
    }

    @Override
    public User findByEmail(String email) {
        return userRepository.findByEmailAndDeletedAtIsNull(email)
                .orElseThrow(UserNotFoundException::new);
    }

    @Override
    public List<AdminUserResponse> getAllUsers() {
        return userRepository
                .findAll()
                .stream()
                .map(this::toAdminUserResponse)
                .toList();
    }

    @Override
    @Transactional
    public AdminUserResponse updateUser(UUID id, AdminUserResponse userDTO, PublicUserResponse currentUser) {
        User userToUpdate = userRepository.findByIdForUpdate(id).orElseThrow(UserNotFoundException::new);
        boolean self = id.equals(currentUser.getId());
        boolean admin = currentUser.getRole().isAdmin();

        if ((!self && (!admin || userToUpdate.getRole() == Role.SUPER_ADMIN))
                || (userDTO.getRole() != null && userDTO.getRole() != userToUpdate.getRole())) {
            throw new AccessDeniedException();
        }

        if (admin) {
            if (!Objects.equals(userToUpdate.getEmail(), userDTO.getEmail())) {
                userToUpdate.setEmailVerified(false);
            }
            userToUpdate.setEmail(userDTO.getEmail());
            userToUpdate.setName(userDTO.getName());
            userToUpdate.setEnabled(userDTO.isEnabled());
            if (userDTO.getPassword() != null && !userDTO.getPassword().isEmpty()) {
                userToUpdate.setPassword(passwordEncoder.encode(userDTO.getPassword()));
            }
            syncPlayerName(userToUpdate, userDTO.getName());
        } else {
            updateProfileFields(userToUpdate, userDTO.getName(), null);
        }

        User updatedUser = userRepository.save(userToUpdate);
        return toAdminUserResponse(updatedUser);
    }

    @Override
    @Transactional
    public void updateRole(UUID id, Role role, PublicUserResponse currentUser) {
        if (currentUser.getRole() != Role.SUPER_ADMIN
                || (role != Role.USER && role != Role.ADMIN)) {
            throw new AccessDeniedException();
        }
        User user = userRepository.findByIdForUpdate(id).orElseThrow(UserNotFoundException::new);
        if (user.getRole() == Role.SUPER_ADMIN) {
            throw new AccessDeniedException();
        }
        user.setRole(role);
    }

    @Override
    @Transactional
    public PublicUserResponse updateProfile(UUID id, ProfileUpdateRequest request, PublicUserResponse currentUser) {
        User userToUpdate = userRepository.findByIdForUpdate(id).orElseThrow(UserNotFoundException::new);

        if (!id.equals(currentUser.getId()) && !currentUser.getRole().isAdmin()) {
            throw new AccessDeniedException();
        }

        updateProfileFields(userToUpdate, request.getName(), request.getRegion());

        return toPublicUserResponse(userRepository.save(userToUpdate));
    }


    @Override
    @Transactional
    public void deleteUserById(UUID id, PublicUserResponse currentUser) {
        User user = userRepository.findByIdForUpdate(id).orElseThrow(UserNotFoundException::new);

        if (id.equals(currentUser.getId()) || user.getRole() == Role.SUPER_ADMIN) {
            throw new AccessDeniedException();
        }

        if (user.getDeletedAt() == null) {
            user.delete();
        } else {
            user.setDeletedAt(null);
        }

        // Also discard sessions left by deletions made before token revocation was added.
        tokenRepository.deleteAllByUser(user);
    }

    /**
     * Processes the OAuth user obtained from the OAuth2 provider.
     * If the user does not exist in the database, a new user is created based on the OAuth user details.
     *
     * @param oAuth2User The OAuth2 user obtained from the OAuth provider.
     * @return The processed user.
     */
    @Override
    @Transactional
    public User processOAuthUser(OAuth2UserInfoDTO oAuth2User) {
        String email = oAuth2User.getEmail();
        User user = userRepository.findActiveByEmailForUpdate(email).orElse(null);

        if (user == null) {
            if (userRepository.findByEmail(email).isPresent()) {
                throw new UserOAuth2DisabledException();
            }

            RegisterRequest registerRequest = new RegisterRequest();

            registerRequest.setEmail(oAuth2User.getEmail());
            registerRequest.setProvider(oAuth2User.getProvider());

            if (oAuth2User.getProvider().equals(Provider.GOOGLE)) {
                registerRequest.setName(googleDisplayName(oAuth2User));
            }

            user = userRepository.save(buildUser(registerRequest));
        }

        return user;
    }

    private String googleDisplayName(OAuth2UserInfoDTO googleUser) {
        String givenName = googleUser.getGivenName();
        if (givenName != null && givenName.trim().length() >= 2) {
            return givenName.trim();
        }
        String name = googleUser.getName();
        return name != null && name.trim().length() >= 2 ? name.trim() : googleUser.getEmail();
    }

    @Override
    public User findById(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(UserNotFoundException::new);
    }

    @Override
    public AdminUserResponse getByIdAdmin(UUID id) {
        User user = userRepository.findById(id).orElseThrow(UserNotFoundException::new);
        return toAdminUserResponse(user);
    }

    private User buildUser(RegisterRequest request) {
        User.UserBuilder userBuilder = User
                .builder()
                .name(request.getName())
                .email(request.getEmail())
                .provider(request.getProvider())
                .role(Role.USER);

        if (request.getPassword() != null) {
            userBuilder.password(passwordEncoder.encode(request.getPassword()));
        }

        return userBuilder.build();
    }

    private AdminUserResponse toAdminUserResponse(User user) {
        AdminUserResponse response = modelMapper.map(user, AdminUserResponse.class);
        response.setPlayerId(user.getPlayer() != null ? user.getPlayer().getId() : null);
        response.setRegion(user.getPlayer() == null || user.getPlayer().getRegion() == null
                ? null : RegionResponse.from(user.getPlayer().getRegion()));
        return response;
    }

    private void updateProfileFields(User user, String name, BulgarianRegion region) {
        Player player = user.getPlayer();

        if (player == null && region != null) {
            throw new BadRequestException("Профилът няма свързан играч!");
        }

        if (name != null) {
            String trimmedName = name.trim();
            if (trimmedName.length() < 2) {
                throw new BadRequestException("Името трябва да е поне 2 символа!");
            }

            user.setName(trimmedName);
            if (player != null) {
                updatePlayerName(player, trimmedName);
            }
        }

        if (region != null) {
            player.setRegion(region);
        }
    }

    private void syncPlayerName(User user, String name) {
        if (user.getPlayer() != null && name != null) {
            updatePlayerName(user.getPlayer(), name.trim());
        }
    }

    private void updatePlayerName(Player player, String name) {
        if (!name.equals(player.getName())) {
            player.setName(name);
            if (player.getRank() != null) {
                leaderboardService.requestRebuild(Set.of(), Set.of(player.getId()));
            }
        }
    }

    @Override
    public void enableUser(User user) {
        user.setEnabled(true);
        userRepository.save(user);
    }

    @Override
    public PublicUserResponse toPublicUserResponse(User user) {
        PublicUserResponse response = modelMapper.map(user, PublicUserResponse.class);
        response.setPlayerId(user.getPlayer() != null ? user.getPlayer().getId() : null);
        response.setRegion(user.getPlayer() == null || user.getPlayer().getRegion() == null
                ? null : RegionResponse.from(user.getPlayer().getRegion()));
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canRequestPlayerClaim(User user) {
        return user.getPlayer() == null
                || recordSubmissionRepository.countByDeletedAtIsNullAndHolder_Id(user.getPlayer().getId()) == 0;
    }

    @Override
    @Transactional
    public void unlinkPlayerFromUser(UUID userId) {
        User user = userRepository.findActiveByIdForUpdate(userId)
                .orElseThrow(UserNotFoundException::new);
        if (user.getPlayer() == null) {
            return;
        }
        user.setPlayer(null);
        userRepository.save(user);
    }

    @Override
    @Transactional
    public void assignPlayerToUser(UUID userId, UUID playerId) {
        User user = userRepository.findActiveByIdForUpdate(userId)
                .orElseThrow(UserNotFoundException::new);
        Player player = playerRepository.findActiveByIdForUpdate(playerId)
                .orElseThrow(PlayerNotFoundException::new);
        if (user.getPlayer() != null && user.getPlayer().getId().equals(playerId)) {
            return;
        }
        if (userRepository.existsByPlayer_Id(playerId)) {
            throw new BadRequestException("Player is already assigned to a user.");
        }
        user.setPlayer(player);
        userRepository.save(user);
    }

    @Override
    @Transactional
    public PublicUserResponse linkDiscordAccount(UUID userId, DiscordProfile discordProfile) {
        User user = findById(userId);

        userRepository.findByDiscord_Id(discordProfile.getId())
                .filter(existingUser -> !existingUser.getId().equals(userId))
                .ifPresent(existingUser -> {
                    throw new DiscordAccountAlreadyLinkedException();
                });

        user.setDiscord(discordProfile);
        return toPublicUserResponse(userRepository.save(user));
    }

    @Override
    @Transactional
    public PublicUserResponse unlinkDiscordAccount(UUID userId) {
        User user = findById(userId);
        user.setDiscord(null);
        return toPublicUserResponse(userRepository.save(user));
    }
}
