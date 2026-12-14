package com.bgdl.bgdl.models.response;

import com.bgdl.bgdl.models.dto.DemonBaseDTO;
import com.bgdl.bgdl.models.dto.RecordSubmissionDTO;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@EqualsAndHashCode(callSuper = true)
@Data
@NoArgsConstructor
public class RecordSubmissionResponse extends RecordSubmissionDTO {
    private UUID id;
    private LocalDateTime createdAt;
    private PlayerSummaryResponse holder;
    private DemonBaseDTO demon;
}
