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

@Getter
@Setter
@ToString
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "demons", indexes = @Index(name = "idx_demons_list_position", columnList = "deleted_at, position"))
public class Demon extends BaseEntity {
    private static final double BASE_POINTS = 1.0;
    private static final double TOP_DEMON_POINTS = 323.0;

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
    @NotBlank(message = "Описанието е задължително")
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

    @NotNull
    @Min(value = 1, message = "ID на музиката е задължително")
    private Long musicId;

    @NotNull
    @NotBlank(message = "Името на автора на музиката е задължително")
    private String musicCreatorName;

    @NotNull
    @NotBlank(message = "URL адресът на музиката е задължителен")
    private String musicUrl;

    @NotNull
    private int requirement;

    @NotNull
    private int position;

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

    public void recalculatePoints(int totalDemons) {
        if (this.position < 1 || totalDemons < 1) {
            throw new DemonInvalidPositionException();
        }

        if (this.position == 1 || totalDemons == 1) {
            this.points = TOP_DEMON_POINTS;
            return;
        }

        double exponent = -Math.log(TOP_DEMON_POINTS - BASE_POINTS) / (totalDemons - 1) * (this.position - 1);
        this.points = BASE_POINTS + (TOP_DEMON_POINTS - BASE_POINTS) * Math.exp(exponent);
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
