package com.bgdl.bgdl.models.request;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.models.dto.RecordSubmissionDTO;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@EqualsAndHashCode(callSuper = true)
@Data
@NoArgsConstructor
public class RecordSubmissionRequest extends RecordSubmissionDTO {
    public interface Creation {
    }

    public interface AdminCreation extends Creation {
    }

    public interface Moderation {
    }

    @NotNull(groups = Moderation.class)
    private UUID id;
    @NotNull(groups = AdminCreation.class)
    private UUID playerId;
    @NotNull(groups = Creation.class)
    private UUID demonId;

    @Override
    @Min(value = 0, groups = Creation.class)
    @Max(value = 100, groups = Creation.class)
    public int getProgress() {
        return super.getProgress();
    }

    @Override
    @NotBlank(groups = Creation.class)
    @Size(max = 255, groups = Creation.class)
    public String getYoutubeUrl() {
        return super.getYoutubeUrl();
    }

    @Override
    @NotBlank(groups = Creation.class)
    @Size(max = 255, groups = Creation.class)
    public String getRawFootageUrl() {
        return super.getRawFootageUrl();
    }

    @Override
    @NotNull(groups = Moderation.class)
    public RecordSubmissionStatus getStatus() {
        return super.getStatus();
    }
}
