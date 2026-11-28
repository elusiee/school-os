package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionAnalyticsResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionAnalyticsResponse.CurrencyAmount;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionAnalyticsResponse.PlanCount;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionInstalmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Aggregates subscription lifecycle and payment figures on the server so the
 * admin dashboard can render a single response instead of fetching every
 * ledger row into the browser.
 *
 * <p>Status buckets are mutually exclusive: {@code totalActive} counts rows
 * whose status is ACTIVE, while {@code activeTrials} counts rows whose status
 * is TRIAL. {@code trialsEndingSoon} is the subset of those trials whose
 * {@code trialEndsAt} falls between now and seven days from now (inclusive,
 * never in the past).
 */
@Service
@RequiredArgsConstructor
public class PlatformSubscriptionAnalyticsService {

    private static final String ACTIVE = "ACTIVE";
    private static final String TRIAL = "TRIAL";
    private static final String EXPIRED = "EXPIRED";
    private static final String SUSPENDED = "SUSPENDED";
    private static final String PAST_DUE = "PAST_DUE";
    private static final String SUCCESS = "SUCCESS";
    private static final String PENDING = "PENDING";

    private final SubscriptionRepository subscriptionRepository;
    private final PaymentRepository paymentRepository;
    private final SubscriptionInstalmentRepository instalmentRepository;

    @Transactional(readOnly = true, transactionManager = "adminTransactionManager")
    public PlatformSubscriptionAnalyticsResponse getAnalytics() {
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime trialsEndingSoonBefore = now.plusDays(7);

        // All figures are aggregated by the database; no full-table scans into Java.
        Map<String, Long> statusCounts = new HashMap<>();
        for (Object[] row : subscriptionRepository.countByStatus()) {
            if (row[0] != null && row[1] != null) {
                statusCounts.merge(String.valueOf(row[0]).toUpperCase(java.util.Locale.ROOT),
                        ((Number) row[1]).longValue(), Long::sum);
            }
        }
        long totalActive = statusCounts.getOrDefault(ACTIVE, 0L);
        long activeTrials = statusCounts.getOrDefault(TRIAL, 0L);
        long expired = statusCounts.getOrDefault(EXPIRED, 0L);
        long suspended = statusCounts.getOrDefault(SUSPENDED, 0L);
        long pastDue = statusCounts.getOrDefault(PAST_DUE, 0L);
        long trialsEndingSoon = subscriptionRepository.countTrialsEndingSoon(now, trialsEndingSoonBefore);

        long pendingPayments = paymentRepository.countByStatus(PENDING);
        Map<String, BigDecimal> revenueByCurrency = new HashMap<>();
        for (Object[] row : paymentRepository.sumSuccessfulByCurrency()) {
            if (row[0] != null && row[1] != null) {
                // Key by the stored ISO currency: NGN and USD must never be merged.
                revenueByCurrency.put(String.valueOf(row[0]), (BigDecimal) row[1]);
            }
        }

        // An instalment past its due date remains overdue after the scheduler flips
        // a PENDING row to FAILED, as long as it is still unpaid.
        long overdueInstalments = instalmentRepository.countUnpaidOverdue(now);

        List<PlanCount> planCounts = new java.util.ArrayList<>();
        for (Object[] row : subscriptionRepository.countByPlan()) {
            if (row[2] != null) {
                planCounts.add(new PlanCount(
                        row[0] == null ? null : (UUID) row[0],
                        row[1] == null ? null : String.valueOf(row[1]),
                        ((Number) row[2]).longValue()));
            }
        }
        planCounts.sort(Comparator.comparingLong(PlanCount::count).reversed()
                .thenComparing(count -> String.valueOf(count.planId())));

        List<CurrencyAmount> currencyAmounts = revenueByCurrency.entrySet().stream()
                .map(entry -> new CurrencyAmount(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparing(amount -> String.valueOf(amount.currency())))
                .toList();

        return new PlatformSubscriptionAnalyticsResponse(
                totalActive,
                activeTrials,
                trialsEndingSoon,
                expired,
                suspended,
                pastDue,
                pendingPayments,
                overdueInstalments,
                planCounts,
                currencyAmounts
        );
    }
}
