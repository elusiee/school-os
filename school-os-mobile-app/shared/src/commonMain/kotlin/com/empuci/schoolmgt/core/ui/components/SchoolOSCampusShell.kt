package com.empuci.schoolmgt.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.UserSession
import com.empuci.schoolmgt.core.security.hasSchoolOwnerOrganizationRole
import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.call.body
import kotlinx.serialization.Serializable
import kotlinx.coroutines.CancellationException
import org.koin.compose.koinInject

internal data class SchoolOSCampusChoice(val branchId: String?, val label: String)

@Serializable
private data class ScopedCampusResponse(
    val id: String,
    val name: String,
    val isDefault: Boolean? = null
)

@Serializable
private data class OrganizationCampusResponse(val defaultBranchId: String? = null)

private val uuidPattern = Regex("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}")

private fun hasOrganizationAssignment(session: UserSession) = session.user.assignments.any {
    it.scope.type == "ORGANIZATION" && it.scope.organization?.id == session.user.organizationId
}

/** Only explicit branch grants; no synthetic Whole-school choice that loses activeBranchId. */
internal fun allowedCampusChoices(session: UserSession): List<SchoolOSCampusChoice> =
    PermissionEvaluator.explicitBranches(session)
        .sortedWith(compareBy({ it.second.lowercase() }, { it.first }))
        .map { (id, name) -> SchoolOSCampusChoice(id, name) }

/** One branch assignment = silent, explicit default context. School Owner always has a switcher. */
@Composable
fun SchoolOSCampusShell(session: UserSession, content: @Composable () -> Unit) {
    val manager = koinInject<SessionManager>()
    val api = koinInject<AuthenticatedSchoolApiClient>()
    val activeBranchId by manager.activeBranchId.collectAsStateWithLifecycle()
    val isOwner = remember(session) { hasSchoolOwnerOrganizationRole(session) }
    val orgGrant = remember(session) { hasOrganizationAssignment(session) }
    val initialChoices = remember(session) { allowedCampusChoices(session) }
    // Org-wide grants may not have branch IDs embedded in their JWT/login assignments.
    val requiresDiscovery = orgGrant && (isOwner || initialChoices.isEmpty() ||
        (session.user.assignments.size > 1 && session.user.assignments.any {
            "BRANCH_VIEW" in it.permissions && it.scope.type == "ORGANIZATION"
        }))
    var choices by remember(session.schoolSlug, session.user.id, session.refreshToken) {
        mutableStateOf(if (isOwner) emptyList() else initialChoices)
    }
    var discovering by remember(session.schoolSlug, session.user.id, session.refreshToken) {
        mutableStateOf(requiresDiscovery)
    }
    var error by remember(session.schoolSlug, session.user.id, session.refreshToken) {
        mutableStateOf<String?>(null)
    }
    var retryVersion by remember(session.schoolSlug, session.user.id, session.refreshToken) { mutableStateOf(0) }
    var expanded by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<SchoolOSCampusChoice?>(null) }

    LaunchedEffect(session.schoolSlug, session.user.id, session.refreshToken, requiresDiscovery, retryVersion) {
        if (!requiresDiscovery) return@LaunchedEffect
        discovering = true
        error = null
        try {
            val orgCodes = session.user.assignments.filter {
                it.scope.type == "ORGANIZATION" &&
                    it.scope.organization?.id == session.user.organizationId
            }.flatMap { it.permissions }.toSet()

            if ("BRANCH_VIEW" in orgCodes) {
                val campuses: List<ScopedCampusResponse> =
                    api.get("/branches", SchoolRequestScope.ORGANIZATION).body()
                val sorted = campuses
                    .filter { uuidPattern.matches(it.id) && it.name.isNotBlank() }
                    .distinctBy { it.id }
                    .sortedWith(compareByDescending<ScopedCampusResponse> { it.isDefault == true }
                        .thenBy { it.name.lowercase() })
                val verified = sorted.map { it.id }.toSet()
                val accepted = if (isOwner) manager.setVerifiedOwnerCampuses(session, verified)
                    else manager.setVerifiedOrganizationCampuses(session, verified)
                if (accepted) {
                    choices = sorted.map { SchoolOSCampusChoice(it.id, it.name) }
                    // Do not make UI consumers load before activeBranchId is selected.
                    if (manager.activeBranchId.value !in verified && sorted.isNotEmpty()) {
                        manager.selectBranch(sorted.first().id)
                    }
                    if (sorted.isEmpty()) error = "This school has no available campuses."
                }
            } else if (!isOwner && "SCHOOL_VIEW" in orgCodes) {
                // A school-level role may be able to see its default branch without
                // permission to list every branch. No branch ID is guessed locally.
                val school: OrganizationCampusResponse =
                    api.get("/organizations/me", SchoolRequestScope.ORGANIZATION).body()
                val defaultId = school.defaultBranchId?.takeIf { uuidPattern.matches(it) }
                if (defaultId == null) {
                    error = "No default campus is configured for this school. Contact an administrator."
                } else if (manager.setVerifiedOrganizationCampuses(session, setOf(defaultId))) {
                    choices = listOf(SchoolOSCampusChoice(defaultId, "Default campus"))
                    manager.selectBranch(defaultId)
                }
            } else {
                error = "Your role has no campus lookup permission. Ask an administrator to assign a campus or grant access to the school profile."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Could not determine your campus. Check connectivity and retry. ${e.message.orEmpty()}"
        } finally {
            discovering = false
        }
    }

    // Extra protection for role changes within the same login. Normal single-campus
    // selections are already initialized by SessionManager before SignedIn is emitted.
    LaunchedEffect(session.schoolSlug, session.user.id, initialChoices, activeBranchId) {
        if (!requiresDiscovery && initialChoices.isNotEmpty() &&
            initialChoices.none { it.branchId == activeBranchId }) {
            manager.selectBranch(initialChoices.first().branchId)
        }
    }

    val showSwitcher = isOwner || (session.user.assignments.size > 1 && choices.size > 1)
    // Parent self-service and other organization-only features do not need a campus.
    // Do not block them when no campus-discovery permission is available.
    val needsBranchFeatures = session.user.assignments.any { assignment ->
        assignment.permissions.any { code -> code in setOf(
            "ASSESSMENT_VIEW", "ASSESSMENT_CONFIG_MANAGE", "SCORE_CREATE", "SCORE_VIEW",
            "STUDENT_VIEW", "STUDENT_CREATE", "STUDENT_UPDATE",
            "CLASS_VIEW", "CLASS_SECTION_VIEW", "SUBJECT_VIEW", "TERM_VIEW",
            "ATTENDANCE_MARK", "ATTENDANCE_VIEW", "STAFF_VIEW", "STAFF_CREATE"
        ) }
    }
    Column(Modifier.fillMaxSize()) {
        if (showSwitcher) {
            val selected = choices.firstOrNull { it.branchId == activeBranchId }
            Box(Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm)) {
                Surface(onClick = { expanded = true }, enabled = !discovering && choices.isNotEmpty(),
                    shape = SchoolOSShape.card, color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = SchoolOSSize.hairline, modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                        SchoolOSIconTile(Icons.Filled.Business, size = SchoolOSSize.iconAction)
                        Column(Modifier.weight(1f)) {
                            Text("WORKING CAMPUS", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold)
                            Text(selected?.label ?: if (discovering) "Loading campus..." else "Campus unavailable",
                                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (discovering) CircularProgressIndicator(Modifier.size(SchoolOSSize.buttonIcon),
                            strokeWidth = SchoolOSSize.progressStroke)
                        else Icon(Icons.Filled.KeyboardArrowDown, "Change campus", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false },
                    tonalElevation = SchoolOSSpace.none, shadowElevation = SchoolOSSpace.none,
                    border = androidx.compose.foundation.BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outline)) {
                    choices.forEach { choice ->
                        DropdownMenuItem(text = { Text(choice.label, maxLines = 1,
                            overflow = TextOverflow.Ellipsis) },
                            onClick = {
                                expanded = false
                                if (choice.branchId != activeBranchId) pending = choice
                            })
                    }
                }
            }
        }
        val awaitingDefault = requiresDiscovery && activeBranchId == null &&
            (isOwner || needsBranchFeatures)
        when {
            awaitingDefault && discovering -> Box(Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.TopCenter) { androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth()) }
            awaitingDefault && error != null -> Column(Modifier.weight(1f).fillMaxWidth()
                .padding(SchoolOSSpace.xl), verticalArrangement = Arrangement.Center) {
                Text("Campus setup needed", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface)
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium)
                SchoolOSButton("Try again", { retryVersion++ }, style = SchoolOSButtonStyle.Secondary)
            }
            else -> Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
    }

    pending?.let { choice ->
        AlertDialog(
            tonalElevation = SchoolOSSpace.none,
            onDismissRequest = { pending = null },
            title = { Text("Change working campus?") },
            text = { Text("Switch to ${choice.label}? Save unfinished work first. " +
                "Attendance saved on this device will stay in its original campus queue.") },
            confirmButton = {
                TextButton(onClick = {
                    manager.selectBranch(choice.branchId)
                    pending = null
                }) { Text("Switch campus") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } }
        )
    }
}
