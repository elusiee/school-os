package com.empuci.schoolmgt.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.feature.access.data.model.RoleUpsertRequest
import com.empuci.schoolmgt.feature.access.domain.AccessRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

enum class StepStatus { DONE, SKIPPED, READY, WAITING, NO_ACCESS }

data class GuideState(
    val eligible: Boolean = false, val slug: String = "", val ownerId: String = "", val hasCampus: Boolean = false,
    val granted: Set<String> = emptySet(),
    val detected: Map<String, Boolean?> = emptyMap(), val confirmed: Set<String> = emptySet(), val skipped: Set<String> = emptySet(),
    val checking: Boolean = false, val checkedOnce: Boolean = false,
    val active: String? = null, val welcome: Boolean = false, val cardHidden: Boolean = false,
    val busy: Boolean = false, val error: String? = null, val notice: String? = null, val createdRoles: List<String> = emptyList()
) {
    fun isDone(id: String) = id in confirmed || detected[id] == true
    fun status(step: GuideStep): StepStatus = when {
        isDone(step.id) -> StepStatus.DONE
        step.id in skipped -> StepStatus.SKIPPED
        step.needs.any { !(isDone(it) || it in skipped) } -> StepStatus.WAITING
        !ModuleAccess.visible(step.target, granted) -> StepStatus.NO_ACCESS
        else -> StepStatus.READY
    }
    val required get() = GUIDE_STEPS.filter { !it.optional }
    val requiredDone get() = required.count { isDone(it.id) }
    val allRequiredDone get() = requiredDone == required.size
    val next: GuideStep? get() = GUIDE_STEPS.firstOrNull { status(it) == StepStatus.READY }
}

class OnboardingViewModel(
    private val probe: OnboardingProbe,
    private val store: OnboardingStore,
    private val roles: AccessRepository,
    private val session: SessionManager
) : ViewModel() {
    private val mutable = MutableStateFlow(GuideState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            combine(session.state, session.activeBranchId) { s, b -> (s as? SessionState.SignedIn)?.session to b }
                .distinctUntilChanged().collect { (user, branch) ->
                    job?.cancel()
                    if (user == null) { mutable.value = GuideState(); return@collect }
                    val granted = PermissionEvaluator.visiblePermissionCodes(user, branch).toSet()
                    val owner = user.user.assignments.any {
                        it.role.systemRole &&
                            it.role.name.equals("SCHOOL_OWNER", ignoreCase = true) &&
                            it.scope.type == "ORGANIZATION" &&
                            it.scope.organization?.id == user.user.organizationId
                    }
                    val eligible = owner || ("ROLE_CREATE" in granted && "USER_CREATE" in granted)
                    val slug = user.schoolSlug
                    val previous = mutable.value
                    mutable.value = GuideState(
                        eligible = eligible, slug = slug, ownerId = user.user.id, hasCampus = branch != null, granted = granted,
                        detected = if (previous.slug == slug) previous.detected else emptyMap(),
                        confirmed = store.confirmed(slug), skipped = store.skipped(slug), cardHidden = store.cardHidden(slug),
                        active = if (previous.slug == slug) previous.active else null)
                    if (eligible) refresh()
                }
        }
    }

    fun refresh() {
        val s = mutable.value
        if (!s.eligible || s.checking) return
        mutable.value = s.copy(checking = true)
        job = viewModelScope.launch {
            try {
                val found = probe.run(s.ownerId, s.hasCampus)
                val now = mutable.value
                val welcome = !now.checkedOnce && !store.welcomed(now.slug) && found.values.count { it == true } < GUIDE_STEPS.count { !it.optional }
                mutable.value = now.copy(detected = found, checkedOnce = true, welcome = welcome)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Checking is a convenience; the guide still works from the person's own confirmations.
            } finally {
                mutable.value = mutable.value.copy(checking = false)
            }
        }
    }

    fun startStep(id: String) { mutable.value = mutable.value.copy(active = id) }
    fun stopCoach() { mutable.value = mutable.value.copy(active = null) }

    fun confirm(id: String) {
        val s = mutable.value
        val ids = s.confirmed + id
        store.saveConfirmed(s.slug, ids)
        mutable.value = s.copy(confirmed = ids, skipped = s.skipped - id, active = if (s.active == id) null else s.active)
        store.saveSkipped(s.slug, s.skipped - id)
    }

    fun skip(id: String) {
        val s = mutable.value
        val ids = s.skipped + id
        store.saveSkipped(s.slug, ids)
        mutable.value = s.copy(skipped = ids, active = if (s.active == id) null else s.active)
    }

    fun reopen(id: String) {
        val s = mutable.value
        store.saveConfirmed(s.slug, s.confirmed - id); store.saveSkipped(s.slug, s.skipped - id)
        mutable.value = s.copy(confirmed = s.confirmed - id, skipped = s.skipped - id)
    }

    fun dismissWelcome() {
        val s = mutable.value
        store.setWelcomed(s.slug)
        mutable.value = s.copy(welcome = false)
    }

    fun hideCard() {
        val s = mutable.value
        store.setCardHidden(s.slug, true)
        mutable.value = s.copy(cardHidden = true)
    }

    fun showCard() {
        val s = mutable.value
        store.setCardHidden(s.slug, false)
        mutable.value = s.copy(cardHidden = false)
    }

    fun clearMessages() { mutable.value = mutable.value.copy(error = null, notice = null) }

    /** Creates the chosen starter roles (skipping names that already exist) from the backend-derived permission sets. */
    fun createStarterRoles(names: Set<String>) {
        val s = mutable.value
        if (s.busy || names.isEmpty()) return
        mutable.value = s.copy(busy = true, error = null, notice = null)
        viewModelScope.launch {
            val created = mutableListOf<String>()
            var failure: String? = null
            try {
                val known = PERMISSION_CATALOG.map { it.code }.toSet()
                val existing = roles.roles(SchoolRequestScope.ORGANIZATION).mapNotNull { it.name?.lowercase() }.toSet()
                for (starter in STARTER_ROLES.filter { it.name in names && it.name.lowercase() !in existing }) {
                    try {
                        roles.createRole(RoleUpsertRequest(starter.name, starter.description, starter.permissionCodes().filter { it in known }), SchoolRequestScope.ORGANIZATION)
                        created += starter.name
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failure = "Could not create ${starter.name}: ${e.message ?: "request failed"}"
                        break
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = failure ?: (e.message ?: "Could not create the starter roles")
            }
            val now = mutable.value
            mutable.value = now.copy(busy = false, createdRoles = now.createdRoles + created, error = failure,
                notice = if (created.isEmpty() && failure == null) "Those roles already exist." else if (created.isNotEmpty()) "Created: ${created.joinToString(", ")}" else null)
            refresh()
        }
    }
}
