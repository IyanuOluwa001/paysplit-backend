package com.paysplit.user.dto;

import com.paysplit.user.entity.VerificationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record VerificationDecisionRequest(@NotNull VerificationStatus status, @Size(max = 255) String reason) {
}
