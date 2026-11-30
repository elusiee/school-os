package com.empuci.schoolmgt.feature.subscription.data

import kotlinx.serialization.json.*

data class TenantSubscription(
    val id: String?,
    val status: String,
    val planId: String?,
    val planName: String?,
    val startDate: String?,
    val endDate: String?,
    val active: Boolean
)

data class SubscriptionPlan(
    val id: String,
    val name: String,
    val code: String?,
    val description: String?,
    val price: String?,
    val currency: String?,
    val billingInterval: String?
)

data class PlanResource(
    val code: String,
    val name: String,
    val type: String,
    val limit: Long?,
    val used: Long?,
    val remaining: Long?,
    val allowed: Boolean
)

data class SubscriptionPayment(
    val id: String,
    val reference: String,
    val provider: String,
    val status: String,
    val amount: String?,
    val currency: String?,
    val checkoutUrl: String?,
    val createdAt: String?,
    val paidAt: String?
)

data class CheckoutSession(
    val paymentId: String,
    val reference: String,
    val provider: String,
    val status: String,
    val checkoutUrl: String?,
    val amount: String?,
    val currency: String?
)

internal fun JsonObject.text(key: String): String? =
    (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull

internal fun JsonObject.number(key: String): Long? =
    (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toLongOrNull()

internal fun JsonObject.boolValue(key: String, fallback: Boolean = false): Boolean =
    (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull ?: fallback

internal fun subscription(row: JsonObject) = TenantSubscription(
    row.text("id"),
    row.text("status") ?: "NONE",
    row.text("planId"),
    row.text("planName"),
    row.text("startDate"),
    row.text("endDate"),
    row.boolValue("active")
)

internal fun plan(row: JsonObject) = SubscriptionPlan(
    row.text("id") ?: error("Missing plan id"),
    row.text("name") ?: "Unnamed plan",
    row.text("code"),
    row.text("description"),
    row.text("price"),
    row.text("currency"),
    row.text("billingInterval")
)

internal fun resource(row: JsonObject) = PlanResource(
    row.text("code") ?: error("Missing resource code"),
    row.text("name") ?: "Resource",
    row.text("type") ?: "FLAG",
    row.number("limit"),
    row.number("used"),
    row.number("remaining"),
    row.boolValue("allowed")
)

internal fun payment(row: JsonObject) = SubscriptionPayment(
    row.text("id") ?: error("Missing payment id"),
    row.text("reference").orEmpty(),
    row.text("provider") ?: "—",
    row.text("status") ?: "UNKNOWN",
    row.text("amount"),
    row.text("currency"),
    row.text("checkoutUrl"),
    row.text("createdAt"),
    row.text("paidAt")
)

internal fun checkoutSession(row: JsonObject) = CheckoutSession(
    row.text("paymentId") ?: error("Missing checkout payment"),
    row.text("reference").orEmpty(),
    row.text("provider") ?: "—",
    row.text("status") ?: "PENDING",
    row.text("checkoutUrl"),
    row.text("amount"),
    row.text("currency")
)

internal fun jsonObject(raw: String): JsonObject =
    kotlinx.serialization.json.Json.parseToJsonElement(raw) as? JsonObject
        ?: error("Unexpected subscription response")

internal fun jsonArray(raw: String): List<JsonObject> =
    (kotlinx.serialization.json.Json.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonArray)
        ?.map { it as? JsonObject ?: error("Unexpected subscription row") }
        ?: error("Unexpected subscription list response")
