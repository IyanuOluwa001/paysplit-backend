package com.paysplit.payment.controller;

import com.paysplit.common.PageResponse;
import com.paysplit.common.Paging;
import com.paysplit.ledger.service.LedgerService;
import com.paysplit.payment.dto.PaymentResponse;
import com.paysplit.payment.service.PaymentService;
import com.paysplit.payment.service.ReconciliationService;
import com.paysplit.scheduler.service.JobWorker;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Admin")
@RequestMapping("/api/v1/admin")
public class AdminOperationsController {
    private final JobWorker worker;
    private final ReconciliationService reconciliation;
    private final PaymentService payments;

    public AdminOperationsController(JobWorker worker, ReconciliationService reconciliation, PaymentService payments) {
        this.worker = worker;
        this.reconciliation = reconciliation;
        this.payments = payments;
    }

    @PostMapping("/worker/run")
    @Operation(summary = "Run due background jobs now (ADMIN)", description = "The worker also polls by itself every few seconds; this is for demos.")
    public Map<String, Integer> runWorker() {
        return Map.of("jobsProcessed", worker.runUntilIdle());
    }

    @PostMapping("/reconciliation/run")
    @Operation(summary = "Look for overdue PENDING/UNKNOWN payments now (ADMIN)")
    public Map<String, Integer> runReconciliation() {
        return Map.of("statusChecksEnqueued", reconciliation.sweep());
    }

    @PostMapping("/ledger/check")
    @Operation(summary = "Run the ledger balance check now and record it in the audit log (ADMIN)")
    public LedgerService.TrialBalance checkLedger() {
        return reconciliation.checkLedger();
    }

    @GetMapping("/payments/manual-review")
    @Operation(summary = "Payments that need a human decision (ADMIN)", description = "Funds stay reserved until resolved.")
    public PageResponse<PaymentResponse> manualReview(@RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "50") int size) {
        return PageResponse.of(payments.manualReview(Paging.of(page, size, Sort.by("createdAt"))), PaymentResponse::from);
    }
}
