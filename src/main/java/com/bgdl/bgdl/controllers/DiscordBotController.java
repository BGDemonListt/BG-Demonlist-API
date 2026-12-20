package com.bgdl.bgdl.controllers;

import com.bgdl.bgdl.config.DiscordBotSecurityConfiguration;
import com.bgdl.bgdl.exceptions.common.BadRequestException;
import com.bgdl.bgdl.models.request.DiscordDecisionResult;
import com.bgdl.bgdl.models.request.DiscordRoleRule;
import com.bgdl.bgdl.models.response.DiscordBotDecision;
import com.bgdl.bgdl.models.response.DiscordBotPlayer;
import com.bgdl.bgdl.models.response.DiscordBotRoleRule;
import com.bgdl.bgdl.services.impl.DiscordBotService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(DiscordBotSecurityConfiguration.BASE_PATH)
@RequiredArgsConstructor
public class DiscordBotController {
    private static final String SNOWFLAKE = "[1-9][0-9]{16,19}";
    private final DiscordBotService service;

    @GetMapping("/players")
    public List<DiscordBotPlayer> listPlayers(
            @RequestParam(defaultValue = "") @Pattern(regexp = "(" + SNOWFLAKE + ")?") String after) {
        return service.listPlayers(after);
    }

    @GetMapping("/players/{discordId}")
    public ResponseEntity<DiscordBotPlayer> findPlayer(@PathVariable @Pattern(regexp = SNOWFLAKE) String discordId) {
        return ResponseEntity.of(service.findPlayer(discordId));
    }

    @GetMapping("/guilds/{guildId}/rules")
    public List<DiscordBotRoleRule> listRules(@PathVariable @Pattern(regexp = SNOWFLAKE) String guildId) {
        return service.listRules(guildId);
    }

    @PutMapping("/guilds/{guildId}/rules/{roleId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void saveRule(@PathVariable @Pattern(regexp = SNOWFLAKE) String guildId,
                         @PathVariable @Pattern(regexp = SNOWFLAKE) String roleId,
                         @Valid @RequestBody DiscordRoleRule rule) {
        if (guildId.equals(roleId) || rule.minPoints() == null && rule.maxRank() == null && !rule.topDemon()) {
            throw new BadRequestException("Select a reward role and at least one eligibility condition.");
        }
        service.saveRule(guildId, roleId, rule);
    }

    @DeleteMapping("/guilds/{guildId}/rules/{roleId}")
    public ResponseEntity<Void> retireRule(@PathVariable @Pattern(regexp = SNOWFLAKE) String guildId,
                                           @PathVariable @Pattern(regexp = SNOWFLAKE) String roleId) {
        return service.retireRule(guildId, roleId) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    @PostMapping("/decisions/claim")
    public ResponseEntity<DiscordBotDecision> claimDecision() {
        return service.claimDecision().map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PatchMapping("/decisions/{id}")
    public ResponseEntity<Void> completeDecision(@PathVariable @Positive long id,
                                                 @Valid @RequestBody DiscordDecisionResult result) {
        return service.completeDecision(id, result) ? ResponseEntity.noContent().build()
                : ResponseEntity.status(HttpStatus.CONFLICT).build();
    }
}
