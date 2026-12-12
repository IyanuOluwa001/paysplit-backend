package com.paysplit.splitengine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure, deterministic salary split. No Spring, no database, no clock: same input, same output.
 *
 * Rules (see fromHere.md section 8):
 *  - income and fixed amounts must have at most 2 decimals; they are rejected, never rounded;
 *  - a percentage is of the GROSS income and is rounded DOWN to the kobo, so we can never allocate more than received;
 *  - if the rules need more than the income, nothing is allocated (no silent scaling or dropping);
 *  - inactive and zero-value rules are reported with a reason, not silently dropped.
 */
public final class SplitEngine {
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final int MONEY_SCALE = 2;
    private static final int PERCENT_SCALE = 4;

    public SplitResult split(BigDecimal income, List<SplitRule> rules) {
        validateIncome(income);
        BigDecimal gross = income.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
        BigDecimal zero = BigDecimal.ZERO.setScale(MONEY_SCALE);

        List<Share> shares = new ArrayList<>();
        BigDecimal requested = zero;
        BigDecimal percentTotal = BigDecimal.ZERO;
        boolean anyActive = false;

        for (SplitRule rule : rules) {
            validateRule(rule);
            if (!rule.active()) {
                shares.add(new Share(rule, zero, ExclusionReason.INACTIVE));
                continue;
            }
            anyActive = true;
            BigDecimal amount;
            if (rule.valueType() == ValueType.FIXED) {
                amount = rule.fixedAmount().setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
            } else {
                percentTotal = percentTotal.add(rule.percentage());
                amount = gross.multiply(rule.percentage()).divide(HUNDRED, MONEY_SCALE, RoundingMode.DOWN);
            }
            requested = requested.add(amount);
            shares.add(amount.signum() == 0
                    ? new Share(rule, zero, ExclusionReason.ZERO_AMOUNT)
                    : new Share(rule, amount, null));
        }

        if (percentTotal.compareTo(HUNDRED) > 0) {
            throw new InvalidSplitInputException("Active percentages total " + percentTotal + "%, above 100%");
        }
        if (!anyActive) {
            return checked(new SplitResult(SplitOutcome.NO_ACTIVE_RULES, gross, List.copyOf(shares), zero, gross, zero));
        }
        if (requested.compareTo(gross) > 0) {
            return new SplitResult(SplitOutcome.OVER_ALLOCATED, gross, List.of(), zero, gross, requested);
        }
        return checked(new SplitResult(SplitOutcome.ALLOCATED, gross, List.copyOf(shares), requested,
                gross.subtract(requested), requested));
    }

    private static SplitResult checked(SplitResult r) {
        BigDecimal sum = r.shares().stream().map(Share::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(r.totalAllocated()) != 0
                || r.totalAllocated().add(r.unallocated()).compareTo(r.income()) != 0
                || r.unallocated().signum() < 0) {
            throw new IllegalStateException("Money conservation violated: " + r);
        }
        return r;
    }

    private static void validateIncome(BigDecimal income) {
        if (income == null || income.signum() <= 0) {
            throw new InvalidSplitInputException("Income must be greater than zero");
        }
        if (income.stripTrailingZeros().scale() > MONEY_SCALE) {
            throw new InvalidSplitInputException("Income must have at most 2 decimal places");
        }
    }

    private static void validateRule(SplitRule rule) {
        if (rule.valueType() == ValueType.FIXED) {
            BigDecimal a = rule.fixedAmount();
            if (a == null || rule.percentage() != null) {
                throw new InvalidSplitInputException("Rule " + rule.id() + ": FIXED needs a fixed amount only");
            }
            if (a.signum() <= 0) {
                throw new InvalidSplitInputException("Rule " + rule.id() + ": fixed amount must be positive");
            }
            if (a.stripTrailingZeros().scale() > MONEY_SCALE) {
                throw new InvalidSplitInputException("Rule " + rule.id() + ": fixed amount has more than 2 decimals");
            }
        } else {
            BigDecimal p = rule.percentage();
            if (p == null || rule.fixedAmount() != null) {
                throw new InvalidSplitInputException("Rule " + rule.id() + ": PERCENTAGE needs a percentage only");
            }
            if (p.signum() <= 0 || p.compareTo(HUNDRED) > 0) {
                throw new InvalidSplitInputException("Rule " + rule.id() + ": percentage must be above 0 and at most 100");
            }
            if (p.stripTrailingZeros().scale() > PERCENT_SCALE) {
                throw new InvalidSplitInputException("Rule " + rule.id() + ": percentage has more than 4 decimals");
            }
        }
    }
}
