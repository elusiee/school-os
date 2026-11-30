package com.empuci.schoolmgt.feature.subscription.presentation

import com.empuci.schoolmgt.feature.subscription.data.SubscriptionPayment
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SubscriptionPollingTest {

    private fun payment(status: String) = SubscriptionPayment(
        id = "p", reference = "SUB-1", provider = "PAYSTACK", status = status,
        amount = "1000", currency = "NGN", checkoutUrl = null, createdAt = null, paidAt = null
    )

    @Test
    fun pendingPaymentsArePolledCaseInsensitively() {
        assertTrue(payment("PENDING").isPending())
        assertTrue(payment("pending").isPending())
    }

    @Test
    fun settledPaymentsStopPolling() {
        assertFalse(payment("SUCCESSFUL").isPending())
        assertFalse(payment("FAILED").isPending())
        assertFalse(payment("CANCELLED").isPending())
    }
}
