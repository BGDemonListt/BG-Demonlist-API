package com.bgdl.bgdl.models.entity;

import com.bgdl.bgdl.enums.RecordSubmissionStatus;
import com.bgdl.bgdl.models.dto.LeaderboardCompletion;
import jakarta.persistence.Column;
import jakarta.persistence.ColumnResult;
import jakarta.persistence.ConstructorResult;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SqlResultSetMapping;
import jakarta.persistence.Table;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@SqlResultSetMapping(name = LeaderboardCompletion.RESULT_MAPPING,
        classes = @ConstructorResult(targetClass = LeaderboardCompletion.class, columns = {
                @ColumnResult(name = "holder_id", type = UUID.class),
                @ColumnResult(name = "demon_id", type = UUID.class),
                @ColumnResult(name = "position", type = Integer.class),
                @ColumnResult(name = "points", type = Double.class),
                @ColumnResult(name = "progress", type = Integer.class),
                @ColumnResult(name = "pack_bonus_points", type = Double.class)
        }))
@Table(name = "record_submissions", indexes = {
        @Index(name = "idx_records_holder_status", columnList = "holder_id, status, deleted_at"),
        @Index(name = "idx_records_demon_status", columnList = "demon_id, status, deleted_at")
})
public class RecordSubmission extends BaseEntity {
    @NotNull
    @Min(value = 0, message = "Прогресът трябва да бъде между 0 и 100")
    @Max(value = 100, message = "Прогресът трябва да бъде между 0 и 100")
    private int progress;

    @NotNull
    @NotBlank(message = "YouTube URL адресът е задължителен")
    private String youtubeUrl;

    private String rawFootageUrl;

    @Column(nullable = false)
    private boolean legacyImported;

    @Column(columnDefinition = "text")
    private String description;

    @ManyToOne
    @JoinColumn(name = "demon_id")
    @NotNull(message = "Демонът е задължителен")
    private Demon demon;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(length = 50)
    private RecordSubmissionStatus status;

    private Integer displayPosition;

    @ManyToOne
    @JoinColumn(name = "holder_id")
    @NotNull(message = "Играчът е задължителен")
    private Player holder;

    @AssertTrue(message = "Raw footage is required unless this is an imported legacy record")
    public boolean isRawFootageValid() {
        return rawFootageUrl == null ? legacyImported : !rawFootageUrl.isBlank();
    }
}
