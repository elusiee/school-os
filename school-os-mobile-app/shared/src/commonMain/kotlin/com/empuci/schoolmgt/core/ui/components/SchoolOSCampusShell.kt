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
import androidx.compose.runtime.rememberCoroutineScope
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
import com.empuci.schoolmgt.feature.settings.SchoolSettingsStore
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import io.ktor.client.call.body
import kotlinx.serialization.Serializable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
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

/** Parent-only identities use relationship-scoped parent-portal endpoints and need no campus context. */
internal fun isParentPortalOnlyAssignment(assignment: com.empuci.schoolmgt.feature.auth.data.model.RoleAssignmentDto): Boolean =
    "PARENT_PORTAL_VIEW" in assignment.permissions &&
        "BRANCH_VIEW" !in assignment.permissions &&
        !(assignment.role.systemRole && assignment.role.name.equals("SCHOOL_OWNER", ignoreCase = true))

internal fun requiresCampusDiscovery(session: UserSession): Boolean {
    val isOwner = hasSchoolOwnerOrganizationRole(session)
    val orgGrant = hasOrganizationAssignment(session)
    val initialChoices = allowedCampusChoices(session)
    val isParentOnly = session.user.assignments.isNotEmpty() &&
        session.user.assignments.all(::isParentPortalOnlyAssignment)
    // Org-wide grants may not have branch IDs embedded in their JWT/login assignments.
    return !isParentOnly && orgGrant && (isOwner || initialChoices.isEmpty() ||
        (session.user.assignments.size > 1 && session.user.assignments.any {
            "BRANCH_VIEW" in it.permissions && it.scope.type == "ORGANIZATION"
        }))
}

/** One branch assignment = silent, explicit default context. School Owner always has a switcher. */
@Composable
fun SchoolOSCampusShell(session: UserSession, content: @Composable () -> Unit) {
    val manager = koinInject<SessionManager>()
    val api = koinInject<AuthenticatedSchoolApiClient>()
    val settingsStore = koinInject<SchoolSettingsStore>()
    val scope = rememberCoroutineScope()
    val activeBranchId by manager.activeBranchId.collectAsStateWithLifecycle()
    val activeAssignmentId by manager.activeAssignmentId.collectAsStateWithLifecycle()
    val schoolProfile by settingsStore.profile.collectAsStateWithLifecycle()
    val pendingDeletion = (schoolProfile?.raw?.get("lifecycleStatus") as? JsonPrimitive)
        ?.contentOrNull?.equals("PENDING_DELETION", ignoreCase = true) == true
    val isOwner = remember(session) { hasSchoolOwnerOrganizationRole(session) }
    val initialChoices = remember(session) { allowedCampusChoices(session) }
    val requiresDiscovery = remember(session) { requiresCampusDiscovery(session) }
    val isFocusedParent = remember(session, activeAssignmentId) {
        activeAssignmentId != null && session.user.assignments.firstOrNull { it.assignmentId == activeAssignmentId }
            ?.let(::isParentPortalOnlyAssignment) == true
    }
    var roleMenuExpanded by remember { mutableStateOf(false) }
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
    val showRoleFocus = session.user.assignments.size > 1
    Column(Modifier.fillMaxSize()) {
        if (pendingDeletion) {
            Surface(
                Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.xs),
                shape = SchoolOSShape.card,
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Column(Modifier.padding(SchoolOSSpace.md), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    Text(
                        "School scheduled for deletion",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Review ready data exports or cancel deletion in School Data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
        if (showRoleFocus) {
            val focusedAssignment = session.user.assignments.firstOrNull { it.assignmentId == activeAssignmentId }
            val roleLabel = focusedAssignment?.let { a ->
                val scopeName = when (a.scope.type) {
                    "ORGANIZATION" -> "All campuses"
                    else -> a.scope.branch?.name ?: "Branch"
                }
                "${a.role.name.replace('_', ' ')} · $scopeName"
            } ?: "All roles"
            Box(Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.xs)) {
                Surface(
                    onClick = { roleMenuExpanded = true },
                    shape = SchoolOSShape.card,
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("ROLE FOCUS", color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            Text(roleLabel, color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.Filled.KeyboardArrowDown, "Switch role focus", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                DropdownMenu(
                    expanded = roleMenuExpanded,
                    onDismissRequest = { roleMenuExpanded = false },
                    tonalElevation = SchoolOSSpace.none,
                    shadowElevation = SchoolOSSpace.none,
                    border = androidx.compose.foundation.BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outline)
                ) {
                    DropdownMenuItem(
                        text = { Text("All roles (combined access)") },
                        onClick = {
                            roleMenuExpanded = false
                            manager.selectRoleFocus(null)
                        }
                    )
                    session.user.assignments.forEach { a ->
                        val scopeName = when (a.scope.type) {
                            "ORGANIZATION" -> "All campuses"
                            else -> a.scope.branch?.name ?: "Branch"
                        }
                        DropdownMenuItem(
                            text = { Text("${a.role.name.replace('_', ' ')} · $scopeName", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            onClick = {
                                roleMenuExpanded = false
                                manager.selectRoleFocus(a.assignmentId)
                                if (a.scope.type == "BRANCH" && a.scope.branch?.id != null) {
                                    manager.selectBranch(a.scope.branch.id)
                                }
                            }
                        )
                    }
                }
            }
        }
        if (showSwitcher && !isFocusedParent) {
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
        // Campus discovery is informational, never a login gate. A school with no branch yet
        // must still be able to sign in and reach the screens that create/manage campuses.
        if (requiresDiscovery && discovering && activeBranchId == null) {
            androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (requiresDiscovery && error != null) {
            Surface(
                Modifier.fillMaxWidth().padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm),
                shape = SchoolOSShape.card,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(Modifier.padding(SchoolOSSpace.md), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    Text("Campus setup needed", style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface)
                    Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        SchoolOSButton("Try again", { retryVersion++ }, style = SchoolOSButtonStyle.Secondary)
                        SchoolOSOutlinedButton({ scope.launch { manager.logout() } }) { Text("Sign out") }
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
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
