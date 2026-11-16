package com.empuci.schoolmgt.feature.notifyadmin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolApiHttpException
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.feature.communication.CommChoice
import com.empuci.schoolmgt.feature.communication.CommunicationRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class NotifyAdminState(
    val branch: String? = null,
    val canView: Boolean = false, val canPublish: Boolean = false,
    val rows: List<SentAlert> = emptyList(), val page: Int = 0, val more: Boolean = false,
    val roles: List<CommChoice> = emptyList(),
    val users: List<CommChoice> = emptyList(), val usersPage: Int = 0, val usersMore: Boolean = false, val userSearch: String = "",
    val group: String = "EMAIL", val settings: Map<String, String> = emptyMap(), val settingsLoaded: Boolean = false,
    val loading: Boolean = false, val busy: Boolean = false, val error: String? = null,
    val notice: String? = null, val completed: Int = 0
)

class NotifyAdminViewModel(
    private val repository: NotifyAdminRepository,
    private val directory: CommunicationRepository,
    private val session: SessionManager
) : ViewModel() {
    private val mutable = MutableStateFlow(NotifyAdminState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            combine(session.state, session.activeBranchId) { s, b -> (s as? SessionState.SignedIn)?.session to b }
                .distinctUntilChanged().collect { (user, branch) ->
                    job?.cancel()
                    val active = if (user == null) null else branch
                    // Reading delivery settings needs ANNOUNCEMENT_VIEW; saving them or sending a test needs ANNOUNCEMENT_PUBLISH.
                    mutable.value = NotifyAdminState(
                        branch = active,
                        canView = user?.let { PermissionEvaluator.hasPermissionForMenu(it, branch, "ANNOUNCEMENT_VIEW") } == true,
                        canPublish = user?.let { PermissionEvaluator.hasPermissionForMenu(it, branch, "ANNOUNCEMENT_PUBLISH") } == true)
                    if (active != null) {
                        loadSent()
                        // The server has the final say on publishing; downgrade the local answer when it disagrees.
                        if (mutable.value.canPublish) viewModelScope.launch {
                            try {
                                val allowed = repository.hasPermission("ANNOUNCEMENT_PUBLISH", active)
                                if (allowed == false && mutable.value.branch == active) mutable.value = mutable.value.copy(canPublish = false)
                            } catch (e: CancellationException) { throw e } catch (_: Exception) { /* keep the local answer */ }
                        }
                    }
                }
        }
    }

    private fun run(write: Boolean = false, task: suspend () -> Unit) {
        val s = mutable.value
        if (s.loading || s.busy) return
        if (s.branch == null || session.activeBranchId.value != s.branch) {
            mutable.value = s.copy(error = "Select a campus first"); return
        }
        mutable.value = s.copy(loading = !write, busy = write, error = null)
        job = viewModelScope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SchoolApiHttpException) {
                mutable.value = mutable.value.copy(
                    error = if (e.statusCode == 403) "You do not have permission for this action." else e.message ?: "Request failed")
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(error = e.message ?: "Request failed")
            } finally {
                mutable.value = mutable.value.copy(loading = false, busy = false)
            }
        }
    }

    fun loadSent() = run {
        val result = repository.sent(0); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(rows = result.rows, page = result.page, more = result.more)
    }

    fun more() = run {
        val s = mutable.value
        if (!s.more) return@run
        val result = repository.sent(s.page + 1); currentCoroutineContext().ensureActive()
        require(result.page > s.page) { "The server repeated a page. Refresh the list." }
        mutable.value = mutable.value.copy(rows = (s.rows + result.rows).distinctBy { it.id }, page = result.page, more = result.more)
    }

    fun prepareAudience() = run {
        val roles = directory.roles(); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(roles = roles)
    }

    fun users(search: String, more: Boolean = false) = run {
        val s = mutable.value
        val result = directory.users(if (more) s.userSearch else search, if (more) s.usersPage + 1 else 0)
        currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(
            users = if (more) (s.users + result.rows).distinctBy { it.id } else result.rows,
            usersPage = result.page, usersMore = result.more, userSearch = if (more) s.userSearch else search)
    }

    fun send(title: String, message: String, role: String?, userId: String?) = run(true) {
        val alert = repository.send(title, message, userId, role); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(rows = listOf(alert) + mutable.value.rows.filterNot { it.id == alert.id },
            completed = mutable.value.completed + 1, notice = "Alert sent")
    }

    fun loadSettings(group: String) = run {
        val values = repository.settings(group); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(group = group, settings = values, settingsLoaded = true)
    }

    fun saveSettings(group: String, changes: Map<String, String>) = run(true) {
        require(mutable.value.canPublish) { "Publishing permission is required to change delivery settings" }
        repository.saveSettings(group, changes); currentCoroutineContext().ensureActive()
        val values = repository.settings(group); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(group = group, settings = values, settingsLoaded = true,
            completed = mutable.value.completed + 1, notice = "$group settings saved")
    }

    fun testEmail() = run(true) {
        require(mutable.value.canPublish) { "Publishing permission is required to send a test email" }
        val reply = repository.testEmail(); currentCoroutineContext().ensureActive()
        mutable.value = mutable.value.copy(notice = reply.trim().ifBlank { "Test email requested" }.take(160))
    }

    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }
}
