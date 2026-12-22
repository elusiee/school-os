package com.empuci.schoolmgt.feature.finance.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.feature.finance.data.*
import com.empuci.schoolmgt.feature.finance.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class FinanceState(
    val branchId: String? = null, val permissions: Set<String> = emptySet(),
    val sessions: List<FinanceChoice> = emptyList(), val terms: List<FinanceChoice> = emptyList(), val classes: List<FinanceChoice> = emptyList(),
    val sessionId: String? = null, val termId: String? = null,
    val fees: List<FeeItem> = emptyList(), val students: List<FinanceChoice> = emptyList(), val studentMore: Boolean = false,
    val studentId: String? = null, val studentName: String = "Choose student", val bills: List<StudentInvoice> = emptyList(),
    val transactions: List<FinanceTransaction> = emptyList(), val transactionMore: Boolean = false, val transactionPage: Int = 0,
    val reference: String = "", val filterStudent: Boolean = false,
    val report: FinanceReport? = null, val receipt: FinanceReceipt? = null, val printedReceipt: String? = null,
    val receiptTransaction: FinanceTransaction? = null, val receiptPdf: Boolean = false,
    val checkout: FinanceCheckout? = null, val loading: Boolean = false, val busy: Boolean = false,
    val error: String? = null, val notice: String? = null, val completed: Int = 0, val uncertain: Boolean = false,
    val statusFilter: String = "", val sortBy: String = "createdAt", val direction: String = "desc",
    val currency: SchoolCurrency = SchoolCurrency("NGN", "NGN ", "en-NG"),
    val paymentSettings: PaymentSettings? = null, val paymentInstructions: PaymentInstructions? = null,
    val proof: ByteArray? = null
) { fun can(code: String) = code in permissions }

class FinanceViewModel(private val repository: FinanceRepository, private val sessionManager: SessionManager): ViewModel() {
    private val _state = MutableStateFlow(FinanceState())
    val state = _state.asStateFlow()
    private var generation = 0
    private var work: Job? = null
    private var studentQuery = ""
    private var studentPage = 0
    init {
        viewModelScope.launch {
            combine(sessionManager.state, sessionManager.activeBranchId) { state, branch ->
                val session = (state as? SessionState.SignedIn)?.session
                branch to session?.let { PermissionEvaluator.visiblePermissionCodes(it,branch).toSet() }.orEmpty()
            }.distinctUntilChanged().collect { (branch, permissions) ->
                work?.cancel();generation++
                studentPage=0;studentQuery=""
                _state.value = FinanceState(branchId=branch,permissions=permissions)
                if(branch != null && FinancePermissions.visible(permissions)) refresh()
                else if(branch == null && isParentPortal(permissions)) adoptPortalCampus()
            }
        }
    }
    private fun isParentPortal(permissions: Set<String>) = "PARENT_PORTAL_VIEW" in permissions

    /** Parent sessions are organization-scoped and carry no branch grant. Discover their
     * linked children without a branch header, then use a child's campus as the working
     * context so the branch-scoped bills and payments endpoints become available. */
    private suspend fun adoptPortalCampus() {
        try {
            val rows = repository.children()
            val campus = rows.firstNotNullOfOrNull { it.branchId }
            if (campus != null) sessionManager.usePortalCampus(campus)
            else _state.value = _state.value.copy(
                students = rows, studentMore = false,
                error = "Your linked children have no campus assigned yet. Ask the school to assign one."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                error = "Could not load your linked children: ${e.message ?: "request failed"}"
            )
        }
    }
    private fun requirePermission(code: String) {
        val session = (sessionManager.state.value as? SessionState.SignedIn)?.session ?: error("Please sign in again")
        check(sessionManager.activeBranchId.value == _state.value.branchId && _state.value.branchId != null) { "Select a branch and reload" }
        check(PermissionEvaluator.hasPermissionForMenu(session,sessionManager.activeBranchId.value,code)) { "You do not have permission to do this" }
    }
    private fun run(code: String? = null, mutation: Boolean = false, task: suspend () -> Unit) {
        if (_state.value.busy || _state.value.loading) return
        try { if(code != null) requirePermission(code) } catch(e: Exception) { _state.value=_state.value.copy(error=e.message);return }
        if(mutation && _state.value.uncertain) { _state.value=_state.value.copy(error="Review the server records and reload before retrying this operation.");return }
        val token=generation
        _state.value=_state.value.copy(loading=!mutation,busy=mutation,error=null)
        work=viewModelScope.launch {
            try { task() }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { if(token==generation) _state.value=_state.value.copy(error=e.message ?: "Request failed",uncertain=mutation && e !is IllegalArgumentException && (e !is SchoolApiHttpException || e.statusCode>=500)) }
            finally { if(token==generation) _state.value=_state.value.copy(loading=false,busy=false) }
        }
    }
    private suspend fun optional(task: suspend () -> Unit) {
        try { task() } catch(e: CancellationException) { throw e } catch(e: Exception) { _state.value=_state.value.copy(error=listOfNotNull(_state.value.error,e.message).joinToString("\n")) }
    }
    private suspend fun loadFees() { val s=_state.value; if(s.can(FinancePermissions.catalogue) && s.sessionId!=null) { requirePermission(FinancePermissions.catalogue);_state.value=_state.value.copy(fees=repository.fees(s.sessionId)) } }
    private suspend fun loadBills() { val s=_state.value; if(s.can(FinancePermissions.bills) && s.studentId!=null) { requirePermission(FinancePermissions.bills);_state.value=_state.value.copy(bills=repository.bills(s.studentId)) } }
    private suspend fun loadTransactions(page: Int = 0) {
        val s=_state.value
        if(!s.can(FinancePermissions.payments)) return
        requirePermission(FinancePermissions.payments)
        val result=repository.transactions(s.reference,if(s.filterStudent)s.studentId else null,page,
            s.statusFilter.ifBlank { null }, s.sortBy, s.direction)
        _state.value=_state.value.copy(transactions=if(page==0)result.rows else (_state.value.transactions+result.rows).distinctBy{it.id},transactionPage=result.page,transactionMore=result.hasMore)
    }
    private suspend fun loadReport() { if(_state.value.can(FinancePermissions.report)) { requirePermission(FinancePermissions.report);_state.value=_state.value.copy(report=repository.report()) } }
    fun refresh() = run {
        val s=_state.value
        if(!FinancePermissions.visible(s.permissions)) return@run
        // Portal campus adoption happens in the session collector before refresh is reachable.
        if(s.branchId==null) return@run
        if(s.can("ACADEMIC_SESSION_VIEW")) optional {
            requirePermission("ACADEMIC_SESSION_VIEW")
            val rows=repository.sessions();val selected=s.sessionId?.takeIf { id->rows.any{it.id==id} } ?: rows.singleOrNull()?.id
            _state.value=_state.value.copy(sessions=rows,sessionId=selected)
            if(selected!=null && s.can("TERM_VIEW")) { requirePermission("TERM_VIEW");_state.value=_state.value.copy(terms=repository.terms(selected)) }
        }
        if(s.can("CLASS_VIEW")) optional { requirePermission("CLASS_VIEW");_state.value=_state.value.copy(classes=repository.classes()) }
        optional { loadFees() };optional { loadBills() };optional { loadTransactions() };optional { loadReport() }
        // The currency endpoint is explicitly staff-only on the backend. Parents see
        // the default display currency; their portal-safe instructions carry no currency.
        if (s.can("SCHOOL_SETTINGS_UPDATE")) optional {
            val loaded = repository.currency()
            _state.value = _state.value.copy(currency = loaded)
        }
        optional {
            _state.value = _state.value.copy(paymentInstructions = repository.paymentInstructions())
        }
        if (s.can("SCHOOL_SETTINGS_UPDATE")) optional {
            requirePermission("SCHOOL_SETTINGS_UPDATE")
            _state.value = _state.value.copy(paymentSettings = repository.paymentSettings(_state.value.currency.code))
        }
        if(s.can("STUDENT_VIEW")) optional { requirePermission("STUDENT_VIEW");val rows=repository.students(studentQuery,0);studentPage=0;_state.value=_state.value.copy(students=rows.rows,studentMore=rows.hasMore) }
        else if(s.can("PARENT_PORTAL_VIEW") || s.can("PARENT_VIEW")) optional {
            // Relationship-scoped endpoint: only this parent's linked children are returned.
            _state.value=_state.value.copy(students=repository.children().filter{it.branchId==s.branchId},studentMore=false)
        }
    }
    fun selectSession(id: String) = run("ACADEMIC_SESSION_VIEW") {
        require(_state.value.sessions.any{it.id==id})
        _state.value=_state.value.copy(sessionId=id,termId=null,terms=emptyList(),fees=emptyList())
        if(_state.value.can("TERM_VIEW")) optional { requirePermission("TERM_VIEW");_state.value=_state.value.copy(terms=repository.terms(id)) }
        optional{loadFees()}
    }
    fun selectTerm(id: String) { if(!_state.value.loading && !_state.value.busy && _state.value.terms.any{it.id==id}) _state.value=_state.value.copy(termId=id) }
    fun selectStudent(id: String) = run {
        val student=_state.value.students.find{it.id==id} ?: error("Choose an available student")
        _state.value=_state.value.copy(studentId=id,studentName=student.name,bills=emptyList(),checkout=null,receipt=null,printedReceipt=null)
        optional { loadBills() };if(_state.value.filterStudent) optional { loadTransactions() }
    }
    fun searchStudents(query: String,more: Boolean = false) = run("STUDENT_VIEW") {
        val page=if(more)studentPage+1 else 0
        val result=repository.students(if(more)studentQuery else query,page)
        studentQuery=if(more)studentQuery else query;studentPage=page
        _state.value=_state.value.copy(students=if(more)(_state.value.students+result.rows).distinctBy{it.id} else result.rows,studentMore=result.hasMore)
    }
    fun searchTransactions(reference: String,studentOnly: Boolean) = run(FinancePermissions.payments) {
        require(!studentOnly || _state.value.studentId!=null) { "Choose a student first" }
        _state.value=_state.value.copy(reference=reference.trim(),filterStudent=studentOnly,transactions=emptyList(),transactionMore=false)
        loadTransactions()
    }
    fun moreTransactions() = run(FinancePermissions.payments) { if(_state.value.transactionMore)loadTransactions(_state.value.transactionPage+1) }
    private fun completed(message: String) { _state.value=_state.value.copy(completed=_state.value.completed+1,notice=message,error=null) }
    private suspend fun refreshMoney() { optional{loadBills()};optional{loadTransactions()};optional{loadReport()} }
    fun saveFee(draft: FeeDraft) = run(if(draft.id==null)FinancePermissions.manage else FinancePermissions.edit,true) {
        require(draft.name.isNotBlank() && FinanceMoney.input(draft.amount)!=null) { "Enter a fee name and positive amount with up to two decimal places" }
        val s=_state.value;val session=s.sessionId ?: error("Choose a session")
        if(draft.id!=null) {
            val existing=s.fees.find{it.id==draft.id} ?: error("Reload the fee catalogue")
            require(existing.classId==null || draft.classId!=null) { "The backend cannot clear an existing class assignment" }
        }
        repository.saveFee(session,draft);completed("Fee saved");optional{loadFees()}
    }
    fun archive(id: String) = run(FinancePermissions.manage,true) { require(_state.value.fees.any{it.id==id});repository.archive(id);completed("Fee archived for future billing");optional{loadFees()} }
    fun generate() = run(FinancePermissions.generate,true) {
        val s=_state.value;val session=s.sessionId ?: error("Choose a session");val term=s.termId ?: error("Choose a term")
        require(s.terms.any{it.id==term})
        repository.generate(session,term)
        completed("Generation requested. The server processes invoices in the background; refresh student bills to check completion.")
    }
    fun record(draft: PaymentDraft) = run(FinancePermissions.record,true) {
        require(draft.studentId==_state.value.studentId) { "Student selection changed" }
        require(FinanceMoney.input(draft.amount)!=null && draft.method in listOf("CASH","BANK_TRANSFER","CARD","USSD","ONLINE")) { "Enter a valid payment amount and method" }
        val tx=repository.record(draft)
        _state.value=_state.value.copy(transactions=(_state.value.transactions+tx).distinctBy{it.id})
        completed("Payment recorded in the ledger. This endpoint does not allocate it to student bills.");refreshMoney()
    }
    fun adjust(tx: FinanceTransaction,refund: Boolean,amount: String,reason: String) = run(if(refund)FinancePermissions.refund else FinancePermissions.reverse,true) {
        val money=FinanceMoney.input(amount) ?: error("Enter a positive amount with up to two decimal places")
        require(tx.settled) { "Only settled payments can be adjusted" }
        require(tx.amount!=null && money<=tx.amount) { "Adjustment exceeds payment amount" }
        require(reason.isNotBlank()) { "Enter an audit reason" }
        repository.adjust(tx.id,refund,amount,reason);completed("${if(refund) "Refund" else "Reversal"} adjustment recorded. No gateway payout was initiated.");refreshMoney()
    }
    fun verify(tx: FinanceTransaction,note: String) = run(FinancePermissions.verify,true) {
        require(tx.status=="PENDING") { "Only pending payments can be manually verified" }
        require(note.isNotBlank()) { "Enter a verification note" }
        repository.verify(tx.id,note);completed("Payment verified");refreshMoney()
    }
    fun checkout(email: String,amounts: Map<String,String>) = run(FinancePermissions.payments,true) {
        val s=_state.value;val student=s.studentId ?: error("Choose a student")
        require(Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+").matches(email.trim())) { "Enter a valid payer email" }
        val allocations=amounts.map { (id,value)->
            val bill=s.bills.find{it.id==id} ?: error("Reload student bills")
            val amount=FinanceMoney.input(value) ?: error("Enter valid invoice amounts")
            require(bill.balance!=null && amount<=bill.balance) { "Allocation exceeds invoice balance" }
            BillAllocation(id,amount)
        }
        require(allocations.isNotEmpty()) { "Select an invoice" }
        val result=repository.checkout(student,email,allocations)
        _state.value=_state.value.copy(checkout=result)
        completed("Checkout created. Payment remains pending until the server confirms settlement.");optional{loadTransactions()}
    }
    fun receipt(tx: FinanceTransaction,generate: Boolean) = run(if(generate)FinancePermissions.receiptGenerate else FinancePermissions.receipt,generate) {
        require(tx.settled) { "A receipt requires a settled payment" }
        val result = repository.receipt(tx.id,generate)
        val organization = if (_state.value.can("SCHOOL_VIEW")) {
            try { repository.receiptOrganization() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.value=_state.value.copy(notice="School branding unavailable; receipt uses a neutral header."); null }
        } else null
        _state.value=_state.value.copy(receipt=result.copy(organization=organization),receiptTransaction=tx,receiptPdf=false)
        if(generate)completed("Receipt generated")
    }
    fun printReceipt(tx: FinanceTransaction) = run(FinancePermissions.receiptPrint) {
        requirePermission(FinancePermissions.receipt)
        require(tx.settled) { "A receipt requires a settled payment" }
        repository.printReceipt(tx.id)
        val result = repository.receipt(tx.id,false)
        val organization = if (_state.value.can("SCHOOL_VIEW")) {
            try { repository.receiptOrganization() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _state.value=_state.value.copy(notice="School branding unavailable; receipt uses a neutral header."); null }
        } else null
        _state.value=_state.value.copy(receipt=result.copy(organization=organization),receiptTransaction=tx,receiptPdf=true)
    }
    fun showReceiptPdf() {
        try { requirePermission(FinancePermissions.receiptPrint); _state.value=_state.value.copy(receiptPdf=true) }
        catch(e: Exception) { _state.value=_state.value.copy(error=e.message) }
    }
    fun clearReceipt() { _state.value=_state.value.copy(receipt=null,printedReceipt=null,receiptTransaction=null,receiptPdf=false) }
    fun clearCheckout() { _state.value=_state.value.copy(checkout=null) }
    fun checkoutClosed() { clearCheckout(); refresh() }
    fun verifyCheckout(reference: String) = run(FinancePermissions.payments) {
        repository.verifyCheckout(reference)
        completed("Payment verification checked with the server.")
        refreshMoney()
    }
    fun clearNotice() { _state.value=_state.value.copy(notice=null) }
    fun acknowledgeReview() { if(!_state.value.busy && !_state.value.loading) { _state.value=_state.value.copy(uncertain=false,error=null);refresh() } }

    fun filterTransactions(status: String) = run(FinancePermissions.payments) {
        _state.value = _state.value.copy(statusFilter = status, transactions = emptyList(), transactionPage = 0)
        loadTransactions(0)
    }

    fun sortTransactions(by: String, direction: String) = run(FinancePermissions.payments) {
        require(by in setOf("createdAt", "amount", "status")) { "Unsupported sort" }
        require(direction in setOf("asc", "desc")) { "Unsupported sort direction" }
        _state.value = _state.value.copy(sortBy = by, direction = direction, transactions = emptyList(), transactionPage = 0)
        loadTransactions(0)
    }

    fun reject(tx: FinanceTransaction, reason: String) = run(FinancePermissions.verify, true) {
        require(tx.status == "PENDING") { "Only pending payments can be rejected" }
        repository.reject(tx.id, reason)
        completed("Payment rejected")
        refreshMoney()
    }

    fun submitManual(bill: StudentInvoice, amount: String, reference: String, fileName: String, bytes: ByteArray) =
        run(FinancePermissions.payments, true) {
            val student = _state.value.studentId ?: error("Choose a student first")
            val parsed = FinanceMoney.input(amount) ?: error("Enter a positive amount")
            require(bill.balance == null || parsed <= bill.balance) { "Amount exceeds the invoice balance" }
            repository.submitManual(student, bill.id, amount, reference, fileName, bytes)
            completed("Transfer receipt submitted. The payment stays pending until an accountant verifies it.")
            refreshMoney()
        }

    fun loadProof(tx: FinanceTransaction) = run(FinancePermissions.payments) {
        _state.value = _state.value.copy(proof = repository.proof(tx.id))
    }

    fun clearProof() { _state.value = _state.value.copy(proof = null) }

    fun saveCurrency(code: String) = run("SCHOOL_SETTINGS_UPDATE", true) {
        require(Regex("[A-Z]{3}").matches(code)) { "Use a three-letter currency code" }
        val saved = repository.saveCurrency(code)
        _state.value = _state.value.copy(currency = saved,
            paymentSettings = _state.value.paymentSettings?.copy(currency = saved.code))
        completed("School currency updated")
    }

    fun savePaymentSettings(draft: PaymentSettingsDraft) = run("SCHOOL_SETTINGS_UPDATE", true) {
        val saved = repository.savePaymentSettings(draft, _state.value.currency.code)
        _state.value = _state.value.copy(paymentSettings = saved)
        completed("Payment settings saved")
        refresh()
    }
}
