package com.empuci.schoolmgt.feature.dashboard.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.empuci.schoolmgt.core.security.*
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*

/**
 * "My access": everything the signed-in user can and cannot do in the current campus/school context, taken from the
 * backend's real per-operation requirements. Locked actions say exactly which permissions are missing.
 */
@Composable
internal fun AccessContent(
    modifier: Modifier,
    session: UserSession,
    contextName: String,
    permissions: List<String>,
    activeBranchId: String?,
    onOpenAccessAdmin: () -> Unit
) {
    val granted = remember(permissions) { permissions.toSet() }
    val decisions = remember(granted) { ENDPOINT_RULES.map { it to it.decide(granted) } }
    val allowedCount = decisions.count { it.second.allowed }
    var filter by rememberSaveable { mutableStateOf(0) }
    var codesOpen by rememberSaveable(contextName) { mutableStateOf(false) }
    val expanded = remember { mutableStateListOf<String>() }
    val roles = remember(session, activeBranchId) {
        session.user.assignments.filter {
            it.scope.type == "ORGANIZATION" || (it.scope.type == "BRANCH" && activeBranchId != null && it.scope.branch?.id == activeBranchId)
        }.map { it.role.name }.distinct()
    }
    val moduleOrder = remember { PERMISSION_MODULE_TITLES.keys.toList() }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = SchoolOSSize.contentMax).fillMaxWidth(), contentPadding = PaddingValues(SchoolOSSpace.screen),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            item { SchoolOSSectionHeading("My access", contextName) }
            item {
                SchoolOSHeroCard {
                    Text("$allowedCount of ${decisions.size}", style = MaterialTheme.typography.headlineMedium)
                    Text("actions available to you here", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(SchoolOSSpace.sm))
                    Text(if (roles.isEmpty()) "No role applies in this context." else "Roles: " + roles.joinToString(", "),
                        style = MaterialTheme.typography.labelMedium)
                }
            }
            if (ModuleAccess.visible("MANAGE_ACCESS", granted)) item {
                SchoolOSCenteredAction { SchoolOSButton("Manage users & access", onOpenAccessAdmin, Modifier) }
            }
            item {
                SchoolOSChoiceChips(listOf(0 to "Everything", 1 to "What I can do", 2 to "What I can't"), filter, { filter = it })
            }
            if (permissions.isEmpty()) item {
                SchoolOSStateCard("No permissions here", "Your roles do not grant any permission in this context. Ask a school administrator, or switch campus on Home.")
            }
            moduleOrder.forEach { module ->
                val all = decisions.filter { it.first.module == module }
                if (all.isEmpty()) return@forEach
                val shown = when (filter) { 1 -> all.filter { it.second.allowed }; 2 -> all.filter { !it.second.allowed }; else -> all }
                if (shown.isEmpty()) return@forEach
                val open = filter != 0 || module in expanded
                item(key = "module-$module") {
                    SchoolOSListRow(PERMISSION_MODULE_TITLES[module] ?: module, "${all.count { it.second.allowed }} of ${all.size} available",
                        onClick = { if (module in expanded) expanded.remove(module) else expanded.add(module) },
                        trailing = {
                            Icon(if (open) Icons.Default.ExpandMore else Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
                                Modifier.size(SchoolOSSize.icon), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        })
                }
                if (open) items(shown, key = { "${it.first.method} ${it.first.path}" }) { (rule, decision) ->
                    ActionRow(rule, decision)
                }
            }
            item {
                SchoolOSCollapsibleSection("Technical: permission codes", "${permissions.size} codes in this context", initiallyExpanded = false) {
                    if (permissions.isEmpty()) Text("None", style = MaterialTheme.typography.bodySmall)
                    permissions.sorted().forEach { code ->
                        Text("${permissionName(code)}  ·  $code", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionRow(rule: EndpointRule, decision: AccessDecision) {
    val needs = if (decision.allowed) null else "Needs: " + describeMissing(decision.missing)
    val extras = listOfNotNull(
        needs,
        if (rule.schoolWide) "Requires a school-wide role" else null,
        if (rule.ownChild) "Parents can also use this for their own child" else null
    ).joinToString("\n").ifBlank { null }
    Box(Modifier.padding(start = SchoolOSSpace.lg)) {
        SchoolOSListRow(rule.label, extras,
            trailing = { SchoolOSStatusPill(if (decision.allowed) "Allowed" else "Locked", if (decision.allowed) SchoolOSStatus.Success else SchoolOSStatus.Neutral) })
    }
}
