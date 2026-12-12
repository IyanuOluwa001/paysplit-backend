package com.paysplit.ledger.repository;

import com.paysplit.ledger.entity.AccountType;
import com.paysplit.ledger.entity.LedgerAccount;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LedgerAccountRepository extends JpaRepository<LedgerAccount, UUID> {
    /**
     * SELECT ... ORDER BY id FOR UPDATE. Every posting locks its accounts in the same (id) order,
     * so two postings touching the same accounts queue up instead of deadlocking.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from LedgerAccount a where a.id in :ids order by a.id")
    List<LedgerAccount> lockAllOrdered(@Param("ids") Collection<UUID> ids);

    Optional<LedgerAccount> findByUserIdAndType(UUID userId, AccountType type);

    /**
     * Id-only lookups. They must not load the entity: if the account were already in the persistence context,
     * the later FOR UPDATE query would lock the row but keep the stale in-memory balance.
     */
    @Query("select a.id from LedgerAccount a where a.userId = :userId and a.type = :type")
    Optional<UUID> findIdByUserIdAndType(@Param("userId") UUID userId, @Param("type") AccountType type);

    @Query("select a.id from LedgerAccount a where a.portfolioId = :portfolioId")
    Optional<UUID> findIdByPortfolioId(@Param("portfolioId") UUID portfolioId);

    Optional<LedgerAccount> findByPortfolioId(UUID portfolioId);

    List<LedgerAccount> findByUserIdOrderByCreatedAt(UUID userId);

    @Query("select coalesce(sum(a.balance), 0) from LedgerAccount a where a.userId = :userId and a.type = :type")
    BigDecimal sumBalance(@Param("userId") UUID userId, @Param("type") AccountType type);
}
