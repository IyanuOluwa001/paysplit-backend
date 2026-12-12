package com.paysplit.ledger.service;

import com.paysplit.common.NotFoundException;
import com.paysplit.common.PageResponse;
import com.paysplit.ledger.dto.LedgerAccountResponse;
import com.paysplit.ledger.dto.LedgerEntryResponse;
import com.paysplit.ledger.dto.TransactionResponse;
import com.paysplit.ledger.entity.Direction;
import com.paysplit.ledger.entity.LedgerAccount;
import com.paysplit.ledger.entity.LedgerEntry;
import com.paysplit.ledger.entity.LedgerTransaction;
import com.paysplit.ledger.repository.LedgerAccountRepository;
import com.paysplit.ledger.repository.LedgerEntryRepository;
import com.paysplit.ledger.repository.LedgerTransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read side of the ledger, always scoped to one user. */
@Service
@Transactional(readOnly = true)
public class LedgerQueryService {
    private final LedgerAccountRepository accounts;
    private final LedgerTransactionRepository transactions;
    private final LedgerEntryRepository entries;

    public LedgerQueryService(LedgerAccountRepository accounts, LedgerTransactionRepository transactions,
                              LedgerEntryRepository entries) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.entries = entries;
    }

    public List<LedgerAccountResponse> accounts(UUID userId) {
        return accounts.findByUserIdOrderByCreatedAt(userId).stream().map(LedgerAccountResponse::from).toList();
    }

    public PageResponse<LedgerEntryResponse> entries(UUID userId, Pageable pageable) {
        Map<UUID, LedgerAccount> mine = accounts.findByUserIdOrderByCreatedAt(userId).stream()
                .collect(Collectors.toMap(LedgerAccount::getId, Function.identity()));
        Page<LedgerEntry> page = entries.findByAccountIdIn(mine.keySet(), pageable);
        return PageResponse.of(page, e -> LedgerEntryResponse.from(e, mine.get(e.getAccountId()).getType().name()));
    }

    public PageResponse<TransactionResponse> transactions(UUID userId, Pageable pageable) {
        Page<LedgerTransaction> page = transactions.findByUserId(userId, pageable);
        List<UUID> ids = page.getContent().stream().map(LedgerTransaction::getId).toList();
        Map<UUID, List<LedgerEntry>> byTx = ids.isEmpty() ? Map.of()
                : entries.findByTransactionIdIn(ids).stream().collect(Collectors.groupingBy(LedgerEntry::getTransactionId));
        Map<UUID, String> types = accountTypes();
        return PageResponse.of(page, t -> toResponse(t, byTx.getOrDefault(t.getId(), List.of()), types));
    }

    public TransactionResponse transaction(UUID userId, UUID id) {
        LedgerTransaction t = transactions.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Transaction"));
        return toResponse(t, entries.findByTransactionIdOrderByDirectionDesc(id), accountTypes());
    }

    private Map<UUID, String> accountTypes() {
        // small table per user plus two system accounts; fine for a sandbox
        return accounts.findAll().stream().collect(Collectors.toMap(LedgerAccount::getId, a -> a.getType().name()));
    }

    private static TransactionResponse toResponse(LedgerTransaction t, List<LedgerEntry> es, Map<UUID, String> types) {
        BigDecimal amount = es.stream().filter(e -> e.getDirection() == Direction.DEBIT)
                .map(LedgerEntry::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        return new TransactionResponse(t.getId(), t.getType(), t.getDescription(), t.getSourceKey(), amount, "NGN",
                t.getReversesId(), t.getPostedAt(),
                es.stream().map(e -> LedgerEntryResponse.from(e, types.get(e.getAccountId()))).toList());
    }
}
