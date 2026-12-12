package com.paysplit.ledger.controller;

import com.paysplit.common.PageResponse;
import com.paysplit.common.Paging;
import com.paysplit.config.CurrentUser;
import com.paysplit.ledger.dto.LedgerAccountResponse;
import com.paysplit.ledger.dto.LedgerEntryResponse;
import com.paysplit.ledger.dto.TransactionResponse;
import com.paysplit.ledger.service.BalanceSummary;
import com.paysplit.ledger.service.LedgerQueryService;
import com.paysplit.ledger.service.LedgerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Ledger and balances")
@RequestMapping("/api/v1")
public class LedgerController {
    private final LedgerService ledger;
    private final LedgerQueryService queries;

    public LedgerController(LedgerService ledger, LedgerQueryService queries) {
        this.ledger = ledger;
        this.queries = queries;
    }

    @GetMapping("/balances")
    @Operation(summary = "My totals", description = "Total income, total allocated and total spendable (gross minus all allocations). Reserved money is not spendable.")
    public BalanceSummary balances() {
        return ledger.balances(CurrentUser.id());
    }

    @GetMapping("/ledger/accounts")
    @Operation(summary = "My ledger accounts with balances")
    public List<LedgerAccountResponse> accounts() {
        return queries.accounts(CurrentUser.id());
    }

    @GetMapping("/ledger/entries")
    @Operation(summary = "Entries on my ledger accounts, newest first")
    public PageResponse<LedgerEntryResponse> entries(@RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return queries.entries(CurrentUser.id(), Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping({"/transactions", "/ledger/transactions"})
    @Operation(summary = "My money movements (history)", description = "Every journal that touched my money: income, reservations, portfolio allocations, settlements, releases and reversals.")
    public PageResponse<TransactionResponse> transactions(@RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "20") int size) {
        return queries.transactions(CurrentUser.id(), Paging.of(page, size, Sort.by(Sort.Direction.DESC, "postedAt")));
    }

    @GetMapping({"/transactions/{id}", "/ledger/transactions/{id}"})
    @Operation(summary = "One money movement with its debit and credit entries")
    public TransactionResponse transaction(@PathVariable UUID id) {
        return queries.transaction(CurrentUser.id(), id);
    }

    @GetMapping("/admin/ledger/trial-balance")
    @Operation(summary = "Whole-ledger check (ADMIN)", description = "Total debits must equal total credits.")
    public LedgerService.TrialBalance trialBalance() {
        return ledger.trialBalance();
    }
}
