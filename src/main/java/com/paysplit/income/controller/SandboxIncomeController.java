package com.paysplit.income.controller;

import com.paysplit.common.BusinessRuleException;
import com.paysplit.config.CurrentUser;
import com.paysplit.execution.service.ExecutionQueryService;
import com.paysplit.income.dto.IncomeEventResponse;
import com.paysplit.income.dto.SandboxIncomeRequest;
import com.paysplit.income.dto.SandboxIncomeResponse;
import com.paysplit.income.service.IncomeService;
import com.paysplit.income.service.SandboxProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Sandbox")
@RequestMapping("/api/v1/sandbox/income-events")
public class SandboxIncomeController {
    private final IncomeService incomes;
    private final ExecutionQueryService executions;
    private final SandboxProperties sandbox;

    public SandboxIncomeController(IncomeService incomes, ExecutionQueryService executions, SandboxProperties sandbox) {
        this.incomes = incomes;
        this.executions = executions;
        this.sandbox = sandbox;
    }

    @PostMapping
    @Operation(summary = "Submit a simulated salary (ADMIN or SYSTEM only, sandbox flag must be on)",
            description = "Credits the user's virtual account and splits it immediately. Returns 202: external payments are sent "
                    + "later by the background worker. Re-sending the same (source, externalReference) creates nothing new.")
    public ResponseEntity<SandboxIncomeResponse> submit(@Valid @RequestBody SandboxIncomeRequest request) {
        if (!sandbox.enabled()) {
            throw new BusinessRuleException(HttpStatus.NOT_FOUND, "SANDBOX_DISABLED", "The sandbox is disabled");
        }
        IncomeService.Received r = incomes.receive(request, CurrentUser.id());
        IncomeEventResponse body = IncomeEventResponse.from(r.event(),
                executions.executionIdForIncome(r.event().getId()).orElse(null));
        return ResponseEntity.status(r.duplicate() ? HttpStatus.OK : HttpStatus.ACCEPTED)
                .body(new SandboxIncomeResponse(r.duplicate(), body));
    }
}
