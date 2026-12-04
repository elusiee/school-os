package com.empuci.schoolmgt.feature.legal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

data class LegalGateState(
    val checked: Boolean = false,
    val pending: LegalRequirement? = null,
    val busy: Boolean = false,
    val error: String? = null,
    val accepted: String? = null
)

/**
 * Startup reminder for users who may accept legal documents. Like the web LegalGate it never
 * locks the app: "Remind me later" only hides the prompt for the current app visit.
 */
class LegalGateViewModel(
    private val repository: LegalRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    private val mutable = MutableStateFlow(LegalGateState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            combine(sessionManager.state, sessionManager.activeBranchId) { state, branch ->
                val session = (state as? SessionState.SignedIn)?.session
                session != null && branch != null &&
                    (PermissionEvaluator.hasPermissionForMenu(session, branch, "LEGAL_VIEW") ||
                        PermissionEvaluator.hasPermissionForMenu(session, branch, "LEGAL_ACCEPT"))
            }.distinctUntilChanged().collect { enabled -> load(enabled) }
        }
    }

    private fun load(enabled: Boolean) = run(false) {
        if (!enabled) {
            mutable.value = LegalGateState(checked = true)
            return@run
        }
        val pending = repository.requirements().firstOrNull { it.pending }
        mutable.value = LegalGateState(checked = true, pending = pending)
    }

    private fun run(write: Boolean, task: suspend () -> Unit) {
        if (mutable.value.busy) return
        job?.cancel()
        mutable.value = mutable.value.copy(busy = write, error = null)
        job = viewModelScope.launch {
            try {
                task()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(checked = true, error = e.message ?: "Could not check legal agreements")
            } finally {
                mutable.value = mutable.value.copy(busy = false)
            }
        }
    }

    fun accept(requirement: LegalRequirement) = run(true) {
        repository.accept(requirement.versionId)
        val pending = repository.requirements().firstOrNull { it.pending }
        mutable.value = LegalGateState(checked = true, pending = pending, accepted = "${requirement.title} accepted")
    }

    fun retry() = load(true)
}

@Composable
fun LegalGate(content: @Composable () -> Unit) {
    val vm: LegalGateViewModel = koinViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    var deferred by rememberSaveable { mutableStateOf(false) }

    val requirement = state.pending?.takeIf { !deferred }
    if (!state.checked && state.error == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    content()

    requirement?.let { req ->
        AlertDialog(
            onDismissRequest = { deferred = true },
            title = { Text("Please review our agreements") },
            text = {
                Text(listOfNotNull(
                    req.title,
                    req.versionLabel?.let { "Version $it" },
                    req.effectiveDate?.let { "Effective $it" }
                ).joinToString("\n") + "\n\nYou can read the full text any time under Profile → Legal & privacy. " +
                    "You may continue without accepting; we will remind you again next time.")
            },
            confirmButton = {
                TextButton(onClick = { vm.accept(req) }, enabled = !state.busy) {
                    Text(if (state.busy) "Working…" else "Accept")
                }
            },
            dismissButton = {
                TextButton(onClick = { deferred = true }) { Text("Remind me later") }
            }
        )
    }
    if (state.error != null && state.pending == null && !deferred) {
        AlertDialog(
            onDismissRequest = { deferred = true },
            title = { Text("Legal agreements") },
            text = { Text(state.error ?: "Could not check legal agreements") },
            confirmButton = { TextButton(onClick = { vm.retry() }) { Text("Try again") } },
            dismissButton = { TextButton(onClick = { deferred = true }) { Text("Continue anyway") } }
        )
    }
}
