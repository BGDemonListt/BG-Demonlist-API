package com.bgdl.bgdl.models.entity;

import com.bgdl.bgdl.enums.gd.DemonDifficulty;
import com.bgdl.bgdl.enums.gd.Length;
import com.bgdl.bgdl.exceptions.demon.DemonInvalidPositionException;
import com.bgdl.bgdl.validation.HttpUrl;
import jakarta.persistence.*;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashSet;
import java.util.Set;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;

@Getter
@Setter
@ToString
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "demons", indexes = @Index(name = "idx_demons_list_position", columnList = "deleted_at, position"))
public class Demon extends BaseEntity {
    private static final int TOP_TIER_MAX_POSITION = 20;
    private static final int MID_TIER_MAX_POSITION = 400;
    private static final double TOP_TIER_SCALE = 322.2;
    private static final double TOP_TIER_DECAY = 0.945;
    private static final double TOP_TIER_OFFSET = 0.8;
    private static final double MID_TIER_SCALE = 106.2;
    private static final double MID_TIER_DECAY = 0.9882;
    private static final double EXTENDED_POINTS = 1.0;

    @NotNull
    @NotBlank(message = "Името на нивото е задължително")
    private String levelTitle;

    @NotNull
    @Min(value = 1, message = "ID на нивото е задължително")
    private Long levelId;

    @NotNull
    @NotBlank(message = "Името на създателя е задължително")
    private String creatorName;

    @NotNull
    @Min(value = 1, message = "ID на създателя е задължително")
    private Long creatorId;

    @NotNull
    @Column(columnDefinition = "text")
    private String description;

    @Size(max = 255)
    @Pattern(regexp = "(?s).*[^\\p{javaWhitespace}].*", message = "Level password must be null or nonblank")
    private String levelPassword;

    @Column(name = "youtube_url")
    private String youtubeUrl;

    @HttpUrl
    @Size(max = 2048)
    @Column(length = 2048)
    private String overrideThumbnail;

    @Column(nullable = false)
    private boolean overrideThumbnailEnabled;

    @NotNull
    @NotBlank(message = "Името на музиката е задължително")
    private String musicName;

    @Min(value = 0, message = "Music ID must be nonnegative")
    private Long musicId;

    @NotNull
    @NotBlank(message = "Името на автора на музиката е задължително")
    private String musicCreatorName;

    @Size(max = 255)
    @Pattern(regexp = "(?s).*[^\\p{javaWhitespace}].*", message = "Music URL must be null or nonblank")
    private String musicUrl;

    @NotNull
    private int requirement;

    @NotNull
    private int position;

    @Column(nullable = false, insertable = false, updatable = false)
    @ColumnDefault("0")
    private long recordOrderRevision;

    @NotNull
    private Double points;

    @NotNull
    @Enumerated(EnumType.STRING)
    private DemonDifficulty difficulty;

    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private Length length;

    @Size(max = 64)
    @Column(length = 64)
    private String durationLabel;

    @Min(1)
    private Integer gameVersion;

    @Builder.Default
    @Size(max = 4, message = "Един демон може да има най-много 4 skillset тага!")
    @ManyToMany
    @JoinTable(
            name = "demon_skillset_tags",
            joinColumns = @JoinColumn(name = "demon_id"),
            inverseJoinColumns = @JoinColumn(name = "skillset_tag_id")
    )
    @OrderBy("name ASC")
    private Set<SkillsetTag> skillsetTags = new LinkedHashSet<>();

    @AssertTrue(message = "An enabled thumbnail override requires an overrideThumbnail URL")
    public boolean isThumbnailOverrideValid() {
        return !overrideThumbnailEnabled || overrideThumbnail != null;
    }

    public static double calculatePoints(int position) {
        if (position < 1) {
            throw new DemonInvalidPositionException();
        }

        if (position <= TOP_TIER_MAX_POSITION) {
            return TOP_TIER_SCALE * Math.pow(TOP_TIER_DECAY, position - 1) + TOP_TIER_OFFSET;
        }

        if (position <= MID_TIER_MAX_POSITION) {
            return MID_TIER_SCALE * Math.pow(MID_TIER_DECAY, position - TOP_TIER_MAX_POSITION);
        }

        return EXTENDED_POINTS;
    }

    public void recalculatePoints() {
        this.points = calculatePoints(this.position);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Demon)) return false;
        Demon other = (Demon) o;
        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
