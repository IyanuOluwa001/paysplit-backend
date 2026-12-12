package com.paysplit.ledger.repository;

import com.paysplit.ledger.entity.JournalType;
import com.paysplit.ledger.entity.LedgerTransaction;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LedgerTransactionRepository extends JpaRepository<LedgerTransaction, UUID> {
    Optional<LedgerTransaction> findBySourceKey(String sourceKey);

    Optional<LedgerTransaction> findByIdAndUserId(UUID id, UUID userId);

    Page<LedgerTransaction> findByUserId(UUID userId, Pageable pageable);

    long countBySourceKeyStartingWith(String prefix);

    @Query("""
            select coalesce(sum(e.amount), 0) from LedgerEntry e, LedgerTransaction t
            where e.transactionId = t.id and t.userId = :userId and t.type = :type and e.direction = 'CREDIT'
            """)
    BigDecimal sumCredits(@Param("userId") UUID userId, @Param("type") JournalType type);
}
