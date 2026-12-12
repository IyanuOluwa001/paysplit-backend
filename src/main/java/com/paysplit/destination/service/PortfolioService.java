package com.paysplit.destination.service;

import com.paysplit.audit.service.AuditAction;
import com.paysplit.audit.service.AuditService;
import com.paysplit.common.BusinessRuleException;
import com.paysplit.common.IdempotencyService;
import com.paysplit.common.NotFoundException;
import com.paysplit.destination.dto.PortfolioResponse;
import com.paysplit.destination.entity.Portfolio;
import com.paysplit.destination.repository.PortfolioRepository;
import com.paysplit.ledger.service.LedgerService;
import java.time.Clock;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PortfolioService {
    private final PortfolioRepository portfolios;
    private final LedgerService ledger;
    private final AuditService audit;
    private final IdempotencyService idempotency;
    private final Clock clock;

    public PortfolioService(PortfolioRepository portfolios, LedgerService ledger, AuditService audit,
                            IdempotencyService idempotency, Clock clock) {
        this.portfolios = portfolios;
        this.ledger = ledger;
        this.audit = audit;
        this.idempotency = idempotency;
        this.clock = clock;
    }

    @Transactional
    public PortfolioResponse create(UUID userId, String name, String idempotencyKey) {
        String clean = name.trim();
        UUID id = idempotency.execute(userId, "portfolio.create", idempotencyKey, clean, () -> {
            if (portfolios.existsByUserIdAndName(userId, clean)) {
                throw new BusinessRuleException(HttpStatus.CONFLICT, "PORTFOLIO_EXISTS", "You already have a portfolio with this name");
            }
            Portfolio p = portfolios.saveAndFlush(new Portfolio(userId, clean, clock.instant()));
            ledger.openPortfolioAccount(userId, p.getId());
            audit.record(userId, AuditAction.PORTFOLIO_CREATED, "PORTFOLIO", p.getId(), null);
            return p.getId();
        });
        return toResponse(get(userId, id));
    }

    @Transactional(readOnly = true)
    public Portfolio get(UUID userId, UUID id) {
        return portfolios.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Portfolio"));
    }

    @Transactional(readOnly = true)
    public Page<PortfolioResponse> list(UUID userId, Pageable pageable) {
        return portfolios.findByUserId(userId, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public PortfolioResponse toResponse(Portfolio p) {
        return new PortfolioResponse(p.getId(), p.getName(), ledger.portfolioBalance(p.getId()), p.getCreatedAt());
    }
}
