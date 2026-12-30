package com.empuci.schoolmgt.feature.childsafety.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.childsafety.data.*
import org.koin.compose.viewmodel.koinViewModel

private class PickupForms {
    var type by mutableStateOf("SELF")
    var collectorName by mutableStateOf("")
    var relationship by mutableStateOf("")
    var phone by mutableStateOf("")
    var validDays by mutableStateOf("30")
    var cancelReason by mutableStateOf("")
}
@Composable
fun ChildSafetyRoute(onBack: () -> Unit, vm: ChildSafetyViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val forms = remember { PickupForms() }
    var cancelConfirmId by remember { mutableStateOf<String?>(null) }
    var cancelConfirmName by remember { mutableStateOf("") }
    SchoolOSScreen(
        title = "Child safety & pickup",
        onBack = onBack,
        subtitle = "Presence, pickup authorizations and movement timeline",
        actions = {
            SchoolOSIconAction(onClick = vm::refresh, enabled = !state.loading && !state.busy,
                description = "Refresh", icon = Icons.Default.Refresh)
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(SchoolOSSpace.lg),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
        ) {
            state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            if (!state.can("PARENT_PORTAL_VIEW")) {
                item { SchoolOSEmptyState("Parent portal not available", "Your account does not have parent portal access.") }
                return@LazyColumn
            }

            item { SchoolOSSectionHeading("My children", "Cross-campus links") }
            if (state.children.isEmpty()) {
                item { SchoolOSEmptyState("No children linked yet", "Ask your school to link a child to your account.") }
                return@LazyColumn
            }
            item {
                SchoolOSDropdownField(
                    "Child",
                    state.selectedChild?.displayLabel.orEmpty(),
                    state.children.map { it.studentProfileId.orEmpty() to it.displayLabel },
                    vm::selectChild
                )
            }

            state.issued?.let { issued ->
                item {
                    SchoolOSPanel {
                        SchoolOSSectionHeading("Pickup credential created", "Shown once — save it before leaving this screen")
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            SchoolOSQrCode(issued.qrPayload, size = 220.dp)
                        }
                        SchoolOSKeyValueRow("Code", issued.credentialCode.orEmpty())
                        SchoolOSKeyValueRow("Secret", issued.credentialSecret.orEmpty())
                        SchoolOSKeyValueRow("Expires", issued.expiresAt.orEmpty())
                        Text("The secret cannot be retrieved again after you close this card.",
                            style = MaterialTheme.typography.bodySmall)
                        SchoolOSOutlinedButton(onClick = vm::dismissIssued) { Text("Done") }
                    }
                }
            }

            state.summary?.let { summary ->
                item { SchoolOSSectionHeading("Today's presence", summary.fullName) }
                item {
                    val photoBitmap = remember(state.childPhotoBytes) { state.childPhotoBytes?.let { decodeImageBitmap(it) } }
                    SchoolOSPanel {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (photoBitmap != null) {
                                Image(
                                    bitmap = photoBitmap,
                                    contentDescription = summary.fullName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(56.dp).clip(CircleShape)
                                )
                            } else {
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(56.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                }
                            }
                            Column(Modifier.weight(1f)) {
                                Text(summary.fullName, style = MaterialTheme.typography.titleMedium)
                                Text(if (summary.presenceStatus == "INSIDE") "On campus" else "Off campus", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        SchoolOSKeyValueRow("Admission", summary.admissionNumber.orEmpty())
                        SchoolOSKeyValueRow("Class", summary.classSectionName.orEmpty())
                        SchoolOSKeyValueRow("Branch", summary.branchName.orEmpty())
                        SchoolOSKeyValueRow("Status", if (summary.presenceStatus == "INSIDE") "On campus" else "Off campus")
                        SchoolOSKeyValueRow("Arrived", summary.arrivalAt.orEmpty())
                        SchoolOSKeyValueRow("Departed", summary.departureAt.orEmpty())
                        summary.arrivalClassification?.let { SchoolOSKeyValueRow("Arrival", it) }
                        summary.branchTimezone?.let { SchoolOSKeyValueRow("Branch timezone", it) }
                    }
                }
            }

            item { SchoolOSSectionHeading("Pickup preference", "School requirements cannot be overridden by parent preferences") }
            item {
                SchoolOSPanel {
                    Text(
                        "Enable pickup verification for this child or for the currently linked child set. Later links are not added automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        SchoolOSButton("Require pickup for this child", onClick = { vm.updatePickupPreference(true, false) }, enabled = !state.busy)
                        SchoolOSOutlinedButton(onClick = { vm.updatePickupPreference(true, true) }, enabled = !state.busy) { Text("Require for all linked") }
                    }
                    SchoolOSTextButton(onClick = { vm.updatePickupPreference(false, false) }, enabled = !state.busy) { Text("Disable preference for this child") }
                }
            }

            item { SchoolOSSectionHeading("Authorize a pickup", "Creates a one-time code and QR for the collector") }
            item {
                SchoolOSPanel {
                    SchoolOSChoiceField("Authorization type", listOf("SELF" to "Myself", "DELEGATED" to "Someone else"),
                        forms.type, { forms.type = it })
                    if (forms.type == "DELEGATED") {
                        SchoolOSTextField(forms.collectorName, { forms.collectorName = it }, "Collector full name")
                        SchoolOSTextField(forms.relationship, { forms.relationship = it }, "Relationship to child")
                        SchoolOSTextField(forms.phone, { forms.phone = it }, "Collector phone (optional)")
                    }
                    SchoolOSTextField(forms.validDays, { forms.validDays = it }, "Valid for (1–30 days)")
                    val days = forms.validDays.toIntOrNull()
                    SchoolOSButton("Authorize pickup", onClick = {
                        vm.authorize(forms.type, forms.collectorName, forms.relationship, forms.phone, days ?: 30)
                    }, enabled = !state.busy && days != null && days in 1..30
                        && (forms.type == "SELF" || forms.collectorName.isNotBlank()))
                }
            }

            item { SchoolOSSectionHeading("Pickup authorizations", "Active and past authorizations for this child") }
            if (state.authorizations.isEmpty()) {
                item { Text("No authorizations yet.", style = MaterialTheme.typography.bodySmall) }
            } else items(state.authorizations) { authorization ->
                SchoolOSListRow(
                    authorization.collectorName?.takeIf { it.isNotBlank() } ?: "Myself",
                    listOfNotNull(authorization.authorizationType, authorization.status,
                        authorization.expiresAt?.let { "Expires $it" }).joinToString(" · "),
                    trailing = if (authorization.status == "ACTIVE") ({
                        SchoolOSTextButton(onClick = { cancelConfirmId = authorization.authorizationId; cancelConfirmName = authorization.collectorName?.takeIf { it.isNotBlank() } ?: "this collector" }) {
                            Text("Cancel")
                        }
                    }) else null
                )
            }

            item { SchoolOSSectionHeading("Movement timeline", "Recent gate activity and releases") }
            if (state.timeline.isEmpty()) {
                item { SchoolOSEmptyState("No recent gate activity", "Arrivals, departures and releases will appear here.") }
            } else items(state.timeline) { entry ->
                SchoolOSListRow(
                    entry.eventType?.replace('_', ' ')?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Event",
                    listOfNotNull(entry.eventTime, entry.classification, entry.status,
                        entry.collectorName?.let { "Collector: $it" }).joinToString(" · ")
                )
            }
        }
    }

    if (cancelConfirmId != null) {
        AlertDialog(
            onDismissRequest = { if (!state.busy) { cancelConfirmId = null } },
            title = { Text("Cancel pickup authorization?") },
            text = { Text("Cancel pickup authorization for ${cancelConfirmName}? This cannot be undone.") },
            confirmButton = {
                SchoolOSTextButton(onClick = {
                    val id = cancelConfirmId ?: return@SchoolOSTextButton
                    cancelConfirmId = null
                    vm.cancel(id, forms.cancelReason)
                }, enabled = !state.busy) { Text("Cancel authorization") }
            },
            dismissButton = { SchoolOSTextButton(onClick = { cancelConfirmId = null }, enabled = !state.busy) { Text("Keep") } }
        )
    }
}
