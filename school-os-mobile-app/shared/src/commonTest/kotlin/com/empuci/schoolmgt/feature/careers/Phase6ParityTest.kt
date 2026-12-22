package com.empuci.schoolmgt.feature.careers

import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.feature.careers.data.CareerVacancyDto
import com.empuci.schoolmgt.feature.careers.data.CareersPage
import com.empuci.schoolmgt.feature.subscription.data.TenantSubscription
import com.empuci.schoolmgt.feature.subscription.presentation.SubscriptionState
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Phase6ParityTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun careersPageUsesItemsPaginationWrapper() {
        val raw = """
            {
              "items": [{ "id": "11111111-1111-1111-1111-111111111111", "title": "Math Teacher", "status": "PUBLISHED" }],
              "page": 0,
              "size": 20,
              "totalItems": 25,
              "totalPages": 2
            }
        """.trimIndent()
        val page = json.decodeFromString<CareersPage<CareerVacancyDto>>(raw)
        assertEquals(1, page.items.size)
        assertEquals("Math Teacher", page.items.first().title)
        assertTrue(page.hasMore)
    }

    @Test
    fun subscriptionErrorCodesAreClassifiedSeparatelyFromGeneric403() {
        val inactive = SchoolApiHttpException(403, code = "SUBSCRIPTION_INACTIVE")
        val notEntitled = SchoolApiHttpException(403, code = "FEATURE_NOT_ENTITLED")
        val limit = SchoolApiHttpException(409, code = "PLAN_LIMIT_REACHED")
        val rbac = SchoolApiHttpException(403, code = null)

        assertTrue(inactive.isSubscriptionError)
        assertTrue(notEntitled.isSubscriptionError)
        assertTrue(limit.isSubscriptionError)
        assertFalse(rbac.isSubscriptionError)
    }

    @Test
    fun subscriptionGateDoesNotLockOutOnNonOwner403() {
        val forbiddenNonOwner = SubscriptionState(checked = true, errorStatus = 403, errorCode = null)
        assertFalse(forbiddenNonOwner.explicitlyInactive)

        val inactiveCode = SubscriptionState(checked = true, errorStatus = 403, errorCode = "SUBSCRIPTION_INACTIVE")
        assertTrue(inactiveCode.explicitlyInactive)

        val inactivePayload = SubscriptionState(
            checked = true,
            current = TenantSubscription(
                id = "sub-1",
                planId = "plan-1",
                planName = "Standard",
                status = "EXPIRED",
                startDate = "2026-01-01",
                endDate = "2026-12-01",
                active = false
            )
        )
        assertTrue(inactivePayload.explicitlyInactive)
    }
}
