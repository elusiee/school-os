package com.empuci.schoolmgt.feature.subscription.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** School-facing subscription endpoints. All tenant/branch context is applied by the shared client. */
class SubscriptionApi(private val client: AuthenticatedSchoolApiClient) {

    private suspend fun get(path: String, scope: SchoolRequestScope): String =
        client.get(path, scope).bodyAsText()

    private suspend fun send(path: String, body: kotlinx.serialization.json.JsonObject): String =
        client.request(path, HttpMethod.Post, SchoolRequestScope.ORGANIZATION) {
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }.bodyAsText()

    suspend fun current(): TenantSubscription? {
        val raw = get("/subscription/current", SchoolRequestScope.ORGANIZATION)
        return if (raw.isBlank() || raw == "null") null else subscription(jsonObject(raw))
    }

    suspend fun plans(): List<SubscriptionPlan> =
        jsonArray(get("/subscription/plans", SchoolRequestScope.ORGANIZATION)).map(::plan)

    suspend fun resources(): List<PlanResource> =
        jsonArray(get("/subscription/resources", SchoolRequestScope.ORGANIZATION)).map(::resource)

    suspend fun payments(): List<SubscriptionPayment> =
        jsonArray(get("/subscription/payments", SchoolRequestScope.ORGANIZATION)).map(::payment)

    suspend fun providers(): Map<String, String> = buildMap {
        jsonObject(get("/subscription/providers", SchoolRequestScope.ORGANIZATION)).forEach { (key, value) ->
            put(key, value.toString().trim('"'))
        }
    }

    suspend fun checkout(planId: String, months: Int, providerCode: String?, email: String?): CheckoutSession =
        checkoutSession(jsonObject(send("/subscription/checkout", buildJsonObject {
            put("planId", planId)
            put("durationMonths", months)
            providerCode?.takeIf { it.isNotBlank() }?.let { put("providerCode", it) }
            email?.takeIf { it.isNotBlank() }?.let { put("billingEmail", it) }
        })))

    /** Backend fallback when a webhook is missed; safe to call for a PENDING payment. */
    suspend fun verify(reference: String) {
        val safe = reference.filter { it.isLetterOrDigit() || it in "-_" }
        require(safe == reference && reference.isNotBlank()) { "Invalid payment reference" }
        send("/subscription/payments/$safe/verify", buildJsonObject { })
    }
}
