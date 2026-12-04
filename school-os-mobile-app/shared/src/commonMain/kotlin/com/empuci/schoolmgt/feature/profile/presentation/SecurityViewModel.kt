package com.empuci.schoolmgt.feature.profile.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.feature.profile.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class SecurityState(
    val status: TwoFactorStatusDto? = null,
    val setup: TwoFactorSetupDto? = null,
    val recoveryCodes: List<String> = emptyList(),
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val notice: String? = null,
)

class SecurityViewModel(private val api: SecurityApi): ViewModel() {
    private val mutable = MutableStateFlow(SecurityState())
    val state = mutable.asStateFlow()
    init { refresh() }

    fun refresh() { if (mutable.value.loading) return; mutable.value = mutable.value.copy(loading = true, error = null); viewModelScope.launch {
        try { mutable.value = mutable.value.copy(status = api.status(), loading = false) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { mutable.value = mutable.value.copy(loading = false, error = e.message ?: "Unable to load security status.") }
    } }

    private fun run(busy:Boolean=true, block:suspend ()->Unit) { if (mutable.value.busy || mutable.value.loading) return; mutable.value = mutable.value.copy(busy=busy, error=null, notice=null); viewModelScope.launch {
        try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { mutable.value = mutable.value.copy(error = e.message ?: "Request failed") } finally { mutable.value = mutable.value.copy(busy=false) }
    } }

    fun setup() = run { mutable.value = mutable.value.copy(setup = api.setup(), notice = "Scan the secret/URI in your authenticator app, then confirm.") }
    fun confirm(code:String) = run { val res = api.confirm(code); mutable.value = mutable.value.copy(setup = null, recoveryCodes = res.recoveryCodes, status = api.status(), notice = "Two-factor authentication enabled.") }
    fun disable(password:String, code:String) = run { api.disable(password, code); mutable.value = mutable.value.copy(setup = null, recoveryCodes = emptyList(), status = api.status(), notice = "Two-factor authentication disabled.") }
    fun regenerateRecoveryCodes(code:String) = run { val res = api.regenerateRecoveryCodes(code); mutable.value = mutable.value.copy(recoveryCodes = res.recoveryCodes, status = api.status(), notice = "Recovery codes regenerated.") }
    fun changePassword(current:String, next:String) = run { api.changePassword(current, next); mutable.value = mutable.value.copy(notice = "Password changed.") }
    fun clearNotice() { mutable.value = mutable.value.copy(notice = null) }
}
