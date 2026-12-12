package com.paysplit.income.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record SandboxIncomeRequest(
        @Schema(description = "The user's PaySplit virtual account number", example = "9012345678")
        @NotBlank @Pattern(regexp = "\\d{10}", message = "must be exactly 10 digits") String virtualAccountNumber,
        @Schema(example = "600000.00", type = "string")
        @NotNull @DecimalMin(value = "0", inclusive = false, message = "must be greater than zero")
        @Digits(integer = 17, fraction = 2, message = "at most 2 decimal places") BigDecimal amount,
        @Schema(example = "NGN") @NotBlank @Pattern(regexp = "NGN", message = "only NGN is supported") String currency,
        @Schema(description = "Who sent the notification", example = "SIMULATED_EMPLOYER")
        @NotBlank @Size(max = 40) @Pattern(regexp = "[A-Z0-9_]+", message = "upper case letters, digits and _") String source,
        @Schema(description = "Unique per source. Re-sending the same reference creates nothing new.", example = "PAYROLL-2026-12-ACME-0001")
        @NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9._:-]+") String externalReference) {
}
