package com.paysplit.destination.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PortfolioRequest(@Schema(example = "Savings pot") @NotBlank @Size(max = 80) String name) {
}
