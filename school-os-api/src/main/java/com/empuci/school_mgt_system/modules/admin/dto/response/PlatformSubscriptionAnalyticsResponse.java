package com.empuci.school_mgt_system.modules.admin.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Pre-aggregated subscription/payment metrics for the admin dashboard.
 *
 * <p>Every value is computed from persisted rows; no client-side download of
 * individual subscription or payment records is required. Currencies are kept
 * separate and are never converted or combined.
 */
public record PlatformSubscriptionAnalyticsResponse(
        long totalActive,
        long activeTrials,
        long trialsEndingSoon,
        long expired,
        long suspended,
        long pastDue,
        long pendingPayments,
        long overdueInstalments,
        List<PlanCount> subscriptionsByPlan,
        List<CurrencyAmount> revenueByCurrency
) {

    /** Number of subscriptions attached to a single plan. */
    public record PlanCount(UUID planId, String planName, long count) {}

    /** Sum of successful payments in one currency. */
    public record CurrencyAmount(String currency, BigDecimal amount) {}
}
