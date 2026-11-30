package com.empuci.schoolmgt.feature.subscription.domain

import com.empuci.schoolmgt.feature.subscription.data.*

interface SubscriptionRepository {
    suspend fun current(): TenantSubscription?
    suspend fun plans(): List<SubscriptionPlan>
    suspend fun resources(): List<PlanResource>
    suspend fun payments(): List<SubscriptionPayment>
    suspend fun providers(): Map<String, String>
    suspend fun checkout(planId: String, months: Int, providerCode: String?, email: String?): CheckoutSession
    suspend fun verify(reference: String)
}

class SubscriptionRepositoryImpl(private val api: SubscriptionApi) : SubscriptionRepository {
    override suspend fun current() = api.current()
    override suspend fun plans() = api.plans()
    override suspend fun resources() = api.resources()
    override suspend fun payments() = api.payments()
    override suspend fun providers() = api.providers()
    override suspend fun checkout(planId: String, months: Int, providerCode: String?, email: String?) =
        api.checkout(planId, months, providerCode, email)
    override suspend fun verify(reference: String) = api.verify(reference)
}
