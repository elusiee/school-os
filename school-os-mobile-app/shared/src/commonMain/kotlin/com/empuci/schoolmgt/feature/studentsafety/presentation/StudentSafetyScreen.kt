package com.empuci.schoolmgt.feature.studentsafety.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.gate.data.*
import org.koin.compose.viewmodel.koinViewModel

private enum class SafetyTab(val label: String) { CAMPUS("On campus"), LATE("Late"), MOVEMENTS("Movements"), PICKUPS("Pickups") }

@Composable
fun StudentSafetyRoute(onBack: () -> Unit, vm: StudentSafetyViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(SafetyTab.CAMPUS) }
    val tabs = buildList {
        if (state.canCampus) add(SafetyTab.CAMPUS)
        if (state.canHistory) { add(SafetyTab.LATE); add(SafetyTab.MOVEMENTS) }
        if (state.canReports) add(SafetyTab.PICKUPS)
    }
    LaunchedEffect(tabs) { if (tabs.isNotEmpty() && tab !in tabs) tab = tabs.first() }

    SchoolOSScreen(
        title = "Student safety",
        onBack = onBack,
        subtitle = "Read-only presence and movements in your care",
        actions = {
            SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loading, description = "Refresh", icon = Icons.Default.Refresh)
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(SchoolOSSpace.lg),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
        ) {
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (!state.hasAccess) {
                item { SchoolOSEmptyState("No access", "Ask your administrator for on-campus or gate-history access.") }
                return@LazyColumn
            }

            state.dashboard?.let { d ->
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        SafetyStat("On site", d.currentlyOnCampus.toString(), Modifier.weight(1f))
                        SafetyStat("Late", d.lateArrivals.toString(), Modifier.weight(1f))
                        SafetyStat("Not yet in", d.notYetArrived.toString(), Modifier.weight(1f))
                    }
                }
            }

            item {
                SchoolOSTextField(state.search, { vm.setSearch(it); vm.refresh() }, "Search name or admission number")
            }

            if (tabs.size > 1) item {
                ScrollableTabRow(selectedTabIndex = tabs.indexOf(tab), edgePadding = 0.dp) {
                    tabs.forEach { t -> Tab(selected = t == tab, onClick = { tab = t }, text = { Text(t.label) }) }
                }
            }

            when (tab) {
                SafetyTab.CAMPUS -> {
                    if (state.campus.isEmpty() && !state.loading) item { SchoolOSEmptyState("No students on campus", "No on-campus records match your search.") }
                    items(state.campus, key = { it.studentProfileId ?: it.admissionNumber ?: it.eventTime.orEmpty() }) { e ->
                        SafetyRow(name = e.fullName, sub = listOfNotNull(e.classSectionName, e.admissionNumber).joinToString(" · "),
                            trailing = e.eventTime?.timeOnly().orEmpty(), badge = e.classification?.pretty())
                    }
                }
                SafetyTab.LATE -> {
                    if (state.late.isEmpty() && !state.loading) item { SchoolOSEmptyState("No late arrivals", "No late arrivals were recorded today.") }
                    items(state.late, key = { it.id ?: (it.eventTime + it.studentProfileId) }) { e ->
                        SafetyRow(name = listOfNotNull(e.firstName, e.lastName).joinToString(" ").ifBlank { "Student" },
                            sub = e.admissionNumber.orEmpty(), trailing = e.eventTime?.timeOnly().orEmpty(), badge = "Late")
                    }
                }
                SafetyTab.MOVEMENTS -> {
                    if (state.activity.content.isEmpty() && !state.loading) item { SchoolOSEmptyState("No movements", "No gate movements match your search.") }
                    items(state.activity.content, key = { it.id ?: (it.eventTime + it.studentProfileId) }) { e ->
                        SafetyRow(name = e.fullName, sub = listOfNotNull(e.classSectionName, e.admissionNumber).joinToString(" · "),
                            trailing = e.eventTime?.timeOnly().orEmpty(), badge = e.eventType?.pretty())
                    }
                }
                SafetyTab.PICKUPS -> {
                    if (state.pickups.content.isEmpty() && !state.loading) item { SchoolOSEmptyState("No pickup releases", "No pickup releases match your search.") }
                    items(state.pickups.content, key = { it.releaseId ?: it.admissionNumber.orEmpty() }) { r ->
                        SafetyRow(name = r.fullName, sub = listOfNotNull(r.classSectionName, r.collectorName).joinToString(" · "),
                            trailing = r.releaseTime?.timeOnly().orEmpty(), badge = r.releaseType?.pretty())
                    }
                }
            }
        }
    }
}

@Composable
private fun SafetyStat(label: String, value: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(modifier, shape = RoundedCornerShape(16.dp), color = cs.surfaceVariant) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = cs.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun SafetyRow(name: String, sub: String, trailing: String, badge: String?) {
    val cs = MaterialTheme.colorScheme
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }.joinToString("").ifBlank { "S" }
    SchoolOSCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = CircleShape, color = cs.primaryContainer, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) { Text(initials, color = cs.onPrimaryContainer, fontWeight = FontWeight.SemiBold) }
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                if (trailing.isNotBlank()) Text(trailing, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                badge?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = cs.primary) }
            }
        }
    }
}

private fun String.pretty(): String = lowercase().replace('_', ' ').replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
private fun String.timeOnly(): String = replace('T', ' ').take(16)
