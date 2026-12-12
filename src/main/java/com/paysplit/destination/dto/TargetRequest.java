package com.paysplit.destination.dto;

import com.paysplit.destination.entity.TargetKind;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** EXTERNAL_ACCOUNT needs institutionCode + accountNumber (+ optional accountName); PAYSPLIT_PORTFOLIO needs portfolioId. */
public record TargetRequest(
        @NotNull TargetKind kind,
        @Pattern(regexp = "\\d{3,6}", message = "must be 3 to 6 digits") String institutionCode,
        @Pattern(regexp = "\\d{10}", message = "must be exactly 10 digits") String accountNumber,
        @Size(max = 120) String accountName,
        UUID portfolioId) {

    @Override
    public String toString() {
        return "TargetRequest[kind=" + kind + ", institutionCode=" + institutionCode + ", accountNumber=***]";
    }
}
