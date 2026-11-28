package com.empuci.school_mgt_system.modules.admin.service;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionAnalyticsResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionAnalyticsResponse.CurrencyAmount;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionAnalyticsResponse.PlanCount;
import com.empuci.school_mgt_system.modules.admin.repository.PaymentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionInstalmentRepository;
import com.empuci.school_mgt_system.modules.admin.repository.SubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Analytics must aggregate in the database, never by loading all ledger rows. */
class PlatformSubscriptionAnalyticsServiceTest {

    private static final UUID PLAN_ID = UUID.randomUUID();

    private final SubscriptionRepository subscriptionRepository = mock(SubscriptionRepository.class);
    private final PaymentRepository paymentRepository = mock(PaymentRepository.class);
    private final SubscriptionInstalmentRepository instalmentRepository = mock(SubscriptionInstalmentRepository.class);

    private PlatformSubscriptionAnalyticsService service;

    @BeforeEach
    void setUp() {
        service = new PlatformSubscriptionAnalyticsService(
                subscriptionRepository, paymentRepository, instalmentRepository);
        when(subscriptionRepository.countByStatus()).thenReturn(List.of());
        when(subscriptionRepository.countByPlan()).thenReturn(List.of());
        when(subscriptionRepository.countTrialsEndingSoon(any(), any())).thenReturn(0L);
        when(paymentRepository.countByStatus(any())).thenReturn(0L);
        when(paymentRepository.sumSuccessfulByCurrency()).thenReturn(List.of());
        when(instalmentRepository.countUnpaidOverdue(any())).thenReturn(0L);
    }

    @Test
    void countsEveryLifecycleStatusWithoutOverlappingBuckets() {
        when(subscriptionRepository.countByStatus()).thenReturn(List.of(
                new Object[]{"ACTIVE", 2L},
                new Object[]{"active", 1L},
                new Object[]{"TRIAL", 1L},
                new Object[]{"EXPIRED", 1L},
                new Object[]{"SUSPENDED", 1L},
                new Object[]{"PAST_DUE", 1L},
                new Object[]{"CANCELLED", 1L}));

        PlatformSubscriptionAnalyticsResponse result = service.getAnalytics();

        assertThat(result.totalActive()).isEqualTo(3);
        assertThat(result.activeTrials()).isEqualTo(1);
        assertThat(result.expired()).isEqualTo(1);
        assertThat(result.suspended()).isEqualTo(1);
        assertThat(result.pastDue()).isEqualTo(1);
    }

    @Test
    void trialsEndingSoonUsesTheDatabaseRangeQuery() {
        when(subscriptionRepository.countByStatus()).thenReturn(List.<Object[]>of(new Object[]{"TRIAL", 5L}));
        when(subscriptionRepository.countTrialsEndingSoon(any(), any())).thenReturn(2L);

        PlatformSubscriptionAnalyticsResponse result = service.getAnalytics();

        assertThat(result.activeTrials()).isEqualTo(5);
        assertThat(result.trialsEndingSoon()).isEqualTo(2);
        verify(subscriptionRepository).countTrialsEndingSoon(any(OffsetDateTime.class), any(OffsetDateTime.class));
    }

    @Test
    void sumsSuccessfulPaymentsPerCurrencyWithoutMixingCurrencies() {
        when(paymentRepository.countByStatus("PENDING")).thenReturn(1L);
        when(paymentRepository.sumSuccessfulByCurrency()).thenReturn(List.of(
                new Object[]{"NGN", new BigDecimal("150.50")},
                new Object[]{"USD", new BigDecimal("20.00")}));

        PlatformSubscriptionAnalyticsResponse result = service.getAnalytics();

        assertThat(result.pendingPayments()).isEqualTo(1);
        assertThat(result.revenueByCurrency()).containsExactly(
                new CurrencyAmount("NGN", new BigDecimal("150.50")),
                new CurrencyAmount("USD", new BigDecimal("20.00")));
    }

    @Test
    void groupsSubscriptionsByPlanAndCountsUnpaidOverdueInstalments() {
        UUID otherPlanId = UUID.randomUUID();
        when(subscriptionRepository.countByPlan()).thenReturn(List.of(
                new Object[]{PLAN_ID, "Growth", 2L},
                new Object[]{otherPlanId, "Starter", 1L}));
        when(instalmentRepository.countUnpaidOverdue(any())).thenReturn(2L);

        PlatformSubscriptionAnalyticsResponse result = service.getAnalytics();

        assertThat(result.subscriptionsByPlan()).containsExactly(
                new PlanCount(PLAN_ID, "Growth", 2),
                new PlanCount(otherPlanId, "Starter", 1));
        assertThat(result.overdueInstalments()).isEqualTo(2);
        verify(instalmentRepository).countUnpaidOverdue(any(OffsetDateTime.class));
    }
}
