package com.empuci.school_mgt_system.modules.admin.controller;

import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionAnalyticsResponse;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionAnalyticsResponse.CurrencyAmount;
import com.empuci.school_mgt_system.modules.admin.dto.response.PlatformSubscriptionAnalyticsResponse.PlanCount;
import com.empuci.school_mgt_system.modules.admin.service.PlatformSubscriptionAnalyticsService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Standalone MVC test: the {@code /api/v1/admin} prefix is applied globally by
 * WebConfig, so the controller-local path checked here is
 * {@code /subscription-analytics}.
 */
class PlatformSubscriptionAnalyticsControllerTest {

    private final PlatformSubscriptionAnalyticsService service = mock(PlatformSubscriptionAnalyticsService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new PlatformSubscriptionAnalyticsController(service))
            .build();

    @Test
    void getAnalyticsReturnsAggregatedJson() throws Exception {
        UUID planId = UUID.randomUUID();
        when(service.getAnalytics()).thenReturn(new PlatformSubscriptionAnalyticsResponse(
                3, 2, 1, 4, 5, 6, 7, 8,
                List.of(new PlanCount(planId, "Growth", 3)),
                List.of(new CurrencyAmount("NGN", new BigDecimal("150.50")))));

        mockMvc.perform(get("/subscription-analytics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalActive").value(3))
                .andExpect(jsonPath("$.activeTrials").value(2))
                .andExpect(jsonPath("$.trialsEndingSoon").value(1))
                .andExpect(jsonPath("$.expired").value(4))
                .andExpect(jsonPath("$.suspended").value(5))
                .andExpect(jsonPath("$.pastDue").value(6))
                .andExpect(jsonPath("$.pendingPayments").value(7))
                .andExpect(jsonPath("$.overdueInstalments").value(8))
                .andExpect(jsonPath("$.subscriptionsByPlan[0].planId").value(planId.toString()))
                .andExpect(jsonPath("$.subscriptionsByPlan[0].planName").value("Growth"))
                .andExpect(jsonPath("$.subscriptionsByPlan[0].count").value(3))
                .andExpect(jsonPath("$.revenueByCurrency[0].currency").value("NGN"))
                .andExpect(jsonPath("$.revenueByCurrency[0].amount").value(150.50));
    }

    @Test
    void controllerRequiresSubscriptionViewAuthority() {
        assertThat(PlatformSubscriptionAnalyticsController.class
                .getAnnotation(RequestMapping.class).value()).containsExactly("/subscription-analytics");
        assertThat(PlatformSubscriptionAnalyticsController.class
                .getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('SUBSCRIPTION_VIEW')");
    }
}
