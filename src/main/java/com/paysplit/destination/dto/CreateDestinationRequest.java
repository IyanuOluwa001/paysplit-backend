package com.paysplit.destination.dto;

import com.paysplit.splitengine.ValueType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateDestinationRequest(
        @Schema(example = "Emergency") @NotBlank @Size(max = 60) String type,
        @Schema(description = "Pick first: FIXED (cash) or PERCENTAGE (of gross income)") @NotNull ValueType valueType,
        @Schema(description = "Cash amount (max 2 decimals) or percentage (above 0, at most 100, max 4 decimals)",
                example = "200000.00", type = "string")
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 17, fraction = 4) BigDecimal value,
        @NotNull @Valid TargetRequest target,
        @Min(0) @Max(10000) Integer priority) {
}
