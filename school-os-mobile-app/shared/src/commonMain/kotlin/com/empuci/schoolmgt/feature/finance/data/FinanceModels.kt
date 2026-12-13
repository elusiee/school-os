package com.empuci.schoolmgt.feature.finance.data

import com.empuci.schoolmgt.feature.finance.domain.FinanceMoney
import kotlinx.serialization.json.*

data class FinanceChoice(val id: String, val name: String, val branchId: String? = null)
data class FeeItem(val id: String, val name: String, val amount: FinanceMoney?, val mandatory: Boolean,
    val classId: String?, val className: String?, val termName: String?, val active: Boolean,
    val category: String? = null)
data class StudentInvoice(val id: String, val name: String, val total: FinanceMoney?, val paid: FinanceMoney?,
    val balance: FinanceMoney?, val status: String, val category: String? = null)
data class FinanceTransaction(val id: String, val reference: String, val amount: FinanceMoney?, val status: String,
    val method: String, val studentId: String?, val studentName: String, val createdAt: String?) {
    val settled get() = status == "SUCCESSFUL" || status == "MANUALLY_VERIFIED"
}
data class FinancePage(val rows: List<FinanceTransaction>, val page: Int, val hasMore: Boolean)
data class FinanceStudentPage(val rows: List<FinanceChoice>, val hasMore: Boolean)
data class FinanceReceipt(val reference: String, val amount: FinanceMoney?, val method: String, val status: String,
    val issuedAt: String?, val url: String?, val items: List<Pair<String, FinanceMoney?>>, val organization: JsonObject? = null, val studentName: String? = null)
data class FinanceReport(val count: Long?, val successful: FinanceMoney?, val adjusted: FinanceMoney?, val generatedAt: String?)
data class FinanceCheckout(val id: String, val url: String, val amount: FinanceMoney?, val reference: String)
data class FeeDraft(val id: String? = null, val name: String = "", val amount: String = "", val mandatory: Boolean = true,
    val classId: String? = null, val category: String = "SCHOOL_FEES")
data class PaymentDraft(val studentId: String, val amount: String, val method: String, val reference: String = "", val note: String = "")
data class BillAllocation(val billId: String, val amount: FinanceMoney)

data class PaymentSettings(
    val manualPaymentEnabled: Boolean,
    val bankDetails: String?,
    val paymentInstructions: String?,
    val paymentProvider: String,
    val paystackPublicKey: String?,
    val paystackSecretConfigured: Boolean,
    val currency: String
)

data class PaymentSettingsDraft(
    val manualPaymentEnabled: Boolean,
    val bankDetails: String,
    val paymentInstructions: String,
    val paymentProvider: String,
    val paystackPublicKey: String,
    val paystackSecretKey: String
)

data class SchoolCurrency(val code: String, val symbol: String, val locale: String)

data class PaymentInstructions(
    val manualPaymentEnabled: Boolean,
    val bankDetails: String?,
    val paymentInstructions: String?,
    val onlineCheckoutEnabled: Boolean
)

internal fun paymentSettings(row: JsonObject, currency: String) = PaymentSettings(
    row.boolValue("manualPaymentEnabled", true),
    row.text("bankDetails"),
    row.text("paymentInstructions"),
    row.text("paymentProvider") ?: "PAYSTACK",
    row.text("paystackPublicKey"),
    row.boolValue("paystackSecretConfigured"),
    currency
)

internal fun schoolCurrency(row: JsonObject) = SchoolCurrency(
    row.text("currency") ?: "NGN",
    row.text("symbol") ?: "₦",
    row.text("locale") ?: "en-NG"
)

internal fun paymentInstructions(row: JsonObject) = PaymentInstructions(
    row.boolValue("manualPaymentEnabled", true),
    row.text("bankDetails"),
    row.text("paymentInstructions"),
    row.boolValue("onlineCheckoutEnabled")
)

internal fun JsonObject.boolValue(key: String, fallback: Boolean = false): Boolean =
    (this[key] as? JsonPrimitive)?.booleanOrNull ?: fallback
internal fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
internal fun JsonObject.money(key: String): FinanceMoney? = text(key)?.let { FinanceMoney.parse(it) ?: error("Invalid monetary value in $key") }
internal fun JsonObject.id(): String = text("id")?.takeIf { it.isNotBlank() } ?: error("Missing finance record ID")
internal fun financeObject(raw: String) = Json.parseToJsonElement(raw) as? JsonObject ?: error("Unexpected finance response")
internal fun financeArray(raw: String) = Json.parseToJsonElement(raw) as? JsonArray ?: error("Unexpected finance list response")
internal fun fee(row: JsonObject) = FeeItem(row.id(), row.text("name") ?: "Unnamed fee", row.money("amount"),
    (row["isMandatory"] as? JsonPrimitive)?.booleanOrNull ?: true, row.obj("classes")?.text("id"),
    row.obj("classes")?.text("name"), row.obj("term")?.text("name"), (row["isActive"] as? JsonPrimitive)?.booleanOrNull != false,
    row.text("feeCategory"))
internal fun transaction(row: JsonObject): FinanceTransaction {
    val student = row.obj("studentProfile")
    return FinanceTransaction(row.id(), row.text("paymentReference").orEmpty(), row.money("amount"), row.text("status") ?: "UNKNOWN",
        row.text("paymentMethod") ?: "—", student?.text("id") ?: row.text("studentProfileId"),
        row.text("studentName")?.trim()?.takeIf { it.isNotEmpty() } ?: listOfNotNull(student?.text("firstName"), student?.text("lastName")).joinToString(" ").ifEmpty { "Student" },row.text("createdAt"))
}
internal fun transactionPage(raw: String, requestedPage: Int): FinancePage {
    val o = financeObject(raw)
    val content = o["content"] as? JsonArray ?: error("Expected paginated transaction content")
    val page = (o["number"] as? JsonPrimitive)?.intOrNull ?: requestedPage
    val last = (o["last"] as? JsonPrimitive)?.booleanOrNull
    val pages = (o["totalPages"] as? JsonPrimitive)?.intOrNull
    return FinancePage(content.map { transaction(it.jsonObject) }, page, content.isNotEmpty() && when {
        last != null -> !last
        pages != null -> page + 1 < pages
        else -> content.size == 20
    })
}
internal fun receipt(row: JsonObject) = FinanceReceipt(row.text("paymentReference").orEmpty(), row.money("amount"),
    row.text("paymentMethod") ?: "—", row.text("status") ?: "UNKNOWN", row.text("issuedAt"), row.text("receiptUrl"),
    (row["items"] as? JsonArray).orEmpty().map { it.jsonObject.let { r -> (r.text("feeName") ?: "Fee") to r.money("amountAllocated") } }, studentName = row.text("studentName")?.trim()?.takeIf { it.isNotEmpty() })

/** Prefer the receipt's beneficiary, never the currently selected student or payer. */
internal fun receiptStudentName(receipt: FinanceReceipt, tx: FinanceTransaction?): String =
    receipt.studentName?.trim()?.takeIf { it.isNotEmpty() }
        ?: tx?.studentName?.trim()?.takeUnless { it.isEmpty() || it == "Student" }
        ?: "Student name unavailable"
