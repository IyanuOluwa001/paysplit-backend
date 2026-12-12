package com.paysplit.destination.dto;

import com.paysplit.splitengine.ValueType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Partial update: omitted fields are unchanged. valueType and value must be sent together. */
public record UpdateDestinationRequest(
        @Size(min = 1, max = 60) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String type,
        ValueType valueType,
        @Schema(type = "string") @DecimalMin(value = "0", inclusive = false) @Digits(integer = 17, fraction = 4) BigDecimal value,
        @Valid TargetRequest target,
        @Min(0) @Max(10000) Integer priority) {
}
