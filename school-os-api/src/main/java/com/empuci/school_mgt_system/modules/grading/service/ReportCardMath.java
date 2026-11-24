package com.empuci.school_mgt_system.modules.grading.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Exact decimal calculations; no floating-point score arithmetic. */
public final class ReportCardMath {
    private ReportCardMath() {}
    public static BigDecimal weightedContribution(BigDecimal earned, BigDecimal maximum, BigDecimal weight) {
        if (earned == null || maximum == null || weight == null || maximum.signum() <= 0
                || earned.signum() < 0 || earned.compareTo(maximum) > 0 || weight.signum() < 0 || weight.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("Invalid component");
        }
        return earned.multiply(weight).divide(maximum, 12, RoundingMode.HALF_UP);
    }
    public static <K> Map<K, BigDecimal> roundSubjectTotals(Map<K, BigDecimal> totals) {
        Map<K, BigDecimal> result = new LinkedHashMap<>();
        totals.forEach((key, value) -> result.put(key, value.setScale(2, RoundingMode.HALF_UP)));
        return result;
    }
    public static BigDecimal total(Collection<BigDecimal> subjectTotals) {
        return subjectTotals.stream().reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }
    public static BigDecimal average(Collection<BigDecimal> subjectTotals) {
        if (subjectTotals.isEmpty()) throw new IllegalArgumentException("No scored subjects");
        return total(subjectTotals).divide(BigDecimal.valueOf(subjectTotals.size()), 2, RoundingMode.HALF_UP);
    }
    public static List<Integer> competitionRanks(List<BigDecimal> descendingAverages) {
        List<Integer> ranks = new ArrayList<>();
        BigDecimal previous = null;
        int rank = 0;
        for (int i = 0; i < descendingAverages.size(); i++) {
            BigDecimal value = descendingAverages.get(i);
            if (value == null) { ranks.add(null); continue; }
            if (previous == null || value.compareTo(previous) != 0) rank = i + 1;
            ranks.add(rank);
            previous = value;
        }
        return ranks;
    }
}
