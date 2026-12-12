package com.paysplit.ledger.repository;

import com.paysplit.ledger.entity.LedgerEntry;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {
    List<LedgerEntry> findByTransactionIdOrderByDirectionDesc(UUID transactionId);

    List<LedgerEntry> findByTransactionIdIn(Collection<UUID> transactionIds);

    Page<LedgerEntry> findByAccountIdIn(Collection<UUID> accountIds, Pageable pageable);

    @Query("select coalesce(sum(e.amount), 0) from LedgerEntry e where e.direction = 'DEBIT'")
    BigDecimal totalDebits();

    @Query("select coalesce(sum(e.amount), 0) from LedgerEntry e where e.direction = 'CREDIT'")
    BigDecimal totalCredits();
}
