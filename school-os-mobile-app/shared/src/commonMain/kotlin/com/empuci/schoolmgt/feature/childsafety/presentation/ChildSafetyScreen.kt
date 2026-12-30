package com.empuci.schoolmgt.feature.childsafety.presentation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.koin.compose.viewmodel.koinViewModel

private class PickupForms {
    var type by mutableStateOf("SELF")
    var collectorName by mutableStateOf("")
    var relationship by mutableStateOf("")
    var phone by mutableStateOf("")
    var validDays by mutableStateOf("30")
    var cancelReason by mutableStateOf("")
    var weekdays by mutableStateOf((1..7).toSet())
    var limitHours by mutableStateOf(false)
    var startHour by mutableStateOf("2")
    var startMinute by mutableStateOf("00")
    var startPeriod by mutableStateOf("PM")
    var endHour by mutableStateOf("6")
    var endMinute by mutableStateOf("00")
    var endPeriod by mutableStateOf("PM")

    fun startTime(): String? = if (limitHours) to24Hour(startHour, startMinute, startPeriod) else null
    fun endTime(): String? = if (limitHours) to24Hour(endHour, endMinute, endPeriod) else null

    private fun to24Hour(hour: String, minute: String, period: String): String {
        val hour24 = (hour.toIntOrNull() ?: 12) % 12 + if (period == "PM") 12 else 0
        return "${hour24.toString().padStart(2, '0')}:$minute"
    }

    fun loadPreference(expression: Map<String, kotlinx.serialization.json.JsonElement>) {
        val root = expression["root"] as? JsonObject ?: return
        val conditions = (root["children"] as? JsonArray)
            ?.mapNotNull { it as? JsonObject }
            ?: listOf(root)
        val weekdayCondition = conditions.firstOrNull {
            it["type"]?.jsonPrimitive?.contentOrNull == "WEEKDAY"
        }
        val savedWeekdays = (weekdayCondition?.get("values") as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull?.toIntOrNull() }
            ?.filter { it in 1..7 }
            ?.toSet()
        if (!savedWeekdays.isNullOrEmpty()) weekdays = savedWeekdays

        val timeCondition = conditions.firstOrNull {
            it["type"]?.jsonPrimitive?.contentOrNull == "TIME_RANGE"
        }
        val start = timeCondition?.get("start")?.jsonPrimitive?.contentOrNull?.toTimeFields()
        val end = timeCondition?.get("end")?.jsonPrimitive?.contentOrNull?.toTimeFields()
        if (start != null && end != null) {
            startHour = start.first
            startMinute = start.second
            startPeriod = start.third
            endHour = end.first
            endMinute = end.second
            endPeriod = end.third
            limitHours = true
        } else {
            limitHours = false
        }
    }
}

@Composable
private fun ParentSchoolRestrictionIndicator(
    reason: String?,
    onShowReason: (String) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs),
    ) {
        Text(
            "Restricted to leave by School",
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
        IconButton(onClick = {
            onShowReason(reason?.takeIf { it.isNotBlank() }
                ?: "A school dismissal restriction is active.")
        }) {
            Icon(Icons.Default.Info, contentDescription = "School restriction details")
        }
    }
}

@Composable
fun ChildSafetyRoute(onBack: () -> Unit, vm: ChildSafetyViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val forms = remember(state.selectedStudentId) { PickupForms() }
    var cancelConfirmId by remember { mutableStateOf<String?>(null) }
    var cancelConfirmName by remember { mutableStateOf("") }
    var restrictionInfo by remember { mutableStateOf<String?>(null) }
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
                    val preference = state.pickupPreferences?.children
                        ?.firstOrNull { it.studentProfileId == state.selectedStudentId }
                    LaunchedEffect(state.selectedStudentId, preference?.rules?.firstOrNull()?.ruleId) {
                        preference?.rules?.firstOrNull()?.let { forms.loadPreference(it.expression) }
                    }
                    when {
                        preference == null && state.loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        preference == null -> Text(
                            "Saved pickup preference could not be loaded. Refresh before changing it.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        !preference.policyEvaluationAvailable -> {
                            Text(
                                preference.policyExplanation.ifBlank { "The current pickup requirement could not be checked." },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            if (preference.ordinaryReleaseBlocked) {
                                ParentSchoolRestrictionIndicator(preference.schoolRestrictionReason) {
                                    restrictionInfo = it
                                }
                            }
                        }
                        else -> {
                            SchoolOSKeyValueRow(
                                "Your saved preference",
                                if (preference.pickupRequired) "Pickup required" else "No parent preference",
                            )
                            SchoolOSKeyValueRow(
                                "Current effective setting",
                                if (preference.effectivePickupRequired) "Pickup verification required" else "Pickup verification not required",
                            )
                            if (preference.ordinaryReleaseBlocked) {
                                ParentSchoolRestrictionIndicator(preference.schoolRestrictionReason) {
                                    restrictionInfo = it
                                }
                            }
                            preference.rules.forEach { rule ->
                                Text(
                                    rule.expression.toPickupRuleSummary(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (preference?.canManage == true) {
                        Text(
                            "Choose the days and optional hours when an adult must collect this child. School rules always take priority. Applying this to all children saves the same preference for the children linked now; later links are not included.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SchoolOSSectionHeading("Days", "Select at least one day")
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            listOf(1 to "Mo", 2 to "Tu", 3 to "We", 4 to "Th", 5 to "Fr", 6 to "Sa", 7 to "Su").forEach { (day, label) ->
                                FilterChip(
                                    selected = day in forms.weekdays,
                                    onClick = {
                                        forms.weekdays = if (day in forms.weekdays) {
                                            forms.weekdays - day
                                        } else {
                                            forms.weekdays + day
                                        }
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(checked = forms.limitHours, onCheckedChange = { forms.limitHours = it })
                            Spacer(Modifier.width(8.dp))
                            Text("Limit to certain hours")
                        }
                        Text(
                            "Times use the school's local time. The end time is not included; an end earlier than the start means the time range continues overnight.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (forms.limitHours) {
                            Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                                SchoolOSDropdownField(
                                    "Start hour",
                                    forms.startHour,
                                    (1..12).map { it.toString() to it.toString() },
                                    { forms.startHour = it },
                                    modifier = Modifier.weight(1f),
                                )
                                SchoolOSDropdownField(
                                    "Minute",
                                    forms.startMinute,
                                    (0..59).map { it.toString().padStart(2, '0') to it.toString().padStart(2, '0') },
                                    { forms.startMinute = it },
                                    modifier = Modifier.weight(1f),
                                )
                                SchoolOSDropdownField("AM/PM", forms.startPeriod, listOf("AM" to "AM", "PM" to "PM"),
                                    { forms.startPeriod = it }, modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                                SchoolOSDropdownField(
                                    "End hour",
                                    forms.endHour,
                                    (1..12).map { it.toString() to it.toString() },
                                    { forms.endHour = it },
                                    modifier = Modifier.weight(1f),
                                )
                                SchoolOSDropdownField(
                                    "Minute",
                                    forms.endMinute,
                                    (0..59).map { it.toString().padStart(2, '0') to it.toString().padStart(2, '0') },
                                    { forms.endMinute = it },
                                    modifier = Modifier.weight(1f),
                                )
                                SchoolOSDropdownField("AM/PM", forms.endPeriod, listOf("AM" to "AM", "PM" to "PM"),
                                    { forms.endPeriod = it }, modifier = Modifier.weight(1f))
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                            SchoolOSButton(
                                "Save for this child",
                                onClick = { vm.updatePickupPreference(true, false, forms.weekdays, forms.startTime(), forms.endTime()) },
                                enabled = !state.busy && forms.weekdays.isNotEmpty() &&
                                    (!forms.limitHours || forms.startTime() != forms.endTime()),
                            )
                            SchoolOSOutlinedButton(
                                onClick = { vm.updatePickupPreference(true, true, forms.weekdays, forms.startTime(), forms.endTime()) },
                                enabled = !state.busy && forms.weekdays.isNotEmpty() &&
                                    (!forms.limitHours || forms.startTime() != forms.endTime()),
                            ) { Text("Save for all linked") }
                        }
                        SchoolOSTextButton(
                            onClick = { vm.updatePickupPreference(false, false, forms.weekdays, forms.startTime(), forms.endTime()) },
                            enabled = !state.busy,
                        ) { Text("Turn off for this child") }
                    } else if (preference != null) {
                        Text(
                            "The school needs to confirm this parent-child link before you can change pickup preferences.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
    state.pickupConflictReason?.let { reason ->
        AlertDialog(
            onDismissRequest = vm::clearPickupConflict,
            title = { Text(state.pickupConflictTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    Text("Your pickup preference was not changed.")
                    Text(reason)
                }
            },
            confirmButton = {
                SchoolOSTextButton(onClick = vm::clearPickupConflict) { Text("Close") }
            },
        )
    }
    restrictionInfo?.let { reason ->
        AlertDialog(
            onDismissRequest = { restrictionInfo = null },
            title = { Text("Restricted to leave by School") },
            text = { Text(reason) },
            confirmButton = {
                SchoolOSTextButton(onClick = { restrictionInfo = null }) { Text("Close") }
            },
        )
    }
}

private fun Map<String, kotlinx.serialization.json.JsonElement>.toPickupRuleSummary(): String {
    val root = this["root"] as? JsonObject ?: return "Saved pickup schedule"
    val conditions = (root["children"] as? JsonArray)
        ?.mapNotNull { it as? JsonObject }
        ?: listOf(root)
    val dayNames = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    val weekdayCondition = conditions.firstOrNull {
        it["type"]?.jsonPrimitive?.contentOrNull == "WEEKDAY"
    }
    val selectedDays = (weekdayCondition?.get("values") as? JsonArray)
        ?.mapNotNull { it.jsonPrimitive.contentOrNull?.toIntOrNull() }
        ?.distinct()
        ?.sorted()
        ?.mapNotNull { dayNames.getOrNull(it - 1) }
        .orEmpty()
    val timeCondition = conditions.firstOrNull {
        it["type"]?.jsonPrimitive?.contentOrNull == "TIME_RANGE"
    }
    val start = timeCondition?.get("start")?.jsonPrimitive?.contentOrNull?.toTwelveHourTime()
    val end = timeCondition?.get("end")?.jsonPrimitive?.contentOrNull?.toTwelveHourTime()
    val days = selectedDays.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: "Any day"
    val hours = if (start != null && end != null) " - $start to $end" else " - all day"
    return "$days$hours"
}

private fun String.toTwelveHourTime(): String? {
    val parts = split(':')
    if (parts.size != 2) return null
    val hour24 = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    val period = if (hour24 >= 12) "PM" else "AM"
    val hour12 = hour24 % 12
    return "${if (hour12 == 0) 12 else hour12}:${minute.toString().padStart(2, '0')} $period"
}

private fun String.toTimeFields(): Triple<String, String, String>? {
    val parts = split(':')
    if (parts.size != 2) return null
    val hour24 = parts[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
    val minute = parts[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
    val period = if (hour24 >= 12) "PM" else "AM"
    val hour12 = hour24 % 12
    return Triple("${if (hour12 == 0) 12 else hour12}", minute.toString().padStart(2, '0'), period)
}
