package com.paysplit.destination.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.paysplit.splitengine.SplitOutcome;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** What a salary of this size would do with the current destinations. Nothing is stored or moved. */
public record PreviewResponse(
        SplitOutcome outcome,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal salary,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal totalAllocated,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal spendable,
        @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal requested,
        List<Line> shares) {

    public record Line(UUID destinationId, String type,
                       @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount, String excludedReason) {}
}
