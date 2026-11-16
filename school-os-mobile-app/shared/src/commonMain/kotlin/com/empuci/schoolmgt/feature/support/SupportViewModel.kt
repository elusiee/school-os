package com.empuci.schoolmgt.feature.support

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.feature.reports.ReportFile
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class SupportState(
    val signedIn: Boolean = false,
    val rows: List<TicketSummary> = emptyList(), val page: Int = 0, val more: Boolean = false,
    val statusFilter: String? = null, val search: String = "",
    val detail: TicketDetail? = null, val file: ReportFile? = null,
    val loading: Boolean = false, val busy: Boolean = false, val error: String? = null,
    val notice: String? = null, val completed: Int = 0
)

class SupportViewModel(
    private val repository: SupportRepository,
    private val session: SessionManager
) : ViewModel() {
    private val mutable = MutableStateFlow(SupportState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            session.state.map { it is SessionState.SignedIn }.distinctUntilChanged().collect { signedIn ->
                job?.cancel()
                mutable.value = SupportState(signedIn = signedIn)
                if (signedIn) load()
            }
        }
    }

    private fun run(write: Boolean = false, task: suspend () -> Unit) {
        val s = mutable.value
        if (s.loading || s.busy) return
        if (!s.signedIn) { mutable.value = s.copy(error = "Sign in to use support"); return }
        mutable.value = s.copy(loading = !write, busy = write, error = null)
        job = viewModelScope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SchoolApiHttpException) {
                mutable.value = mutable.value.copy(
                    error = if (e.statusCode == 403) "You do not have permission to do that." else e.message ?: "Request failed")
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(error = e.message ?: "Request failed")
            } finally {
                mutable.value = mutable.value.copy(loading = false, busy = false)
            }
        }
    }

    fun load() = run {
        val s = mutable.value
        val result = repository.tickets(s.statusFilter, s.search, 0); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(rows = result.rows, page = result.page, more = result.more)
    }

    fun more() = run {
        val s = mutable.value
        if (!s.more) return@run
        val result = repository.tickets(s.statusFilter, s.search, s.page + 1); currentCoroutineContext().ensureActive()
        require(result.page > s.page) { "The server repeated a page. Refresh the list." }
        mutable.value = mutable.value.copy(rows = (s.rows + result.rows).distinctBy { it.id }, page = result.page, more = result.more)
    }

    fun filter(status: String?) {
        if (mutable.value.statusFilter == status) return
        mutable.value = mutable.value.copy(statusFilter = status); load()
    }

    fun search(text: String) { mutable.value = mutable.value.copy(search = text) }
    fun applySearch() = load()

    fun open(id: String) = run {
        val detail = repository.detail(id); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(detail = detail, file = null)
    }

    fun close() { mutable.value = mutable.value.copy(detail = null, file = null, error = null) }

    fun create(subject: String, description: String, category: String, branchId: String?) = run(true) {
        val created = repository.create(subject, description, category, branchId); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(rows = listOf(created.summary) + mutable.value.rows.filterNot { it.id == created.summary.id },
            detail = created, completed = mutable.value.completed + 1, notice = "Ticket ${created.summary.number} created")
    }

    fun reply(message: String) = run(true) {
        val current = mutable.value.detail ?: error("Open a ticket first")
        val updated = repository.reply(current.summary.id, message); currentCoroutineContext().ensureActive()
        replaceDetail(updated, "Reply sent")
    }

    fun reopen(reason: String) = run(true) {
        val current = mutable.value.detail ?: error("Open a ticket first")
        require(current.summary.canReopen) { "Only resolved or closed tickets can be reopened" }
        val updated = repository.reopen(current.summary.id, reason); currentCoroutineContext().ensureActive()
        replaceDetail(updated, "Ticket reopened")
    }

    fun attach(fileName: String, mime: String, bytes: ByteArray) = run(true) {
        val current = mutable.value.detail ?: error("Open a ticket first")
        repository.upload(current.summary.id, fileName, mime, bytes, null); currentCoroutineContext().ensureActive()
        val updated = repository.detail(current.summary.id); currentCoroutineContext().ensureActive()
        replaceDetail(updated, "Attachment uploaded")
    }

    fun download(attachment: TicketAttachment) = run {
        val current = mutable.value.detail ?: error("Open a ticket first")
        val bytes = repository.download(current.summary.id, attachment.id); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(file = ReportFile(attachment.fileName, attachment.contentType, bytes))
    }

    fun fileError(message: String) { mutable.value = mutable.value.copy(error = message) }
    fun fileSaved(message: String) { mutable.value = mutable.value.copy(notice = message) }
    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }

    private fun replaceDetail(updated: TicketDetail, notice: String) {
        val s = mutable.value
        mutable.value = s.copy(detail = updated, notice = notice, completed = s.completed + 1,
            rows = s.rows.map { if (it.id == updated.summary.id) updated.summary else it })
    }
}
