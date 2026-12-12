package com.paysplit.execution.controller;

import com.paysplit.common.PageResponse;
import com.paysplit.common.Paging;
import com.paysplit.config.CurrentUser;
import com.paysplit.execution.dto.AllocationResponse;
import com.paysplit.execution.dto.ExecutionResponse;
import com.paysplit.execution.service.ExecutionQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Executions")
@RequestMapping("/api/v1/executions")
public class ExecutionController {
    private final ExecutionQueryService queries;

    public ExecutionController(ExecutionQueryService queries) {
        this.queries = queries;
    }

    @GetMapping
    @Operation(summary = "My split executions, newest first")
    public PageResponse<ExecutionResponse> list(@RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        Page<ExecutionResponse> p = queries.list(CurrentUser.id(), Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResponse<>(p.getContent(), p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    @GetMapping("/{id}")
    @Operation(summary = "One execution with its allocations and the frozen rule snapshots")
    public ExecutionResponse detail(@PathVariable UUID id) {
        return queries.detail(CurrentUser.id(), id);
    }

    @GetMapping("/{id}/allocations")
    @Operation(summary = "Allocations of one execution")
    public List<AllocationResponse> allocations(@PathVariable UUID id) {
        return queries.allocations(CurrentUser.id(), id);
    }
}
