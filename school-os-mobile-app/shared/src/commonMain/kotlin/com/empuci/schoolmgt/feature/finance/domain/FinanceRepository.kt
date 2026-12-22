package com.empuci.schoolmgt.feature.finance.domain

import com.empuci.schoolmgt.feature.finance.data.*

interface FinanceRepository {
    suspend fun sessions(): List<FinanceChoice>
    suspend fun terms(sessionId: String): List<FinanceChoice>
    suspend fun classes(): List<FinanceChoice>
    suspend fun students(query: String, page: Int): FinanceStudentPage
    suspend fun children(): List<FinanceChoice>
    suspend fun fees(sessionId: String): List<FeeItem>
    suspend fun saveFee(sessionId: String, draft: FeeDraft)
    suspend fun archive(id: String)
    suspend fun generate(sessionId: String, termId: String): String
    suspend fun bills(studentId: String): List<StudentInvoice>
    suspend fun transactions(reference: String, studentId: String?, page: Int,
                             status: String? = null, sortBy: String = "createdAt", direction: String = "desc"): FinancePage
    suspend fun record(draft: PaymentDraft): FinanceTransaction
    suspend fun adjust(tx: String, refund: Boolean, amount: String, reason: String)
    suspend fun verify(tx: String, note: String)
    suspend fun checkout(studentId: String, email: String, allocations: List<BillAllocation>): FinanceCheckout
    suspend fun verifyCheckout(reference: String): String = error("Checkout verification unavailable")
    suspend fun receipt(tx: String, generate: Boolean): FinanceReceipt
    suspend fun receiptOrganization(): kotlinx.serialization.json.JsonObject
    suspend fun printReceipt(tx: String): String
    suspend fun report(): FinanceReport
    suspend fun paymentSettings(currency: String): PaymentSettings
    suspend fun savePaymentSettings(draft: PaymentSettingsDraft, currency: String): PaymentSettings
    suspend fun currency(): SchoolCurrency
    suspend fun saveCurrency(code: String): SchoolCurrency
    suspend fun paymentInstructions(): PaymentInstructions
    suspend fun reject(tx: String, reason: String)
    suspend fun submitManual(studentId: String, billId: String, amount: String, reference: String,
                             fileName: String, bytes: ByteArray): FinanceTransaction
    suspend fun proof(tx: String): ByteArray
}
class FinanceRepositoryImpl(private val api: FinanceApi): FinanceRepository {
    override suspend fun sessions() = api.sessions()
    override suspend fun terms(sessionId: String) = api.terms(sessionId)
    override suspend fun classes() = api.classes()
    override suspend fun students(query: String,page: Int) = api.students(query,page)
    override suspend fun children() = api.children()
    override suspend fun fees(sessionId: String) = api.fees(sessionId)
    override suspend fun saveFee(sessionId: String,draft: FeeDraft) = api.saveFee(sessionId,draft)
    override suspend fun archive(id: String) = api.archive(id)
    override suspend fun generate(sessionId: String,termId: String) = api.generate(sessionId,termId)
    override suspend fun bills(studentId: String) = api.bills(studentId)
    override suspend fun transactions(reference: String, studentId: String?, page: Int,
                                      status: String?, sortBy: String, direction: String) =
        api.transactions(reference, studentId, page, status, sortBy, direction)
    override suspend fun record(draft: PaymentDraft) = api.record(draft)
    override suspend fun adjust(tx: String,refund: Boolean,amount: String,reason: String) = api.adjust(tx,refund,amount,reason)
    override suspend fun verify(tx: String,note: String) = api.verify(tx,note)
    override suspend fun checkout(studentId: String,email: String,allocations: List<BillAllocation>) = api.checkout(studentId,email,allocations)
    override suspend fun verifyCheckout(reference: String) = api.verifyCheckout(reference)
    override suspend fun receipt(tx: String,generate: Boolean) = api.receipt(tx,generate)
    override suspend fun receiptOrganization() = api.receiptOrganization()
    override suspend fun printReceipt(tx: String) = api.printReceipt(tx)
    override suspend fun report() = api.report()
    override suspend fun paymentSettings(currency: String) = api.paymentSettings(currency)
    override suspend fun savePaymentSettings(draft: PaymentSettingsDraft, currency: String) = api.savePaymentSettings(draft, currency)
    override suspend fun currency() = api.currency()
    override suspend fun saveCurrency(code: String) = api.saveCurrency(code)
    override suspend fun paymentInstructions() = api.paymentInstructions()
    override suspend fun reject(tx: String, reason: String) = api.reject(tx, reason)
    override suspend fun submitManual(studentId: String, billId: String, amount: String, reference: String,
                                      fileName: String, bytes: ByteArray) =
        api.submitManual(studentId, billId, amount, reference, fileName, bytes)
    override suspend fun proof(tx: String) = api.proof(tx)
}
