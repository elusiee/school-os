package com.empuci.schoolmgt.feature.legal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.security.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class LegalState(
    val signedIn: Boolean = false,
    val documents: List<LegalDocSummary> = emptyList(), val requirements: List<LegalRequirement> = emptyList(),
    val open: LegalDocument? = null,
    val acceptances: List<LegalAcceptance> = emptyList(), val acceptPage: Int = 0, val acceptMore: Boolean = false,
    val receipt: LegalReceipt? = null,
    val loading: Boolean = false, val busy: Boolean = false, val error: String? = null,
    val notice: String? = null, val completed: Int = 0
) {
    val pending get() = requirements.filter { it.pending }
}

/** Serves both the signed-in Legal & privacy area and the public legal pages on the sign-in screen. */
class LegalViewModel(
    private val repository: LegalRepository,
    private val public: PublicLegalApi,
    private val session: SessionManager
) : ViewModel() {
    private val mutable = MutableStateFlow(LegalState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            session.state.map { it is SessionState.SignedIn }.distinctUntilChanged().collect { signedIn ->
                job?.cancel()
                mutable.value = LegalState(signedIn = signedIn)
                load()
            }
        }
    }

    private fun run(write: Boolean = false, task: suspend () -> Unit) {
        val s = mutable.value
        if (s.loading || s.busy) return
        mutable.value = s.copy(loading = !write, busy = write, error = null)
        job = viewModelScope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(error = e.message ?: "Request failed")
            } finally {
                mutable.value = mutable.value.copy(loading = false, busy = false)
            }
        }
    }

    fun load() = run {
        val documents = public.documents(); currentCoroutineContext().ensureActive()
        val requirements = if (mutable.value.signedIn && session.activeBranchId.value != null) repository.requirements() else emptyList()
        currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(documents = documents, requirements = requirements)
    }

    fun openDocument(key: String, version: String? = null) = run {
        val document = public.document(key, version); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(open = document)
    }

    fun closeDocument() { mutable.value = mutable.value.copy(open = null, error = null) }

    fun accept(requirement: LegalRequirement) = run(true) {
        require(mutable.value.signedIn) { "Sign in to accept this document" }
        require(requirement.pending) { "This document cannot be accepted right now" }
        repository.accept(requirement.versionId); currentCoroutineContext().ensureActive()
        val requirements = repository.requirements(); currentCoroutineContext().ensureActive()
        val history = repository.acceptances(0); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(requirements = requirements, acceptances = history.rows, acceptPage = history.page,
            acceptMore = history.more, open = null, completed = mutable.value.completed + 1, notice = "${requirement.title} accepted")
    }

    fun loadAcceptances() = run {
        val history = repository.acceptances(0); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(acceptances = history.rows, acceptPage = history.page, acceptMore = history.more)
    }

    fun moreAcceptances() = run {
        val s = mutable.value
        if (!s.acceptMore) return@run
        val history = repository.acceptances(s.acceptPage + 1); currentCoroutineContext().ensureActive()
        require(history.page > s.acceptPage) { "The server repeated a page. Refresh the list." }
        mutable.value = mutable.value.copy(acceptances = (s.acceptances + history.rows).distinctBy { it.id },
            acceptPage = history.page, acceptMore = history.more)
    }

    fun submitOwn(type: String, relationship: String, details: String) = run(true) {
        val receipt = repository.submitOwnRequest(type, relationship, details); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(receipt = receipt, completed = mutable.value.completed + 1, notice = "Request sent")
    }

    fun submitPublic(name: String, email: String, phone: String, school: String, relationship: String, type: String, details: String) = run(true) {
        val body = publicRequestBody(name, email, phone, school, relationship, type, details)
        val receipt = public.submitRequest(body); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(receipt = receipt, completed = mutable.value.completed + 1, notice = "Request sent")
    }

    fun clearReceipt() { mutable.value = mutable.value.copy(receipt = null) }
    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }
}
