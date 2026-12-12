package com.paysplit.destination.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PortfolioResponse(UUID id, String name,
                                @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal balance, Instant createdAt) {
}
