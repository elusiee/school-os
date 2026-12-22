package com.empuci.schoolmgt.core.security

import com.empuci.schoolmgt.feature.auth.data.AuthApi
import com.empuci.schoolmgt.feature.auth.data.InvalidSessionException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    data class RestoreFailed(val message: String) : SessionState
    data class SignedIn(val session: UserSession) : SessionState
}

class SignInRequiredException : IllegalStateException("Please sign in again.")

/** SCHOOL_OWNER grants organization-scoped administration, not a reason to bypass API permissions. */
internal fun hasSchoolOwnerOrganizationRole(session: UserSession): Boolean =
    session.user.assignments.any { assignment ->
        assignment.role.systemRole &&
            assignment.role.name.equals("SCHOOL_OWNER", ignoreCase = true) &&
            assignment.scope.type == "ORGANIZATION" &&
            assignment.scope.organization?.id == session.user.organizationId
    }

class SessionManager(
    private val sessionStore: SessionStore,
    private val authApi: AuthApi
) {
    private val mutex = Mutex()

    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state = _state.asStateFlow()

    private val _activeBranchId = MutableStateFlow<String?>(null)
    val activeBranchId = _activeBranchId.asStateFlow()

    /** UI-only role focus for multi-role users (null = union of all applicable assignments). */
    private val _activeAssignmentId = MutableStateFlow<String?>(null)
    val activeAssignmentId = _activeAssignmentId.asStateFlow()

    /** Branch IDs returned by the authenticated school's /branches endpoint for the owner.
     * Kept in memory only; cleared on logout/new sign-in. The backend still authorizes every call.
     */
    private var verifiedOwnerCampusIds: Set<String> = emptySet()

    // Campus IDs obtained from this school's authenticated /branches or /organizations/me.
    // Only organization-scoped roles can use these in addition to explicit branch grants.
    private var verifiedOrganizationCampusIds: Set<String> = emptySet()

    private fun hasOrganizationAssignment(session: UserSession): Boolean =
        session.user.assignments.any { assignment ->
            assignment.scope.type == "ORGANIZATION" &&
                assignment.scope.organization?.id == session.user.organizationId
        }

    /** An explicitly assigned campus is known before any Compose screen loads. */
    private fun initialCampus(session: UserSession): String? =
        PermissionEvaluator.explicitBranches(session)
            .sortedWith(compareBy({ it.second.lowercase() }, { it.first }))
            .firstOrNull()?.first

    private fun isSameIdentity(current: UserSession, proposed: UserSession): Boolean =
        current.user.id == proposed.user.id &&
            current.user.organizationId == proposed.user.organizationId &&
            current.schoolSlug == proposed.schoolSlug &&
            current.refreshToken == proposed.refreshToken

    /** Register server-provided campus IDs for an organization-scoped user.
     * Caller must obtain these through authenticated, tenant-scoped endpoints.
     */
    fun setVerifiedOrganizationCampuses(organizationSession: UserSession, ids: Set<String>): Boolean {
        val current = (_state.value as? SessionState.SignedIn)?.session ?: return false
        if (!isSameIdentity(current, organizationSession) ||
            !hasOrganizationAssignment(current) ||
            !hasOrganizationAssignment(organizationSession)
        ) return false
        verifiedOrganizationCampusIds = ids
        val selected = _activeBranchId.value
        if (selected != null && selected !in ids &&
            PermissionEvaluator.explicitBranches(current).none { it.first == selected }
        ) _activeBranchId.value = null
        return true
    }

    fun setVerifiedOwnerCampuses(ownerSession: UserSession, ids: Set<String>): Boolean {
        val current = (_state.value as? SessionState.SignedIn)?.session ?: return false
        if (current.user.id != ownerSession.user.id ||
            current.user.organizationId != ownerSession.user.organizationId ||
            current.schoolSlug != ownerSession.schoolSlug ||
            current.refreshToken != ownerSession.refreshToken ||
            !hasSchoolOwnerOrganizationRole(ownerSession) ||
            !hasSchoolOwnerOrganizationRole(current)
        ) return false
        verifiedOwnerCampusIds = ids
        val selected = _activeBranchId.value
        if (selected != null &&
            selected !in ids &&
            PermissionEvaluator.explicitBranches(current).none { it.first == selected }
        ) _activeBranchId.value = null
        return true
    }

    suspend fun restoreSession() = mutex.withLock {
        if (_state.value is SessionState.SignedIn) return@withLock
        verifiedOwnerCampusIds = emptySet()
        verifiedOrganizationCampusIds = emptySet()
        _state.value = SessionState.Loading

        val saved = try {
            sessionStore.load()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.value = SessionState.RestoreFailed(
                "Cannot read the saved session. Please retry or sign out locally."
            )
            return@withLock
        }

        if (saved == null) {
            _activeBranchId.value = null
            _state.value = SessionState.SignedOut
            return@withLock
        }

        try {
            val validSession = if (authApi.isAccessTokenValid(saved)) {
                saved
            } else {
                saved.copy(accessToken = authApi.refreshAccessToken(saved)).also {
                    sessionStore.save(it)
                }
            }
            // Set branch context BEFORE notifying screen ViewModels of a signed-in session.
            _activeAssignmentId.value = null
            _activeBranchId.value = initialCampus(validSession)
            _state.value = SessionState.SignedIn(validSession)
        } catch (_: InvalidSessionException) {
            clearUnlocked()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.value = SessionState.RestoreFailed(
                "Cannot verify the session. Check your connection and retry."
            )
        }
    }

    suspend fun openSession(session: UserSession) = mutex.withLock {
        sessionStore.save(session)
        verifiedOwnerCampusIds = emptySet()
        verifiedOrganizationCampusIds = emptySet()
        _activeAssignmentId.value = null
        _activeBranchId.value = initialCampus(session)
        _state.value = SessionState.SignedIn(session)
    }

    /**
     * Coalesces parallel 401 responses into a single refresh.
     * An invalid refresh token signs out; transient errors do NOT sign out.
     */
    suspend fun refreshAfterUnauthorized(failedSession: UserSession): String = mutex.withLock {
        val current = (_state.value as? SessionState.SignedIn)?.session
            ?: throw SignInRequiredException()

        if (current.schoolSlug != failedSession.schoolSlug ||
            current.user.id != failedSession.user.id ||
            current.refreshToken != failedSession.refreshToken
        ) throw SignInRequiredException()

        // Another request already refreshed the same session.
        if (current.accessToken != failedSession.accessToken) {
            return@withLock current.accessToken
        }

        val newAccessToken = try {
            authApi.refreshAccessToken(current)
        } catch (_: InvalidSessionException) {
            clearUnlocked()
            throw SignInRequiredException()
        }

        val updated = current.copy(accessToken = newAccessToken)
        sessionStore.save(updated)
        _state.value = SessionState.SignedIn(updated)
        newAccessToken
    }

    suspend fun invalidateIfCurrentToken(accessToken: String) = mutex.withLock {
        val current = (_state.value as? SessionState.SignedIn)?.session
        if (current?.accessToken == accessToken) clearUnlocked()
    }

    /** Branch choices must be explicit assignments OR verified owner's school branch catalog.
     * Server-side tenant, branch and permission checks remain authoritative.
     */
    fun selectBranch(branchId: String?) {
        val current = (_state.value as? SessionState.SignedIn)?.session ?: return
        if (branchId == null ||
            PermissionEvaluator.explicitBranches(current).any { it.first == branchId } ||
            (hasSchoolOwnerOrganizationRole(current) && branchId in verifiedOwnerCampusIds) ||
            (hasOrganizationAssignment(current) && branchId in verifiedOrganizationCampusIds)
        ) {
            _activeBranchId.value = branchId
        }
    }

    /**
     * Call after the backend confirms a new campus was created for this school.
     * Without this, a school that started empty stays stuck with no working campus
     * and every branch-scoped screen (finance included) remains disabled.
     */
    fun registerCreatedCampus(id: String) {
        val current = (_state.value as? SessionState.SignedIn)?.session ?: return
        if (hasSchoolOwnerOrganizationRole(current)) {
            verifiedOwnerCampusIds = verifiedOwnerCampusIds + id
        } else if (hasOrganizationAssignment(current)) {
            verifiedOrganizationCampusIds = verifiedOrganizationCampusIds + id
        } else return
        selectBranch(id)
    }

    /**
     * Organization-scoped parent accounts have no branch grant in the token, but their
     * linked children belong to a campus. Backend branch authorization accepts an
     * organization assignment for that campus, so use it as the working context.
     */
    fun usePortalCampus(id: String) {
        val current = (_state.value as? SessionState.SignedIn)?.session ?: return
        if (!hasOrganizationAssignment(current)) return
        verifiedOrganizationCampusIds = verifiedOrganizationCampusIds + id
        selectBranch(id)
    }

    fun selectRoleFocus(assignmentId: String?) {
        val current = (_state.value as? SessionState.SignedIn)?.session ?: return
        if (assignmentId == null || current.user.assignments.any { it.assignmentId == assignmentId }) {
            _activeAssignmentId.value = assignmentId
        }
    }

    /** Device-local sign out; callers may separately attempt server token revocation. */
    suspend fun logout() = mutex.withLock { clearUnlocked() }

    private suspend fun clearUnlocked() {
        sessionStore.clear()
        verifiedOwnerCampusIds = emptySet()
        verifiedOrganizationCampusIds = emptySet()
        _activeAssignmentId.value = null
        _activeBranchId.value = null
        _state.value = SessionState.SignedOut
    }
}
