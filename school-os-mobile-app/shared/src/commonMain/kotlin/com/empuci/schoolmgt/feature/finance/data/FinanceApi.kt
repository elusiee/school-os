package com.empuci.schoolmgt.feature.finance.data

import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.*

/** Branch headers, token refresh, server messages and idempotency stay in the existing shared client. */
class FinanceApi(private val client: AuthenticatedSchoolApiClient) {
    private val scope = SchoolRequestScope.ACTIVE_BRANCH
    private fun id(s: String): String = s.also { require(Regex("[a-fA-F0-9]{8}(-[a-fA-F0-9]{4}){3}-[a-fA-F0-9]{12}").matches(it)) { "Invalid finance resource ID" } }
    private suspend fun get(path: String) = client.get(path, scope).bodyAsText()
    private suspend fun send(path: String, method: HttpMethod = HttpMethod.Post, body: JsonObject? = null): String =
        client.request(path, method, scope) { if (body != null) { contentType(ContentType.Application.Json); setBody(body.toString()) } }.bodyAsText()
    suspend fun sessions(): List<FinanceChoice> = financeArray(get("/academic-sessions")).map { it.jsonObject.let { r -> FinanceChoice(r.id(), r.text("name") ?: "Session") } }
    suspend fun terms(sessionId: String): List<FinanceChoice> = financeArray(get("/academic-sessions/${id(sessionId)}/terms")).map { it.jsonObject.let { r -> FinanceChoice(r.id(), r.text("name") ?: "Term") } }
    suspend fun classes(): List<FinanceChoice> = financeArray(get("/academics/classes")).map { it.jsonObject.let { r -> FinanceChoice(r.id(), r.text("name") ?: "Class") } }
    suspend fun students(query: String, page: Int): FinanceStudentPage {
        val raw = client.request("/students", HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString()); url.parameters.append("size", "20")
            if (query.isNotBlank()) url.parameters.append("nameOrId", query.trim())
        }.bodyAsText()
        val o = financeObject(raw); val rows = o["content"] as? JsonArray ?: error("Expected student page")
        return FinanceStudentPage(rows.map { it.jsonObject.let { r -> FinanceChoice(r.id(),
            listOfNotNull(r.text("firstName"),r.text("lastName")).joinToString(" ") + (r.text("admissionNumber")?.let { " · $it" } ?: "")) } },
            rows.isNotEmpty() && ((o["last"] as? JsonPrimitive)?.booleanOrNull == false))
    }
    suspend fun children(): List<FinanceChoice> = financeArray(
        // Relationship-scoped, not campus-scoped: the backend explicitly exempts this
        // route from branch enforcement so a parent can discover their children's campus
        // before any working campus has been selected.
        client.get("/parents/me/children", SchoolRequestScope.ORGANIZATION).bodyAsText()
    ).map { it.jsonObject.let { r ->
        FinanceChoice(r.text("studentProfileId") ?: r.id(), listOfNotNull(r.text("firstName"), r.text("lastName")).joinToString(" ").ifEmpty { r.text("studentName") ?: "Linked student" }, r.text("branchId")) } }
    suspend fun fees(sessionId: String): List<FeeItem> {
        val raw = client.request("/fee-structures", HttpMethod.Get, scope) { url.parameters.append("academicSessionId", id(sessionId)) }.bodyAsText()
        return financeArray(raw).map { fee(it.jsonObject) }
    }
    suspend fun saveFee(sessionId: String, draft: FeeDraft) {
        val amount = com.empuci.schoolmgt.feature.finance.domain.FinanceMoney.input(draft.amount) ?: error("Enter a positive amount with up to two decimal places")
        require(draft.name.isNotBlank()) { "Enter a fee name" }
        send(if (draft.id == null) "/fee-structures" else "/fee-structures/${id(draft.id)}", if (draft.id == null) HttpMethod.Post else HttpMethod.Patch, buildJsonObject {
            if (draft.id == null) put("academicSessionId", id(sessionId))
            draft.classId?.let { put("classId", id(it)) }
            put("name", draft.name.trim()); put("amount", amount.jsonNumber()); put("isMandatory", draft.mandatory)
            put("feeCategory", draft.category.trim().ifBlank { "SCHOOL_FEES" })
        })
    }
    suspend fun archive(feeId: String) { send("/fee-structures/${id(feeId)}", HttpMethod.Delete) }
    suspend fun generate(sessionId: String, termId: String): String = financeObject(send("/finance/bills/generate-mass", body = buildJsonObject {
        put("academicSessionId", id(sessionId)); put("termId", id(termId))
    })).text("message") ?: "Generation requested"
    suspend fun bills(studentId: String): List<StudentInvoice> {
        val raw = client.request("/finance/bills", HttpMethod.Get, scope) { url.parameters.append("studentProfileId", id(studentId)) }.bodyAsText()
        return financeArray(raw).map { it.jsonObject.let { r -> StudentInvoice(r.id(),
            r.text("feeName") ?: r.obj("feeStructure")?.text("name") ?: "Fee",
            r.money("totalAmount"), r.money("amountPaid"), r.money("balanceDue"), r.text("status") ?: "UNKNOWN",
            r.text("feeCategory") ?: r.obj("feeStructure")?.text("feeCategory")) } }
    }
    suspend fun transactions(reference: String, studentId: String?, page: Int,
                             status: String? = null, sortBy: String = "createdAt",
                             direction: String = "desc"): FinancePage {
        val raw = client.request("/finance/transactions", HttpMethod.Get, scope) {
            url.parameters.append("page", page.toString()); url.parameters.append("size", "20")
            if (reference.isNotBlank()) url.parameters.append("reference", reference.trim())
            studentId?.let { url.parameters.append("studentProfileId", id(it)) }
            status?.takeIf { it.isNotBlank() }?.let { url.parameters.append("status", it) }
            url.parameters.append("sortBy", sortBy)
            url.parameters.append("direction", direction)
        }.bodyAsText()
        return transactionPage(raw, page)
    }
    suspend fun record(draft: PaymentDraft): FinanceTransaction {
        val amount = com.empuci.schoolmgt.feature.finance.domain.FinanceMoney.input(draft.amount) ?: error("Enter a positive amount with up to two decimal places")
        require(draft.method in listOf("CASH","BANK_TRANSFER","CARD","USSD","ONLINE")) { "Choose a payment method" }
        return transaction(financeObject(send("/finance/payments",body = buildJsonObject {
            put("studentProfileId",id(draft.studentId)); put("amount",amount.jsonNumber()); put("paymentMethod",draft.method)
            if(draft.reference.isNotBlank()) put("paymentReference",draft.reference.trim())
            if(draft.note.isNotBlank()) put("note",draft.note.trim())
        })))
    }
    suspend fun adjust(tx: String, refund: Boolean, amount: String, reason: String) {
        val money = com.empuci.schoolmgt.feature.finance.domain.FinanceMoney.input(amount) ?: error("Enter a positive amount with up to two decimal places")
        require(reason.isNotBlank()) { "Enter a reason" }
        send("/finance/payments/${id(tx)}/${if(refund) "refund" else "reverse"}", body=buildJsonObject { put("amount",money.jsonNumber());put("reason",reason.trim()) })
    }
    suspend fun verify(tx: String, note: String) {
        require(note.isNotBlank()) { "Enter a verification note" }
        send("/finance/transactions/${id(tx)}/verify-manual",body=buildJsonObject { put("note",note.trim()) })
    }
    suspend fun checkout(studentId: String, email: String, allocations: List<BillAllocation>): FinanceCheckout {
        require(allocations.isNotEmpty() && allocations.map { it.billId }.distinct().size == allocations.size) { "Select at least one invoice" }
        val o = financeObject(send("/finance/transactions/initialize",body = buildJsonObject {
            put("parentEmail",email.trim()); put("selectedPayments",buildJsonArray { allocations.forEach { a -> add(buildJsonObject {
                put("studentProfileId",id(studentId));put("studentBillId",id(a.billId));put("amountToPay",a.amount.jsonNumber())
            }) } })
        }))
        return FinanceCheckout(o.text("transactionId") ?: error("Missing checkout transaction"),o.text("checkoutUrl") ?: error("Missing checkout link"),o.money("amount"),o.text("reference").orEmpty())
    }
    suspend fun verifyCheckout(reference: String): String {
        val clean = reference.trim()
        require(clean.isNotBlank() && !clean.contains('/') && !clean.contains("..")) { "Invalid payment reference" }
        return send("/finance/transactions/verify/$clean")
    }
    suspend fun receipt(tx: String, generate: Boolean) = receipt(financeObject(if(generate) send("/finance/transactions/${id(tx)}/receipt") else get("/finance/transactions/${id(tx)}/receipt")))
    suspend fun receiptOrganization(): JsonObject = financeObject(client.get("/organizations/me", SchoolRequestScope.ORGANIZATION).bodyAsText())
    suspend fun printReceipt(tx: String) = get("/finance/transactions/${id(tx)}/receipt/print")
    suspend fun report(): FinanceReport = financeObject(get("/finance/reports")).let { FinanceReport((it["transactionCount"] as? JsonPrimitive)?.longOrNull,it.money("successfulAmount"),it.money("adjustedAmount"),it.text("generatedAt")) }

    suspend fun paymentSettings(currency: String): PaymentSettings =
        paymentSettings(financeObject(get("/finance/payment-settings")), currency)

    suspend fun savePaymentSettings(draft: PaymentSettingsDraft, currency: String): PaymentSettings {
        val saved = financeObject(send("/finance/payment-settings", HttpMethod.Put, buildJsonObject {
            put("manualPaymentEnabled", draft.manualPaymentEnabled)
            put("bankDetails", draft.bankDetails.trim().ifBlank { "" })
            put("paymentInstructions", draft.paymentInstructions.trim().ifBlank { "" })
            put("paymentProvider", draft.paymentProvider)
            put("paystackPublicKey", draft.paystackPublicKey.trim().ifBlank { "" })
            if (draft.paystackSecretKey.isNotBlank()) put("paystackSecretKey", draft.paystackSecretKey.trim())
        }))
        return paymentSettings(saved, currency)
    }

    suspend fun currency(): SchoolCurrency = schoolCurrency(financeObject(get("/finance/school-currency")))

    suspend fun saveCurrency(code: String): SchoolCurrency = schoolCurrency(
        financeObject(send("/finance/school-currency", HttpMethod.Put, buildJsonObject { put("currency", code) }))
    )

    suspend fun paymentInstructions(): PaymentInstructions =
        paymentInstructions(financeObject(get("/finance/payment-instructions")))

    suspend fun reject(tx: String, reason: String) {
        require(reason.isNotBlank()) { "Enter a rejection reason" }
        send("/finance/transactions/${id(tx)}/reject-manual", HttpMethod.Post,
            buildJsonObject { put("note", reason.trim()) })
    }

    suspend fun submitManual(studentId: String, billId: String, amount: String, reference: String,
                             fileName: String, bytes: ByteArray): FinanceTransaction {
        val money = com.empuci.schoolmgt.feature.finance.domain.FinanceMoney.input(amount)
            ?: error("Enter a positive amount")
        // Build the multipart body explicitly so every KMP target can upload the receipt.
        val suffix = kotlin.random.Random.nextBytes(8).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
        val boundary = "----SchoolOS$suffix"
        fun field(name: String, value: String): String =
            "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n"
        val head = (field("studentProfileId", id(studentId))
            + field("studentBillId", id(billId))
            + field("amount", money.number)
            + field("paymentReference", reference.trim())
            + "--$boundary\r\nContent-Disposition: form-data; name=\"receipt\"; "
            + "filename=\"${fileName.replace("\"", "")}\"\r\n"
            + "Content-Type: application/octet-stream\r\n\r\n").encodeToByteArray()
        val tail = "\r\n--$boundary--\r\n".encodeToByteArray()
        val raw = client.request("/finance/manual-payments", HttpMethod.Post, scope) {
            header(HttpHeaders.ContentType, "multipart/form-data; boundary=$boundary")
            setBody(head + bytes + tail)
        }.bodyAsText()
        return transaction(financeObject(raw))
    }

    suspend fun proof(tx: String): ByteArray =
        client.get("/finance/manual-payments/${id(tx)}/receipt", scope).body()
}
