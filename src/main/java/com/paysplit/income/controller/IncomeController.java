package com.paysplit.income.controller;

import com.paysplit.common.PageResponse;
import com.paysplit.common.Paging;
import com.paysplit.config.CurrentUser;
import com.paysplit.execution.service.ExecutionQueryService;
import com.paysplit.income.dto.IncomeEventResponse;
import com.paysplit.income.entity.IncomeEvent;
import com.paysplit.income.service.IncomeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Income")
@RequestMapping("/api/v1/income-events")
public class IncomeController {
    private final IncomeService incomes;
    private final ExecutionQueryService executions;

    public IncomeController(IncomeService incomes, ExecutionQueryService executions) {
        this.incomes = incomes;
        this.executions = executions;
    }

    @GetMapping
    @Operation(summary = "My income events, newest first")
    public PageResponse<IncomeEventResponse> list(@RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return PageResponse.of(incomes.list(CurrentUser.id(), Paging.of(page, size, Sort.by(Sort.Direction.DESC, "receivedAt"))),
                this::toResponse);
    }

    @GetMapping("/{id}")
    @Operation(summary = "One income event")
    public IncomeEventResponse get(@PathVariable UUID id) {
        return toResponse(incomes.get(CurrentUser.id(), id));
    }

    @PostMapping("/{id}/allocate")
    @Operation(summary = "Retry allocation", description = "For income that was ALLOCATION_BLOCKED (destinations needed more than the income) "
            + "or had NO_DESTINATIONS. Adjust destinations first.")
    public IncomeEventResponse allocate(@PathVariable UUID id) {
        return toResponse(incomes.retryAllocation(CurrentUser.id(), id));
    }

    private IncomeEventResponse toResponse(IncomeEvent e) {
        return IncomeEventResponse.from(e, executions.executionIdForIncome(e.getId()).orElse(null));
    }
}
