package com.bgdl.bgdl.models.request;

import com.bgdl.bgdl.enums.gd.DemonDifficulty;
import com.bgdl.bgdl.enums.gd.Length;
import com.bgdl.bgdl.validation.HttpUrl;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class DemonRequest {
    private String levelTitle;
    private long levelId;
    private String creatorName;
    private long creatorId;
    @NotNull
    private String description;
    @Size(max = 255)
    @Pattern(regexp = "(?s).*[^\\p{javaWhitespace}].*", message = "Level password must be null or nonblank")
    private String levelPassword;
    private String youtubeUrl;
    @HttpUrl
    @Size(max = 2048)
    private String overrideThumbnail;
    private boolean overrideThumbnailEnabled;
    private String musicName;
    @Min(value = 0, message = "Music ID must be nonnegative")
    private Long musicId;
    private String musicCreatorName;
    @Size(max = 255)
    @Pattern(regexp = "(?s).*[^\\p{javaWhitespace}].*", message = "Music URL must be null or nonblank")
    private String musicUrl;
    private int requirement;
    private int position;
    private Double points;
    private DemonDifficulty difficulty;
    private Length length;
    @Size(max = 64)
    private String durationLabel;
    @Min(1)
    private Integer gameVersion;

    @Size(max = 4, message = "Един демон може да има най-много 4 skillset тага!")
    private Set<UUID> skillsetTagIds = new LinkedHashSet<>();

    @AssertTrue(message = "An enabled thumbnail override requires an overrideThumbnail URL")
    public boolean isThumbnailOverrideValid() {
        return !overrideThumbnailEnabled || overrideThumbnail != null;
    }
}
