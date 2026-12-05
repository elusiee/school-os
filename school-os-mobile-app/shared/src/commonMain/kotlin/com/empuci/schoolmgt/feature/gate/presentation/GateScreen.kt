package com.empuci.schoolmgt.feature.gate.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.gate.data.*
import org.koin.compose.viewmodel.koinViewModel

/** Form values live here so scrolling the list never resets what the user typed. */
private class GateForms {
    var arrival by mutableStateOf("")
    var verifyCode by mutableStateOf("")
    var verifySecret by mutableStateOf("")
    var collectorId by mutableStateOf("")
    var collectorName by mutableStateOf("")
    var collectorVerification by mutableStateOf("VISUAL_ID_CHECK")
    var exAuthorization by mutableStateOf("")
    var exCollector by mutableStateOf("")
    var exName by mutableStateOf("")
    var exReason by mutableStateOf("")
    var scanned by mutableStateOf("")
    var settingsKey: Any? = null
    var settingsForm: GateSettingsForms? = null
    var cardDesignKey: Any? = null
    var cardDesignForm: CardDesignForms? = null

    fun resetSettings(settings: GateSettingsDto) {
        val key = settings.id ?: settings.toString()
        if (settingsKey != key) {
            settingsKey = key
            settingsForm = GateSettingsForms(settings)
        }
    }

    fun resetCardDesign(config: StudentIdCardConfigDto) {
        val key = config.layout + config.primaryColor + config.accentColor
        if (cardDesignKey != key) {
            cardDesignKey = key
            cardDesignForm = CardDesignForms(config)
        }
    }
}

@Composable
fun GateRoute(onBack: () -> Unit, vm: GateViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val forms = remember { GateForms() }
    SchoolOSScreen(
        title = "Gate & student safety",
        onBack = onBack,
        subtitle = "Arrivals, departures, pickup verification and student ID cards",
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
            state.notice?.let { note -> item { AssistChip(onClick = vm::clearNotice, label = { Text(note) }) } }
            state.error?.let { error -> item { SchoolOSErrorBanner(error) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            val tabs = GateTab.entries.filter { tab ->
                when (tab) {
                    GateTab.DASHBOARD -> state.can("GATE_DASHBOARD_VIEW") || state.can("GATE_HISTORY_VIEW")
                    GateTab.ON_CAMPUS -> state.can("GATE_CAMPUS_VIEW")
                    GateTab.ACTIVITY -> state.can("GATE_HISTORY_VIEW")
                    GateTab.REPORTS -> state.can("GATE_REPORT_VIEW")
                    GateTab.SETTINGS -> state.can("GATE_SETTINGS_MANAGE")
                    GateTab.PICKUP -> state.can("PICKUP_VERIFY") || state.can("PICKUP_RELEASE") || state.can("PICKUP_EXCEPTIONAL_RELEASE")
                    GateTab.CARDS -> state.hasCardAccess
                }
            }
            item {
                if (tabs.isEmpty()) {
                    SchoolOSEmptyState("Gate is not available", "You do not currently have gate permissions.")
                } else {
                    SchoolOSChoiceChips(tabs.map { it to it.label }, state.tab, vm::selectTab)
                }
            }

            when (state.tab) {
                GateTab.DASHBOARD -> dashboardTab(state, vm, forms)
                GateTab.ON_CAMPUS -> onCampusTab(state, vm, forms)
                GateTab.ACTIVITY -> activityTab(state, vm)
                GateTab.REPORTS -> reportsTab(state, vm)
                GateTab.SETTINGS -> settingsTab(state, vm, forms)
                GateTab.PICKUP -> pickupTab(state, vm, forms)
                GateTab.CARDS -> cardsTab(state, vm, forms)
            }
        }
    }
}

private fun LazyListScope.dashboardTab(state: GateState, vm: GateViewModel, forms: GateForms) {
    val stats = state.dashboard
    if (stats == null) {
        item { SchoolOSEmptyState("No gate summary", "Select the Dashboard tab to load today's figures.") }
    } else {
        item {
            val metrics = listOf(
                "Eligible" to stats.eligibleStudents, "Arrived" to stats.arrived,
                "Not yet arrived" to stats.notYetArrived, "Late" to stats.lateArrivals,
                "On campus" to stats.currentlyOnCampus, "Departed" to stats.departed,
                "Early departures" to stats.earlyDepartures, "Pickups" to stats.pickupActivity,
                "Exceptional" to stats.exceptionalReleases
            )
            Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                metrics.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        row.forEach { (label, value) ->
                            Box(Modifier.weight(1f)) { SchoolOSMetric(value.toString(), label) }
                        }
                    }
                }
            }
        }
        item { SchoolOSSectionHeading("On campus now", "Students currently inside the gate") }
        if (stats.currentlyOnCampusStudents.isEmpty()) {
            item { SchoolOSEmptyState("Nobody on campus", "No active arrivals for today.") }
        } else items(stats.currentlyOnCampusStudents) { student ->
            StudentRow(student.fullName, listOfNotNull(student.admissionNumber, student.classSectionName, student.eventTime).joinToString(" · ")) {
                if (state.can("GATE_DEPARTURE_RECORD")) vm.recordMovement(student.studentProfileId.orEmpty(), false, "MANUAL")
            }
        }
        item { SchoolOSSectionHeading("Record an arrival", "Enter the student profile ID from the student record") }
        item {
            SchoolOSPanel {
                SchoolOSTextField(forms.arrival, { forms.arrival = it }, "Student profile ID")
                SchoolOSButton("Record arrival", onClick = {
                    vm.recordMovement(forms.arrival, true, "MANUAL")
                    forms.arrival = ""
                }, enabled = !state.busy && state.can("GATE_ARRIVAL_RECORD") && forms.arrival.isNotBlank(), fullWidth = true)
            }
        }
    }
    item { SchoolOSSectionHeading("Late arrivals today", "Compared with the expected arrival time") }
    if (state.lateArrivals.isEmpty()) {
        item { Text("No late arrivals recorded.", style = MaterialTheme.typography.bodySmall) }
    } else items(state.lateArrivals) { event ->
        StudentRow(
            listOfNotNull(event.firstName, event.lastName).joinToString(" ").ifBlank { event.admissionNumber ?: "Student" },
            listOfNotNull(event.admissionNumber, event.eventTime, event.classification).joinToString(" · ")
        )
    }
}

private fun LazyListScope.onCampusTab(state: GateState, vm: GateViewModel, forms: GateForms) {
    item { SchoolOSSearchBar(state.search, vm::search, "Search by name or admission number") }
    if (state.campus.isEmpty()) {
        item { SchoolOSEmptyState("No students on campus", "Record an arrival to add a student to this list.") }
    } else items(state.campus) { student ->
        StudentRow(student.fullName, listOfNotNull(student.admissionNumber, student.classSectionName, student.eventTime).joinToString(" · ")) {
            if (state.can("GATE_DEPARTURE_RECORD")) vm.recordMovement(student.studentProfileId.orEmpty(), false, "MANUAL")
        }
    }
    item {
        SchoolOSPanel {
            SchoolOSTextField(forms.arrival, { forms.arrival = it }, "Student profile ID to depart")
            SchoolOSButton("Record departure", onClick = {
                vm.recordMovement(forms.arrival, false, "MANUAL")
                forms.arrival = ""
            }, enabled = !state.busy && state.can("GATE_DEPARTURE_RECORD") && forms.arrival.isNotBlank(), fullWidth = true)
        }
    }
    paging(state, vm)
}

private fun LazyListScope.activityTab(state: GateState, vm: GateViewModel) {
    item { SchoolOSSearchBar(state.search, vm::search, "Search movement history") }
    item {
        SchoolOSChoiceField("Event type", listOf("" to "All", "ARRIVAL" to "Arrivals", "DEPARTURE" to "Departures"),
            state.eventType, vm::filterEventType)
    }
    if (state.activity.content.isEmpty()) {
        item { SchoolOSEmptyState("No movements", "No gate activity matches this filter.") }
    } else items(state.activity.content) { event ->
        StudentRow(event.fullName, listOfNotNull(event.eventType, event.eventTime, event.classification, event.classSectionName).joinToString(" · "))
    }
    paging(state, vm)
}

private fun LazyListScope.reportsTab(state: GateState, vm: GateViewModel) {
    item { SchoolOSSectionHeading("Pickup report", "Completed and exceptional releases") }
    item { SchoolOSSearchBar(state.search, vm::search, "Search by student or collector") }
    if (state.pickupReport.content.isEmpty()) {
        item { Text("No pickup releases in this range.", style = MaterialTheme.typography.bodySmall) }
    } else items(state.pickupReport.content) { row ->
        StudentRow(row.fullName, listOfNotNull(row.collectorName, row.releaseMethod, row.status, row.releaseTime).joinToString(" · "))
    }
    item { SchoolOSSectionHeading("Open arrivals for review", "Read-only: reconciliation does not change presence") }
    if (state.reconciliation.content.isEmpty()) {
        item { Text("No open arrivals need review.", style = MaterialTheme.typography.bodySmall) }
    } else items(state.reconciliation.content) { row ->
        StudentRow(row.fullName, listOfNotNull(row.admissionNumber, row.lastArrivalAt, row.classSectionName).joinToString(" · "))
    }
    paging(state, vm)
}

private fun LazyListScope.paging(state: GateState, vm: GateViewModel) {
    item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            SchoolOSOutlinedButton(onClick = { vm.page(false) }, enabled = state.page > 0, modifier = Modifier.weight(1f)) {
                Text("Previous")
            }
            SchoolOSOutlinedButton(onClick = { vm.page(true) }, modifier = Modifier.weight(1f)) {
                Text("Next")
            }
        }
    }
}

@Composable
private fun StudentRow(title: String, subtitle: String, action: (@Composable () -> Unit)? = null) {
    SchoolOSListRow(title, subtitle.ifBlank { null }, trailing = action)
}

private fun LazyListScope.settingsTab(state: GateState, vm: GateViewModel, forms: GateForms) {
    item { SchoolOSSectionHeading("Gate hours & pickup rules", "Times use HH:MM in the campus timezone") }
    val settings = state.settings
    if (settings == null) {
        item { SchoolOSEmptyState("No gate settings", "Select the Settings tab to load this campus configuration.") }
        return
    }
    item {
        LaunchedEffect(settings.id) { forms.resetSettings(settings) }
        val draft = forms.settingsForm ?: GateSettingsForms(settings)
        SchoolOSPanel {
            SchoolOSTextField(draft.arrival, { draft.arrival = it }, "Arrival window opens (HH:MM)")
            SchoolOSTextField(draft.expected, { draft.expected = it }, "Expected arrival (HH:MM)")
            SchoolOSTextField(draft.dismissal, { draft.dismissal = it }, "Dismissal time (HH:MM)")
            SchoolOSTextField(draft.dayStart, { draft.dayStart = it }, "School day starts (HH:MM)")
            SchoolOSTextField(draft.dayEnd, { draft.dayEnd = it }, "School day ends (HH:MM)")
            SchoolOSTextField(draft.grace, { draft.grace = it }, "Grace period (minutes)")
            SchoolOSTextField(draft.early, { draft.early = it }, "Early departure window (minutes)")
            SchoolOSTextField(draft.ttl, { draft.ttl = it }, "Pickup credential TTL (minutes)")
            SchoolOSSwitchRow("Require pickup verification", draft.pickupRequired, { draft.pickupRequired = it })
            SchoolOSSwitchRow("Verify collector in person", draft.collectorCheck, { draft.collectorCheck = it })
            SchoolOSSwitchRow("Notify parents on movement", draft.notifyParents, { draft.notifyParents = it })
            SchoolOSSwitchRow("Gate active", draft.active, { draft.active = it })
            SchoolOSButton("Save gate settings", onClick = {
                fun time(value: String) = if (value.isBlank()) null else if (value.length == 5) "$value:00" else value
                vm.saveSettings(
                    GateSettingsUpdateRequest(
                        arrivalStartTime = time(draft.arrival), expectedArrivalTime = time(draft.expected),
                        dismissalTime = time(draft.dismissal), schoolDayStartTime = time(draft.dayStart),
                        schoolDayEndTime = time(draft.dayEnd), gracePeriodMinutes = draft.grace.toIntOrNull(),
                        earlyDepartureMinutes = draft.early.toIntOrNull(), pickupCredentialTtlMinutes = draft.ttl.toIntOrNull(),
                        pickupVerificationRequired = draft.pickupRequired, collectorVerificationRequired = draft.collectorCheck,
                        parentNotificationsEnabled = draft.notifyParents, exceptionalReleasePolicy = "STAFF_ONLY",
                        isActive = draft.active
                    )
                )
            }, fullWidth = true)
        }
    }
    item {
        Text("Exceptional release is always staff-only and requires an in-person verification record.",
            style = MaterialTheme.typography.bodySmall)
    }
}

private class GateSettingsForms(settings: GateSettingsDto) {
    var arrival by mutableStateOf(settings.arrivalStartTime?.take(5).orEmpty())
    var expected by mutableStateOf(settings.expectedArrivalTime?.take(5).orEmpty())
    var dismissal by mutableStateOf(settings.dismissalTime?.take(5).orEmpty())
    var dayStart by mutableStateOf(settings.schoolDayStartTime?.take(5).orEmpty())
    var dayEnd by mutableStateOf(settings.schoolDayEndTime?.take(5).orEmpty())
    var grace by mutableStateOf((settings.gracePeriodMinutes ?: 15).toString())
    var early by mutableStateOf((settings.earlyDepartureMinutes ?: 30).toString())
    var ttl by mutableStateOf((settings.pickupCredentialTtlMinutes ?: 30).toString())
    var pickupRequired by mutableStateOf(settings.pickupVerificationRequired ?: true)
    var collectorCheck by mutableStateOf(settings.collectorVerificationRequired ?: true)
    var notifyParents by mutableStateOf(settings.parentNotificationsEnabled ?: true)
    var active by mutableStateOf(settings.isActive ?: true)
}

private fun LazyListScope.pickupTab(state: GateState, vm: GateViewModel, forms: GateForms) {
    item { SchoolOSSectionHeading("Verify a pickup credential", "Use the code and one-time secret shown to the parent") }
    item {
        SchoolOSPanel {
            SchoolOSTextField(forms.verifyCode, { forms.verifyCode = it }, "Credential code (GC-...)")
            SchoolOSTextField(forms.verifySecret, { forms.verifySecret = it }, "One-time secret",
                visualTransformation = PasswordVisualTransformation())
            SchoolOSButton("Verify credential", onClick = {
                vm.verifyPickup(forms.verifyCode, forms.verifySecret)
                forms.verifySecret = ""
            }, enabled = !state.busy && forms.verifyCode.isNotBlank() && forms.verifySecret.isNotBlank(), fullWidth = true)
        }
    }
    state.verification?.let { credential ->
        item {
            SchoolOSPanel {
                SchoolOSSectionHeading("Credential: ${credential.status ?: "UNKNOWN"}", credential.studentName)
                SchoolOSKeyValueRow("Admission", credential.admissionNumber.orEmpty())
                SchoolOSKeyValueRow("Collector", credential.collectorName.orEmpty())
                SchoolOSKeyValueRow("Relationship", credential.collectorRelationship.orEmpty())
                SchoolOSKeyValueRow("Expires", credential.expiresAt.orEmpty())
                SchoolOSTextField(forms.collectorId, { forms.collectorId = it }, "Authorized collector ID")
                SchoolOSTextField(forms.collectorName, { forms.collectorName = it }, "Collector name on site")
                SchoolOSTextField(forms.collectorVerification, { forms.collectorVerification = it }, "In-person verification method")
                SchoolOSButton("Confirm and release", onClick = {
                    vm.releasePickup(forms.verifySecret, forms.collectorId, forms.collectorName, forms.collectorVerification)
                    forms.verifySecret = ""
                }, enabled = !state.busy && credential.status == "VALID" && forms.collectorId.isNotBlank()
                    && forms.verifySecret.isNotBlank(), fullWidth = true)
                Text("Re-enter the one-time secret to release; it is not stored after verification.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
    state.releaseResult?.let { result ->
        item { SchoolOSKeyValueRow("Release", "${result.status ?: "RECORDED"} · ${result.releaseMethod.orEmpty()}") }
    }

    if (state.can("PICKUP_EXCEPTIONAL_RELEASE")) {
        item { SchoolOSSectionHeading("Exceptional release", "Staff override — audited and staff-only") }
        item {
            SchoolOSPanel {
                SchoolOSTextField(forms.exAuthorization, { forms.exAuthorization = it }, "Authorization ID")
                SchoolOSTextField(forms.exCollector, { forms.exCollector = it }, "Collector ID")
                SchoolOSTextField(forms.exName, { forms.exName = it }, "Collector full name")
                SchoolOSTextField(forms.exReason, { forms.exReason = it }, "Reason")
                SchoolOSOutlinedButton(onClick = {
                    vm.exceptionalRelease(forms.exAuthorization, forms.exCollector, forms.exName, "VISUAL_ID_CHECK", forms.exReason)
                    forms.exAuthorization = ""; forms.exCollector = ""; forms.exName = ""; forms.exReason = ""
                }, enabled = !state.busy && forms.exAuthorization.isNotBlank() && forms.exCollector.isNotBlank()
                    && forms.exName.isNotBlank() && forms.exReason.isNotBlank(), fullWidth = true) {
                    Text("Record exceptional release")
                }
            }
        }
    }
}

private fun LazyListScope.cardsTab(state: GateState, vm: GateViewModel, forms: GateForms) {
    item { SchoolOSSectionHeading("Student ID card scanner", "Paste the QR value; camera scanning is not available in this MVP") }
    item {
        SchoolOSPanel {
            SchoolOSTextField(forms.scanned, { forms.scanned = it }, "SCHOOL-OS-ID:<token> or GATE:<student id>")
            SchoolOSButton("Scan card", onClick = { vm.scanCard(forms.scanned); forms.scanned = "" },
                enabled = !state.busy && forms.scanned.isNotBlank(), fullWidth = true)
        }
    }
    state.scanResult?.let { result ->
        item {
            SchoolOSPanel {
                SchoolOSSectionHeading(result.fullName, listOfNotNull(result.admissionNumber, result.classSectionName, result.branchName).joinToString(" · "))
                SchoolOSKeyValueRow("Currently on campus", if (result.currentlyOnCampus) "Inside" else "Outside")
                SchoolOSKeyValueRow("Pickup verification required", if (result.pickupVerificationRequired) "Yes" else "No")
                Text("A student ID card cannot release a child when pickup verification is required.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    item { SchoolOSSectionHeading("Issue, reprint or revoke a card", "Requires student record access") }
    item {
        SchoolOSPanel {
            SchoolOSTextField(state.cardStudentId, vm::cardStudentChanged, "Student profile ID")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                SchoolOSOutlinedButton(onClick = vm::loadCardStatus,
                    enabled = !state.busy && state.cardStudentId.isNotBlank(), modifier = Modifier.weight(1f)) {
                    Text("Status")
                }
                SchoolOSOutlinedButton(onClick = vm::issueCard,
                    enabled = !state.busy && state.cardStudentId.isNotBlank(), modifier = Modifier.weight(1f)) {
                    Text("Issue")
                }
            }
            SchoolOSOutlinedButton(onClick = vm::viewCard,
                enabled = !state.busy && state.cardStudentId.isNotBlank(), fullWidth = true) {
                Text("View / reprint")
            }
            SchoolOSOutlinedButton(onClick = vm::revokeCard,
                enabled = !state.busy && state.cardStudentId.isNotBlank(), fullWidth = true) {
                Text("Revoke card")
            }
        }
    }
    state.cardStatus?.let { status ->
        item { SchoolOSKeyValueRow("Card status", if (status.active) "Active · v${status.cardVersion}" else "No active card") }
    }
    state.issuedCard?.let { card ->
        item { SchoolOSSectionHeading("Card QR", "${card.studentName.orEmpty()} · version ${card.cardVersion}") }
        item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SchoolOSQrCode(card.qrPayload, size = 220.dp) } }
        item { SchoolOSKeyValueRow("QR payload", card.qrPayload) }
    }

    if (state.can("SCHOOL_SETTINGS_VIEW") || state.can("SCHOOL_SETTINGS_UPDATE")) {
        item { SchoolOSSectionHeading("Card design", "Shared across the organization") }
        val config = state.cardSettings
        if (config != null) {
            val design = forms.cardDesignForm ?: CardDesignForms(config)
            item {
                LaunchedEffect(config.layout) { forms.resetCardDesign(config) }
                SchoolOSPanel {
                    SchoolOSChoiceField("Layout", listOf("CLASSIC" to "Classic", "COMPACT" to "Compact"), design.layout, { design.layout = it },
                        enabled = state.can("SCHOOL_SETTINGS_UPDATE"))
                    SchoolOSTextField(design.primary, { design.primary = it }, "Primary colour (#RRGGBB)")
                    SchoolOSTextField(design.accent, { design.accent = it }, "Accent colour (#RRGGBB)")
                    SchoolOSSwitchRow("Show branch on card", design.showBranch, { design.showBranch = it })
                    SchoolOSSwitchRow("Show class on card", design.showClass, { design.showClass = it })
                    SchoolOSTextField(design.instructions, { design.instructions = it }, "Return instructions")
                    if (state.can("SCHOOL_SETTINGS_UPDATE")) {
                        SchoolOSButton("Save card design", onClick = {
                            vm.saveCardSettings(StudentIdCardConfigRequest(design.layout, design.primary, design.accent,
                                design.showBranch, design.showClass, design.instructions.ifBlank { null }))
                        }, fullWidth = true)
                    }
                }
            }
        }
    }
}

private class CardDesignForms(config: StudentIdCardConfigDto) {
    var layout by mutableStateOf(config.layout ?: "CLASSIC")
    var primary by mutableStateOf(config.primaryColor.orEmpty())
    var accent by mutableStateOf(config.accentColor.orEmpty())
    var showBranch by mutableStateOf(config.showBranch)
    var showClass by mutableStateOf(config.showClass)
    var instructions by mutableStateOf(config.returnInstructions.orEmpty())
}
