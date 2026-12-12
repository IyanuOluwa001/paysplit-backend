package com.paysplit.destination.controller;

import com.paysplit.common.PageResponse;
import com.paysplit.common.Paging;
import com.paysplit.config.CurrentUser;
import com.paysplit.destination.dto.PortfolioRequest;
import com.paysplit.destination.dto.PortfolioResponse;
import com.paysplit.destination.service.PortfolioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Portfolios")
@RequestMapping("/api/v1/portfolios")
public class PortfolioController {
    private final PortfolioService portfolios;

    public PortfolioController(PortfolioService portfolios) {
        this.portfolios = portfolios;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a PaySplit portfolio (named pot)",
            description = "Allocations into a portfolio are instant ledger movements. v1 has no withdrawals and no interest.")
    public PortfolioResponse create(@Valid @RequestBody PortfolioRequest request,
                                    @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return portfolios.create(CurrentUser.id(), request.name(), idempotencyKey);
    }

    @GetMapping
    @Operation(summary = "My portfolios with balances")
    public PageResponse<PortfolioResponse> list(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        var result = portfolios.list(CurrentUser.id(), Paging.of(page, size, Sort.by("createdAt")));
        return new PageResponse<>(result.getContent(), result.getNumber(), result.getSize(), result.getTotalElements(),
                result.getTotalPages());
    }

    @GetMapping("/{id}")
    @Operation(summary = "One of my portfolios")
    public PortfolioResponse get(@PathVariable UUID id) {
        return portfolios.toResponse(portfolios.get(CurrentUser.id(), id));
    }
}
