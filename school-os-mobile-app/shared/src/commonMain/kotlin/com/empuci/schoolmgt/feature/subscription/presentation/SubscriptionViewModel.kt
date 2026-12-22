package com.empuci.schoolmgt.feature.subscription.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.feature.subscription.data.*
import com.empuci.schoolmgt.feature.subscription.domain.SubscriptionRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

data class SubscriptionState(
    val current: TenantSubscription? = null,
    val plans: List<SubscriptionPlan> = emptyList(),
    val resources: List<PlanResource> = emptyList(),
    val payments: List<SubscriptionPayment> = emptyList(),
    val providers: Map<String, String> = emptyMap(),
    val checked: Boolean = false,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val polling: Boolean = false,
    val error: String? = null,
    val errorStatus: Int? = null,
    val errorCode: String? = null,
    val notice: String? = null,
    val checkout: CheckoutSession? = null
) {
    val active: Boolean get() = current?.active == true

    /**
     * Only block the whole workspace when the backend explicitly reports an inactive
     * subscription. Permission errors (403 without SUBSCRIPTION_INACTIVE) or transient
     * failures for non-owner roles must NOT lock users out — the backend enforces
     * @RequiresActiveSubscription / @RequiresEntitlement on every protected call.
     */
    val explicitlyInactive: Boolean
        get() = (current != null && !current.active) || errorCode == "SUBSCRIPTION_INACTIVE"
}

/** A payment stays PENDING until the provider settles it; the app checks in the background. */
internal fun SubscriptionPayment.isPending(): Boolean = status.equals("PENDING", ignoreCase = true)

class SubscriptionViewModel(private val repository: SubscriptionRepository) : ViewModel() {

    private val _state = MutableStateFlow(SubscriptionState())
    val state = _state.asStateFlow()

    private var pollJob: Job? = null

    fun load() {
        if (_state.value.loading) return
        _state.value = _state.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val current = repository.current()
                val plans = runCatching { repository.plans() }.getOrDefault(emptyList())
                val resources = runCatching { repository.resources() }.getOrDefault(emptyList())
                val payments = runCatching { repository.payments() }.getOrDefault(emptyList())
                val providers = runCatching { repository.providers() }.getOrDefault(emptyMap())
                _state.value = _state.value.copy(
                    current = current, plans = plans, resources = resources, payments = payments,
                    providers = providers, checked = true, loading = false
                )
                startPolling()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val http = e as? com.empuci.schoolmgt.core.network.SchoolApiHttpException
                _state.value = _state.value.copy(
                    checked = true,
                    error = e.message ?: "Could not load subscription",
                    errorStatus = http?.statusCode,
                    errorCode = http?.code,
                    loading = false
                )
            }
        }
    }

    fun loadCurrent() {
        if (_state.value.checked || _state.value.loading) return
        _state.value = _state.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val current = repository.current()
                val payments = runCatching { repository.payments() }.getOrDefault(emptyList())
                _state.value = _state.value.copy(current = current, payments = payments,
                    checked = true, loading = false)
                startPolling()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val http = e as? com.empuci.schoolmgt.core.network.SchoolApiHttpException
                _state.value = _state.value.copy(
                    checked = true,
                    error = e.message ?: "Could not load subscription",
                    errorStatus = http?.statusCode,
                    errorCode = http?.code,
                    loading = false
                )
            }
        }
    }

    fun checkout(planId: String, months: Int, providerCode: String?, email: String?) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, error = null, notice = null)
        viewModelScope.launch {
            try {
                val session = repository.checkout(planId, months, providerCode, email)
                _state.value = _state.value.copy(busy = false, checkout = session)
                startPolling()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Checkout failed")
            }
        }
    }

    /** Automatic settlement check. The checkout stays open in-app while this runs. */
    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            _state.value = _state.value.copy(polling = true)
            var attempts = 0
            // Five minutes of checks, then the user can retry from the screen.
            while (isActive && attempts++ < 60) {
                try {
                    val payments = repository.payments()
                    val current = repository.current()
                    _state.value = _state.value.copy(payments = payments, current = current, error = null)
                    val pending = payments.filter { it.isPending() }
                    if (pending.isEmpty()) {
                        if (_state.value.checkout != null) {
                            _state.value = _state.value.copy(notice = "Payment confirmed. Thank you!")
                        }
                        break
                    }
                    // The backend verifies against the provider; already-settled references are harmless.
                    runCatching { repository.verify(pending.first().reference) }
                    delay(5_000)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.value = _state.value.copy(error = e.message ?: "Payment check failed")
                    delay(5_000)
                }
            }
            _state.value = _state.value.copy(polling = false, checkout = null)
        }
    }

    /** Manual single check, kept as a fallback when automatic checks are exhausted. */
    fun verify(reference: String) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try {
                repository.verify(reference)
                val payments = repository.payments()
                val current = repository.current()
                _state.value = _state.value.copy(busy = false, payments = payments, current = current,
                    notice = "Payment checked against the provider.")
                startPolling()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(busy = false, error = e.message ?: "Payment check failed")
            }
        }
    }

    /** Called when the in-app checkout surface reports that payment was completed. */
    fun checkoutFinished() {
        _state.value = _state.value.copy(checkout = null, notice = "Checking your payment…")
        startPolling()
    }

    fun reportCheckoutError(message: String) {
        _state.value = _state.value.copy(checkout = null, error = message)
    }

    fun clearCheckout() { _state.value = _state.value.copy(checkout = null) }
    fun clearNotice() { _state.value = _state.value.copy(notice = null) }
}
