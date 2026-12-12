package com.paysplit.destination.service;

import com.paysplit.audit.service.AuditAction;
import com.paysplit.audit.service.AuditService;
import com.paysplit.common.BusinessRuleException;
import com.paysplit.common.IdempotencyService;
import com.paysplit.common.NotFoundException;
import com.paysplit.destination.dto.CreateDestinationRequest;
import com.paysplit.destination.dto.PreviewResponse;
import com.paysplit.destination.dto.TargetRequest;
import com.paysplit.destination.dto.UpdateDestinationRequest;
import com.paysplit.destination.entity.Destination;
import com.paysplit.destination.entity.DestinationStatus;
import com.paysplit.destination.entity.TargetKind;
import com.paysplit.destination.repository.DestinationRepository;
import com.paysplit.splitengine.InvalidSplitInputException;
import com.paysplit.splitengine.Share;
import com.paysplit.splitengine.SplitEngine;
import com.paysplit.splitengine.SplitResult;
import com.paysplit.splitengine.ValueType;
import com.paysplit.user.service.UserService;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owner-scoped CRUD for destinations. Every lookup includes the authenticated user's id, so another
 * user's destination is indistinguishable from a missing one (404).
 */
@Service
public class DestinationService {
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final DestinationRepository destinations;
    private final PortfolioService portfolios;
    private final UserService users;
    private final AccountCrypto crypto;
    private final AuditService audit;
    private final IdempotencyService idempotency;
    private final SplitEngine engine = new SplitEngine();
    private final Clock clock;

    public DestinationService(DestinationRepository destinations, PortfolioService portfolios, UserService users,
                              AccountCrypto crypto, AuditService audit, IdempotencyService idempotency, Clock clock) {
        this.destinations = destinations;
        this.portfolios = portfolios;
        this.users = users;
        this.crypto = crypto;
        this.audit = audit;
        this.idempotency = idempotency;
        this.clock = clock;
    }

    @Transactional
    public Destination create(UUID userId, CreateDestinationRequest req, String idempotencyKey) {
        UUID id = idempotency.execute(userId, "destination.create", idempotencyKey, fingerprint(req), () -> {
            users.lock(userId); // serialise destination changes per user (percentage total check)
            Destination d = new Destination(userId, req.type().trim(), req.priority() == null ? 100 : req.priority(),
                    clock.instant());
            d.setValue(req.valueType(), checkedValue(req.valueType(), req.value()));
            applyTarget(userId, d, req.target(), null);
            destinations.saveAndFlush(d);
            checkPercentageTotal(userId);
            audit.record(userId, AuditAction.DESTINATION_CREATED, "DESTINATION", d.getId(), describe(d));
            return d.getId();
        });
        return get(userId, id);
    }

    @Transactional(readOnly = true)
    public Destination get(UUID userId, UUID id) {
        return destinations.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Destination"));
    }

    @Transactional(readOnly = true)
    public Page<Destination> list(UUID userId, DestinationStatus status, Pageable pageable) {
        return status == null ? destinations.findByUserId(userId, pageable)
                : destinations.findByUserIdAndStatus(userId, status, pageable);
    }

    @Transactional
    public Destination update(UUID userId, UUID id, UpdateDestinationRequest req) {
        users.lock(userId);
        Destination d = get(userId, id);
        if ((req.valueType() == null) != (req.value() == null)) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "VALUE_TYPE_AND_VALUE_TOGETHER",
                    "valueType and value must be sent together");
        }
        if (req.type() != null) d.relabel(req.type().trim());
        if (req.valueType() != null) d.setValue(req.valueType(), checkedValue(req.valueType(), req.value()));
        if (req.priority() != null) d.setPriority(req.priority());
        if (req.target() != null) applyTarget(userId, d, req.target(), d.getId());
        d.touch(clock.instant());
        destinations.saveAndFlush(d);
        checkPercentageTotal(userId);
        audit.record(userId, AuditAction.DESTINATION_UPDATED, "DESTINATION", id, describe(d));
        return d;
    }

    @Transactional
    public Destination setStatus(UUID userId, UUID id, DestinationStatus status) {
        users.lock(userId);
        Destination d = get(userId, id);
        if (d.getStatus() != status) {
            d.setStatus(status);
            d.touch(clock.instant());
            destinations.saveAndFlush(d);
            checkPercentageTotal(userId);
            audit.record(userId, status == DestinationStatus.ACTIVE ? AuditAction.DESTINATION_ACTIVATED
                    : AuditAction.DESTINATION_DEACTIVATED, "DESTINATION", id, null);
        }
        return d;
    }

    /** Runs the real engine on a hypothetical salary. No side effects. */
    @Transactional(readOnly = true)
    public PreviewResponse preview(UUID userId, BigDecimal salary) {
        List<Destination> all = destinations.findByUserIdOrderByPriorityAscCreatedAtAsc(userId);
        Map<String, Destination> byId = all.stream().collect(Collectors.toMap(d -> d.getId().toString(), Function.identity()));
        SplitResult r;
        try {
            r = engine.split(salary, all.stream().map(Destination::toRule).toList());
        } catch (InvalidSplitInputException e) {
            throw new BusinessRuleException("INVALID_SPLIT_INPUT", e.getMessage());
        }
        List<Share> shares = r.shares();
        return new PreviewResponse(r.outcome(), r.income(), r.totalAllocated(), r.unallocated(), r.requested(),
                shares.stream().map(s -> new PreviewResponse.Line(UUID.fromString(s.rule().id()),
                        byId.get(s.rule().id()).getTypeLabel(), s.amount(),
                        s.exclusion() == null ? null : s.exclusion().name())).toList());
    }

    /** Active destinations in priority order, read in the caller's transaction (used by the execution module). */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.MANDATORY)
    public List<Destination> allForExecution(UUID userId) {
        return destinations.findByUserIdOrderByPriorityAscCreatedAtAsc(userId);
    }

    @Transactional(readOnly = true)
    public boolean isActive(UUID destinationId) {
        return destinations.findById(destinationId).map(Destination::isActive).orElse(false);
    }

    private void applyTarget(UUID userId, Destination d, TargetRequest t, UUID selfId) {
        if (t.kind() == TargetKind.PAYSPLIT_PORTFOLIO) {
            if (t.portfolioId() == null || t.accountNumber() != null || t.institutionCode() != null) {
                throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_TARGET",
                        "A PAYSPLIT_PORTFOLIO target needs portfolioId and no bank details");
            }
            portfolios.get(userId, t.portfolioId()); // 404 if not the user's portfolio
            d.targetPortfolio(t.portfolioId());
        } else {
            if (t.accountNumber() == null || t.institutionCode() == null || t.portfolioId() != null) {
                throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_TARGET",
                        "An EXTERNAL_ACCOUNT target needs institutionCode and accountNumber, and no portfolioId");
            }
            String hash = crypto.blindIndex(t.institutionCode(), t.accountNumber());
            boolean sameAsBefore = selfId != null && hash.equals(d.getAccountHash());
            if (!sameAsBefore && destinations.existsByUserIdAndAccountHash(userId, hash)) {
                throw new BusinessRuleException(HttpStatus.CONFLICT, "DUPLICATE_EXTERNAL_ACCOUNT",
                        "You already have a destination for this bank account");
            }
            String name = t.accountName() == null ? null : t.accountName().trim();
            d.targetExternal(t.institutionCode(), crypto.encrypt(t.accountNumber()), hash,
                    t.accountNumber().substring(t.accountNumber().length() - 4), name);
        }
    }

    private static BigDecimal checkedValue(ValueType type, BigDecimal value) {
        if (value.signum() <= 0) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_VALUE", "value must be greater than zero");
        }
        int scale = value.stripTrailingZeros().scale();
        if (type == ValueType.FIXED) {
            if (scale > 2) {
                throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_VALUE",
                        "A cash amount has at most 2 decimal places (it is rejected, not rounded)");
            }
            return value.setScale(2);
        }
        if (scale > 4 || value.compareTo(HUNDRED) > 0) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST, "INVALID_VALUE",
                    "A percentage is above 0, at most 100, with at most 4 decimal places");
        }
        return value.setScale(4);
    }

    /** Fixed totals cannot be checked until income is known, but percentages can: at most 100 in total. */
    private void checkPercentageTotal(UUID userId) {
        BigDecimal total = destinations.findByUserIdAndStatus(userId, DestinationStatus.ACTIVE).stream()
                .map(Destination::getPercentage).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(HUNDRED) > 0) {
            throw new BusinessRuleException("PERCENTAGE_TOTAL_EXCEEDED",
                    "Active percentage destinations would total " + total.stripTrailingZeros().toPlainString()
                            + "%, the maximum is 100%");
        }
    }

    private static String fingerprint(CreateDestinationRequest r) {
        TargetRequest t = r.target();
        return String.join("|", r.type(), String.valueOf(r.valueType()), r.value().stripTrailingZeros().toPlainString(),
                String.valueOf(t.kind()), String.valueOf(t.institutionCode()), String.valueOf(t.accountNumber()),
                String.valueOf(t.portfolioId()), String.valueOf(r.priority()));
    }

    private static String describe(Destination d) {
        return d.getValueType() + " " + (d.getValueType() == ValueType.FIXED ? d.getFixedAmount() : d.getPercentage() + "%")
                + " -> " + d.getTargetKind()
                + (d.getAccountLast4() != null ? " ******" + d.getAccountLast4() : "")
                + (d.getPortfolioId() != null ? " portfolio " + d.getPortfolioId() : "");
    }
}
