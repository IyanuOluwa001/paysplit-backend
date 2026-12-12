package com.paysplit.ledger.service;

import com.paysplit.common.BusinessRuleException;
import com.paysplit.common.Money;
import com.paysplit.ledger.entity.AccountType;
import com.paysplit.ledger.entity.Direction;
import com.paysplit.ledger.entity.JournalType;
import com.paysplit.ledger.entity.LedgerAccount;
import com.paysplit.ledger.entity.LedgerEntry;
import com.paysplit.ledger.repository.LedgerAccountRepository;
import com.paysplit.ledger.repository.LedgerEntryRepository;
import com.paysplit.ledger.repository.LedgerTransactionRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only code that moves money. Every movement is a balanced journal (debits == credits),
 * identified by a unique source key so it can never be posted twice.
 *
 * Posting runs inside the caller's transaction (MANDATORY), so the journal commits or rolls back
 * together with the business change that caused it.
 */
@Service
public class LedgerService {
    private final LedgerAccountRepository accounts;
    private final LedgerTransactionRepository transactions;
    private final LedgerEntryRepository entries;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    public LedgerService(LedgerAccountRepository accounts, LedgerTransactionRepository transactions,
                         LedgerEntryRepository entries, JdbcTemplate jdbc, Clock clock) {
        this.accounts = accounts;
        this.transactions = transactions;
        this.entries = entries;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void openUserAccounts(UUID userId) {
        Instant now = clock.instant();
        accounts.save(new LedgerAccount(AccountType.SPENDABLE, userId, null, now));
        accounts.save(new LedgerAccount(AccountType.RESERVED, userId, null, now));
        accounts.flush();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void openPortfolioAccount(UUID userId, UUID portfolioId) {
        accounts.saveAndFlush(new LedgerAccount(AccountType.PORTFOLIO, userId, portfolioId, clock.instant()));
    }

    /**
     * Posts a journal. Returns the new transaction id, or empty if a journal with this source key already
     * exists (duplicate posting is a no-op, which makes callers safe to retry).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> post(String sourceKey, JournalType type, UUID userId, String description,
                               UUID reversesId, List<Leg> legs) {
        validate(legs);
        Instant now = clock.instant();
        UUID txId = UUID.randomUUID();
        // ON CONFLICT DO NOTHING: a concurrent duplicate waits for the first insert, then inserts nothing.
        List<UUID> inserted = jdbc.queryForList("""
                INSERT INTO ledger_transactions (id, source_key, type, user_id, description, reverses_id, posted_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (source_key) DO NOTHING
                RETURNING id
                """, UUID.class, txId, sourceKey, type.name(), userId, description, reversesId, Timestamp.from(now));
        if (inserted.isEmpty()) {
            return Optional.empty();
        }

        List<UUID> ids = legs.stream().map(Leg::accountId).distinct().sorted().toList();
        Map<UUID, LedgerAccount> locked = accounts.lockAllOrdered(ids).stream()
                .collect(Collectors.toMap(LedgerAccount::getId, Function.identity()));
        if (locked.size() != ids.size()) {
            throw new IllegalStateException("Unknown ledger account in journal " + sourceKey);
        }
        for (Leg leg : legs) {
            LedgerAccount account = locked.get(leg.accountId());
            account.apply(leg.direction(), leg.amount());
            entries.save(new LedgerEntry(txId, account.getId(), leg.direction(), leg.amount(), account.getCurrency(), now));
        }
        // Flush now so the balance CHECK constraint and deferred balancing trigger see consistent rows.
        entries.flush();
        accounts.flush();
        return Optional.of(txId);
    }

    private static void validate(List<Leg> legs) {
        if (legs.size() < 2) {
            throw new IllegalArgumentException("A journal needs at least two entries");
        }
        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;
        for (Leg leg : legs) {
            if (!Money.isPositive(leg.amount())) {
                throw new IllegalArgumentException("Journal amounts must be positive");
            }
            if (leg.amount().stripTrailingZeros().scale() > 2) {
                throw new IllegalArgumentException("Journal amounts have at most 2 decimals");
            }
            if (leg.direction() == Direction.DEBIT) debits = debits.add(leg.amount());
            else credits = credits.add(leg.amount());
        }
        if (debits.compareTo(credits) != 0) {
            throw new IllegalArgumentException("Unbalanced journal: debits " + debits + " != credits " + credits);
        }
    }

    // ----- the six journals of the system -----

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> recordIncome(UUID userId, UUID incomeId, BigDecimal amount) {
        return post("INCOME:" + incomeId, JournalType.INCOME_RECEIVED, userId, "Simulated salary received", null,
                List.of(Leg.debit(LedgerAccount.INCOME_CLEARING_ID, amount), Leg.credit(spendable(userId), amount)));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> allocateToPortfolio(UUID userId, UUID allocationId, UUID portfolioId, BigDecimal amount) {
        return post("PORTFOLIO_ALLOCATION:" + allocationId, JournalType.PORTFOLIO_ALLOCATION, userId,
                "Allocation to portfolio", null,
                List.of(Leg.debit(spendable(userId), amount), Leg.credit(portfolioAccount(portfolioId), amount)));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> reserveForPayment(UUID userId, UUID paymentId, int generation, BigDecimal amount) {
        return post("PAYMENT_RESERVE:" + paymentId + ":" + generation, JournalType.PAYMENT_RESERVED, userId,
                "Funds reserved for external payment", null,
                List.of(Leg.debit(spendable(userId), amount), Leg.credit(reserved(userId), amount)));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> settlePayment(UUID userId, UUID paymentId, BigDecimal amount) {
        return post("PAYMENT_SETTLED:" + paymentId, JournalType.PAYMENT_SETTLED, userId,
                "External payment confirmed", null,
                List.of(Leg.debit(reserved(userId), amount), Leg.credit(LedgerAccount.EXTERNAL_CLEARING_ID, amount)));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> releasePayment(UUID userId, UUID paymentId, int generation, BigDecimal amount, String why) {
        return post("PAYMENT_RELEASED:" + paymentId + ":" + generation, JournalType.PAYMENT_RELEASED, userId,
                "Reserved funds returned to spendable: " + why, null,
                List.of(Leg.debit(reserved(userId), amount), Leg.credit(spendable(userId), amount)));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<UUID> reversePayment(UUID userId, UUID paymentId, BigDecimal amount) {
        UUID settled = transactions.findBySourceKey("PAYMENT_SETTLED:" + paymentId)
                .orElseThrow(() -> new BusinessRuleException("NOT_SETTLED", "Payment has no settlement to reverse"))
                .getId();
        return post("PAYMENT_REVERSED:" + paymentId, JournalType.PAYMENT_REVERSED, userId,
                "Settled payment reversed by provider", settled,
                List.of(Leg.debit(LedgerAccount.EXTERNAL_CLEARING_ID, amount), Leg.credit(spendable(userId), amount)));
    }

    // ----- reads -----

    @Transactional(readOnly = true)
    public BalanceSummary balances(UUID userId) {
        BigDecimal income = transactions.sumCredits(userId, JournalType.INCOME_RECEIVED);
        BigDecimal spendable = accounts.sumBalance(userId, AccountType.SPENDABLE);
        BigDecimal reserved = accounts.sumBalance(userId, AccountType.RESERVED);
        BigDecimal portfolios = accounts.sumBalance(userId, AccountType.PORTFOLIO);
        BigDecimal allocated = income.subtract(spendable);
        BigDecimal paidOut = allocated.subtract(reserved).subtract(portfolios);
        return new BalanceSummary(Money.CURRENCY, scale(income), scale(allocated), scale(spendable), scale(reserved),
                scale(portfolios), scale(paidOut));
    }

    @Transactional(readOnly = true)
    public TrialBalance trialBalance() {
        BigDecimal d = entries.totalDebits();
        BigDecimal c = entries.totalCredits();
        BigDecimal accountSum = jdbc.queryForObject("SELECT COALESCE(SUM(balance),0) FROM ledger_accounts", BigDecimal.class);
        return new TrialBalance(scale(d), scale(c), d.compareTo(c) == 0 && accountSum.signum() == 0, scale(accountSum));
    }

    public record TrialBalance(
            @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
            BigDecimal totalDebits,
            @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
            BigDecimal totalCredits,
            boolean balanced,
            @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
            BigDecimal sumOfAccountBalances) {}

    @Transactional(readOnly = true)
    public BigDecimal portfolioBalance(UUID portfolioId) {
        return accounts.findByPortfolioId(portfolioId).map(LedgerAccount::getBalance).orElse(Money.ZERO);
    }

    public UUID spendable(UUID userId) {
        return accountOf(userId, AccountType.SPENDABLE);
    }

    public UUID reserved(UUID userId) {
        return accountOf(userId, AccountType.RESERVED);
    }

    public UUID portfolioAccount(UUID portfolioId) {
        return accounts.findIdByPortfolioId(portfolioId)
                .orElseThrow(() -> new IllegalStateException("No ledger account for portfolio " + portfolioId));
    }

    private UUID accountOf(UUID userId, AccountType type) {
        return accounts.findIdByUserIdAndType(userId, type)
                .orElseThrow(() -> new IllegalStateException("No " + type + " account for user " + userId));
    }

    private static BigDecimal scale(BigDecimal v) {
        return v.setScale(2);
    }
}
