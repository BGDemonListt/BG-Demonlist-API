package com.bgdl.bgdl.models.dto;

import com.bgdl.bgdl.enums.gd.DemonDifficulty;
import com.bgdl.bgdl.enums.gd.Length;
import com.bgdl.bgdl.models.response.SkillsetTagResponse;
import java.util.List;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@EqualsAndHashCode(callSuper = true)
@Data
@NoArgsConstructor
public class DemonDTO extends DemonBaseDTO{
    private String creatorName;
    private long creatorId;
    private String description;
    private String levelPassword;
    private String youtubeUrl;
    private String overrideThumbnail;
    private boolean overrideThumbnailEnabled;
    private String musicName;
    private long musicId;
    private String musicCreatorName;
    private String musicUrl;
    private int requirement;
    private int position;
    private Double points;
    private DemonDifficulty difficulty;
    private Length length;
    private String durationLabel;
    private Integer gameVersion;
    private List<SkillsetTagResponse> skillsetTags;
}
