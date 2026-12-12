package com.paysplit.splitengine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SplitEngineTest {
    private final SplitEngine engine = new SplitEngine();

    private static BigDecimal m(String s) {
        return new BigDecimal(s);
    }

    @Test
    void workedExample600k() {
        SplitResult r = engine.split(m("600000.00"), List.of(
                SplitRule.fixed("savings", "200000"), SplitRule.fixed("mother", "100000"),
                SplitRule.fixed("brother", "50000"), SplitRule.percentage("invest", "10")));
        assertEquals(SplitOutcome.ALLOCATED, r.outcome());
        assertEquals(0, r.totalAllocated().compareTo(m("410000")));
        assertEquals(0, r.unallocated().compareTo(m("190000")));
        assertEquals(0, r.shares().get(3).amount().compareTo(m("60000")));
        assertEquals(4, r.shares().size());
    }

    @Test
    void percentageIsOfGrossAndRoundsDown() {
        // 33.3333% of 100.01 = 33.3366... -> 33.33 (down), never 33.34
        SplitResult r = engine.split(m("100.01"), List.of(SplitRule.percentage("a", "33.3333"),
                SplitRule.fixed("b", "50.00")));
        assertEquals(m("33.33"), r.shares().get(0).amount());
        assertEquals(m("16.68"), r.unallocated());
    }

    @Test
    void fixedOnlyAndPercentageOnly() {
        assertEquals(m("100.00"), engine.split(m("100"), List.of(SplitRule.fixed("a", "100"))).totalAllocated());
        SplitResult p = engine.split(m("1000"), List.of(SplitRule.percentage("a", "25"), SplitRule.percentage("b", "75")));
        assertEquals(m("1000.00"), p.totalAllocated());
        assertEquals(m("0.00"), p.unallocated());
    }

    @Test
    void overAllocationAllocatesNothing() {
        SplitResult r = engine.split(m("100000"), List.of(SplitRule.fixed("a", "80000"), SplitRule.percentage("b", "30")));
        assertEquals(SplitOutcome.OVER_ALLOCATED, r.outcome());
        assertTrue(r.shares().isEmpty());
        assertEquals(m("0.00"), r.totalAllocated());
        assertEquals(m("100000.00"), r.unallocated());
        assertEquals(m("110000.00"), r.requested());
    }

    @Test
    void noActiveRulesKeepsEverythingSpendable() {
        SplitResult r = engine.split(m("5000"), List.of(SplitRule.fixed("a", "100").inactive()));
        assertEquals(SplitOutcome.NO_ACTIVE_RULES, r.outcome());
        assertEquals(ExclusionReason.INACTIVE, r.shares().get(0).exclusion());
        assertEquals(m("5000.00"), r.unallocated());
        assertEquals(SplitOutcome.NO_ACTIVE_RULES, engine.split(m("1"), List.of()).outcome());
    }

    @Test
    void zeroValueShareIsRecordedAndSkipped() {
        SplitResult r = engine.split(m("1.00"), List.of(SplitRule.percentage("tiny", "0.0001"), SplitRule.fixed("b", "0.50")));
        assertEquals(ExclusionReason.ZERO_AMOUNT, r.shares().get(0).exclusion());
        assertEquals(m("0.00"), r.shares().get(0).amount());
        assertEquals(m("0.50"), r.totalAllocated());
    }

    @Test
    void invalidInputIsRejectedNotRounded() {
        assertThrows(InvalidSplitInputException.class, () -> engine.split(m("0"), List.of()));
        assertThrows(InvalidSplitInputException.class, () -> engine.split(m("-5"), List.of()));
        assertThrows(InvalidSplitInputException.class, () -> engine.split(m("10.001"), List.of()));
        assertThrows(InvalidSplitInputException.class, () -> engine.split(m("10"), List.of(SplitRule.fixed("a", "1.005"))));
        assertThrows(InvalidSplitInputException.class, () -> engine.split(m("10"), List.of(SplitRule.percentage("a", "10.00001"))));
        assertThrows(InvalidSplitInputException.class, () -> engine.split(m("10"), List.of(SplitRule.percentage("a", "100.01"))));
        assertThrows(InvalidSplitInputException.class, () -> engine.split(m("10"),
                List.of(SplitRule.percentage("a", "60"), SplitRule.percentage("b", "41"))));
        assertThrows(InvalidSplitInputException.class, () -> engine.split(m("10"),
                List.of(new SplitRule("x", ValueType.FIXED, m("1"), m("1"), true))));
    }

    @Test
    void exactFullAllocation() {
        SplitResult r = engine.split(m("300"), List.of(SplitRule.fixed("a", "200"), SplitRule.fixed("b", "100")));
        assertEquals(SplitOutcome.ALLOCATED, r.outcome());
        assertEquals(m("0.00"), r.unallocated());
    }

    @Test
    void moneyIsConservedFor5000RandomSplits() {
        Random random = new Random(42);
        for (int i = 0; i < 5000; i++) {
            BigDecimal income = BigDecimal.valueOf(random.nextInt(10_000_000) + 1, 2);
            List<SplitRule> rules = new ArrayList<>();
            BigDecimal pctLeft = m("100");
            int n = random.nextInt(6);
            for (int j = 0; j < n; j++) {
                if (random.nextBoolean()) {
                    rules.add(SplitRule.fixed("f" + j, BigDecimal.valueOf(random.nextInt(2_000_000) + 1, 2).toPlainString()));
                } else if (pctLeft.compareTo(m("0.0001")) > 0) {
                    BigDecimal p = pctLeft.multiply(BigDecimal.valueOf(random.nextDouble())).setScale(4, RoundingMode.DOWN);
                    if (p.signum() > 0) {
                        rules.add(SplitRule.percentage("p" + j, p.toPlainString()));
                        pctLeft = pctLeft.subtract(p);
                    }
                }
            }
            SplitResult r = engine.split(income, rules);
            BigDecimal sum = r.shares().stream().map(Share::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, sum.compareTo(r.totalAllocated()), "sum of shares");
            assertEquals(0, r.totalAllocated().add(r.unallocated()).compareTo(income), "conservation");
            assertTrue(r.unallocated().signum() >= 0, "never over-allocate");
        }
    }
}
