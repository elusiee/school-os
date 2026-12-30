package com.empuci.schoolmgt.feature.gate.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.scanning.ScanCoordinator
import com.empuci.schoolmgt.core.scanning.ScanEvent
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.gate.data.*
import com.empuci.schoolmgt.feature.students.data.model.StudentDto
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun GateRoute(onBack: () -> Unit, vm: GateViewModel = koinViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val permission = rememberCameraPermissionState()

    when {
        state.scannerOpen -> GateScannerScreen(state = state, permissionGranted = permission.granted, requestPermission = permission.request,
            onDetected = vm::onQrDetected, coordinator = vm.scanCoordinatorForInput,
            onHidEvents = vm::onHidScanEvents, onClose = vm::closeScanner,
            onDismissalConfirm = vm::requestDismissalConfirmation,
            onConfirmDismissal = vm::confirmScannedDeparture,
            onCancelDismissal = vm::cancelDismissalConfirmation)
        state.noCardOpen -> NoCardScreen(state = state, onBack = vm::closeNoCard, onQuery = vm::setStudentQuery,
            onClass = vm::setStudentClass, onSection = vm::setStudentSection, onSearch = vm::searchStudents,
            onSelect = vm::selectStudent, onDismissConfirm = vm::dismissConfirm, onConfirm = vm::confirmNoCard)
        state.adminTab != null -> GateAdminScreen(state = state, vm = vm)
        else -> GateDashboard(state = state, onBack = onBack, onRefresh = vm::refresh, onMode = vm::setMode,
            onScan = { permission.request(); vm.openScanner() }, onNoCard = vm::openNoCard, onOpenActivity = vm::openActivity,
            onCloseActivity = vm::closeActivity, onAdmin = vm::openAdmin, onClearNotice = vm::clearNotice)
    }
}

@Composable
private fun GateDashboard(
    state: GateState, onBack: () -> Unit, onRefresh: () -> Unit, onMode: (GateMode) -> Unit,
    onScan: () -> Unit, onNoCard: () -> Unit, onOpenActivity: (GateActivityDto) -> Unit,
    onCloseActivity: () -> Unit, onAdmin: (GateAdminTab) -> Unit, onClearNotice: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    SchoolOSScreen(
        title = "Gate",
        onBack = onBack,
        subtitle = "Record arrivals and departures",
        actions = {
            SchoolOSIconAction(onClick = onRefresh, enabled = !state.loading && !state.busy, description = "Refresh", icon = Icons.Default.Refresh)
            Box {
                SchoolOSIconAction(onClick = { menuOpen = true }, enabled = true, description = "More", icon = Icons.Default.MoreVert)
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    GateAdminTab.entries.filter { tab ->
                        when (tab) {
                            GateAdminTab.ACTIVITY -> state.can("GATE_HISTORY_VIEW")
                            GateAdminTab.REPORTS -> state.can("GATE_REPORT_VIEW")
                            GateAdminTab.SETTINGS -> state.can("GATE_SETTINGS_MANAGE")
                            GateAdminTab.PICKUP -> state.can("PICKUP_VERIFY") || state.can("PICKUP_RELEASE") || state.can("PICKUP_EXCEPTIONAL_RELEASE")
                            GateAdminTab.CARDS -> state.hasCardAccess || state.canManageStudentDismissal
                        }
                    }.forEach { tab ->
                        DropdownMenuItem(text = { Text(tab.label) }, onClick = { menuOpen = false; onAdmin(tab) })
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.lg)) {
            state.notice?.let { item { AssistChip(onClick = onClearNotice, label = { Text(it) }) } }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (state.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            item { ModeSelector(state.mode, state.canArrive, state.canLeave, onMode) }
            item { ScanCard(state.mode, onScan = onScan, onNoCard = onNoCard, enabled = !state.busy) }
            item { TodayAtGate(state.dashboard) }
            item { LastThroughHeader() }
            if (state.recent.isEmpty()) {
                item { SchoolOSEmptyState("No gate activity yet", "Arrivals and departures recorded today will appear here.") }
            } else items(state.recent, key = { it.id ?: (it.eventTime + it.studentProfileId) }) { event ->
                ActivityRow(event = event, onClick = { onOpenActivity(event) })
            }
        }
    }

    state.selectedActivity?.let { event ->
        ActivityDetailSheet(
            event = event,
            photoBytes = state.selectedActivityPhotoBytes,
            photoLoading = state.selectedActivityPhotoLoading,
            onDismiss = onCloseActivity
        )
    }
}

@Composable
private fun ModeSelector(mode: GateMode, canArrive: Boolean, canLeave: Boolean, onMode: (GateMode) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(18.dp), color = cs.surfaceVariant.copy(alpha = 0.7f), tonalElevation = 0.dp) {
        Row(Modifier.fillMaxWidth().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GateMode.entries.forEach { option ->
                val selected = option == mode
                val enabled = if (option == GateMode.ARRIVING) canArrive else canLeave
                Surface(
                    modifier = Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = enabled) { onMode(option) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) cs.primary else Color.Transparent,
                    tonalElevation = if (selected) 2.dp else 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(option.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                            color = when {
                                selected -> cs.onPrimary
                                !enabled -> cs.onSurfaceVariant.copy(alpha = 0.45f)
                                else -> cs.onSurface
                            })
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanCard(mode: GateMode, onScan: () -> Unit, onNoCard: () -> Unit, enabled: Boolean) {
    val cs = MaterialTheme.colorScheme
    val isArriving = mode == GateMode.ARRIVING
    Surface(shape = RoundedCornerShape(28.dp), color = cs.primary, tonalElevation = 4.dp, shadowElevation = 6.dp) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(shape = CircleShape, color = cs.onPrimary.copy(alpha = 0.16f), modifier = Modifier.size(72.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(if (isArriving) Icons.Default.Login else Icons.Default.Logout, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(34.dp))
                }
            }
            Text(if (isArriving) "Record arrival" else "Record departure", style = MaterialTheme.typography.headlineSmall, color = cs.onPrimary, fontWeight = FontWeight.SemiBold)
            Text(
                if (isArriving) "Scan a student ID card to record that they have entered school." else "Scan a student ID card to record that they have left school.",
                style = MaterialTheme.typography.bodyMedium, color = cs.onPrimary.copy(alpha = 0.86f)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onScan, enabled = enabled, modifier = Modifier.weight(1f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = cs.onPrimary, contentColor = cs.primary),
                    shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.width(8.dp)); Text("Scan", fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(onClick = onNoCard, enabled = enabled && isArriving, modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = ButtonDefaults.outlinedButtonBorder(enabled = true).copy(brush = androidx.compose.ui.graphics.SolidColor(cs.onPrimary.copy(alpha = 0.7f))),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.onPrimary)) {
                    Icon(Icons.Default.Badge, contentDescription = null)
                    Spacer(Modifier.width(8.dp)); Text("No Card", fontWeight = FontWeight.SemiBold)
                }
            }
            Text(
                if (isArriving) "Use \"No Card\" for students without a card or with a lost/damaged card."
                else "Student departures require an active student ID QR and explicit staff confirmation.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onPrimary.copy(alpha = 0.74f),
            )
        }
    }
}

@Composable
private fun TodayAtGate(dashboard: GateDashboardDto?) {
    val cs = MaterialTheme.colorScheme
    val eligible = (dashboard?.eligibleStudents ?: 0).toInt().coerceAtLeast(0)
    val arrived = (dashboard?.arrived ?: 0).toInt().coerceAtLeast(0)
    val notYet = (dashboard?.notYetArrived ?: 0).toInt().coerceAtLeast(0)
    val late = (dashboard?.lateArrivals ?: 0).toInt().coerceAtLeast(0)
    val onSite = (dashboard?.currentlyOnCampus ?: 0).toInt().coerceAtLeast(0)
    val progress = if (eligible > 0) (arrived.toFloat() / eligible.toFloat()).coerceIn(0f, 1f) else 0f

    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
        SchoolOSSectionHeading("Today at the gate", "Live attendance for the selected campus")
        SchoolOSCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Box(Modifier.size(116.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { 1f }, modifier = Modifier.fillMaxSize(), color = cs.surfaceVariant, strokeWidth = 10.dp, trackColor = cs.surfaceVariant)
                    CircularProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxSize(), color = cs.primary, strokeWidth = 10.dp, trackColor = Color.Transparent)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = cs.primary)
                        Text("Arrived", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatLine("Arrived", arrived.toString(), cs.primary)
                    StatLine("Not yet in", notYet.toString(), cs.tertiary)
                    StatLine("Late", late.toString(), cs.error)
                    StatLine("On site now", onSite.toString(), cs.secondary)
                }
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String, color: Color) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LastThroughHeader() {
    SchoolOSSectionHeading("Last through", "Most recent gate movements")
}

@Composable
private fun ActivityRow(event: GateActivityDto, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val isArrival = event.eventType == "ARRIVAL"
    val isLate = event.classification == "LATE"
    val method = when (event.method) { "QR", "CARD" -> "Card/QR"; "MANUAL" -> "No Card"; else -> event.method?.pretty() ?: "Recorded" }
    val status = when { isLate -> "Late"; isArrival -> "On time"; else -> "Departed" }
    val statusColor = when { isLate -> cs.error; isArrival -> cs.primary; else -> cs.secondary }
    SchoolOSCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = CircleShape, color = cs.primaryContainer, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(initials(event.firstName, event.lastName), style = MaterialTheme.typography.labelLarge, color = cs.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(event.fullName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(event.classSectionName, method).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatEventTime(event.eventTime), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = RoundedCornerShape(999.dp), color = statusColor.copy(alpha = 0.12f)) {
                    Text(status, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = statusColor, fontWeight = FontWeight.SemiBold)
                }
                Text(if (isArrival) "Arriving" else "Leaving", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ActivityDetailSheet(
    event: GateActivityDto,
    photoBytes: ByteArray? = null,
    photoLoading: Boolean = false,
    onDismiss: () -> Unit
) {
    val photoBitmap = remember(photoBytes) { photoBytes?.let { decodeImageBitmap(it) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (photoBitmap != null) {
                    Image(
                        bitmap = photoBitmap,
                        contentDescription = event.fullName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(CircleShape)
                    )
                } else {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            if (photoLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Text(initials(event.firstName, event.lastName), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Text(event.fullName, modifier = Modifier.weight(1f))
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow("Operation", if (event.eventType == "ARRIVAL") "Arriving" else "Leaving")
                DetailRow("Time", formatEventTime(event.eventTime))
                DetailRow("Class/Section", event.classSectionName ?: "—")
                DetailRow("Admission no.", event.admissionNumber ?: "—")
                DetailRow("Method", when (event.method) { "QR","CARD" -> "Card / QR"; "MANUAL" -> "No Card"; else -> event.method ?: "—" })
                DetailRow("Status", event.classification?.pretty() ?: if (event.eventType == "ARRIVAL") "On time" else "Recorded")
            }
        }
    )
}

@Composable private fun DetailRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

private fun initials(first: String?, last: String?): String {
    val a = first?.firstOrNull()?.uppercaseChar()?.toString().orEmpty()
    val b = last?.firstOrNull()?.uppercaseChar()?.toString().orEmpty()
    return (a + b).ifBlank { "S" }
}

private fun formatEventTime(raw: String?): String {
    if (raw.isNullOrBlank()) return "—"
    return raw.replace('T', ' ').replace(Regex("\\.\\d+.*$"), "").replace("Z", "").take(19)
}

private fun String.pretty(): String = lowercase().replace('_', ' ').replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }


@Composable
private fun GateScannerScreen(
    state: GateState,
    permissionGranted: Boolean,
    requestPermission: () -> Unit,
    onDetected: (String) -> Unit,
    coordinator: ScanCoordinator,
    onHidEvents: (List<ScanEvent>) -> Unit,
    onClose: () -> Unit,
    onDismissalConfirm: () -> Unit,
    onConfirmDismissal: () -> Unit,
    onCancelDismissal: () -> Unit,
) {
    var inputMode by remember { mutableStateOf("camera") }
    val cs = MaterialTheme.colorScheme
    SchoolOSScreen(
        title = if (state.pickupScanMode) "Scan pickup QR" else if (state.mode == GateMode.ARRIVING) "Scan arrival" else "Scan departure",
        onBack = onClose,
        subtitle = if (state.pickupScanMode) "Scan the collector's pickup QR credential" else "Scan a student ID QR or pickup credential"
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.lg), horizontalAlignment = Alignment.CenterHorizontally) {
            SchoolOSCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (state.mode == GateMode.ARRIVING) "Arriving mode" else "Leaving mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (state.pickupScanMode) {
                            "Scan the pickup QR code to verify the credential. Scanning never releases a student."
                        } else {
                            "Student ID QR codes identify students only. For standard departures, an active card and staff confirmation still work when pickup verification is off—even if self-dismissal is disabled and no student-specific authorization exists. Individual student rules still apply."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SchoolOSOutlinedButton(onClick = { coordinator.rearm(); inputMode = "camera" }, enabled = permissionGranted) { Text("Use camera") }
                SchoolOSOutlinedButton(onClick = { coordinator.rearm(); inputMode = "hid" }) { Text("Use USB/Bluetooth scanner") }
            }

            if (inputMode == "camera" && !permissionGranted) {
                SchoolOSCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, tint = cs.primary, modifier = Modifier.size(40.dp))
                        Text("Camera permission is needed", style = MaterialTheme.typography.titleMedium)
                        Text("Allow camera access to scan student QR codes.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        SchoolOSButton("Allow camera", onClick = requestPermission)
                    }
                }
            } else if (inputMode == "camera") {
                Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(28.dp)).background(Color.Black)) {
                    SchoolOSQrScanner(modifier = Modifier.fillMaxSize(), active = !state.scanProcessing, onDetected = onDetected)
                    Box(Modifier.align(Alignment.Center).size(240.dp)) {
                        Surface(Modifier.fillMaxSize(), color = Color.Transparent, shape = RoundedCornerShape(24.dp), border = ButtonDefaults.outlinedButtonBorder(true).copy(width = 3.dp, brush = androidx.compose.ui.graphics.SolidColor(cs.primary))) {}
                    }
                    if (state.scanProcessing) {
                        Surface(Modifier.align(Alignment.Center), shape = RoundedCornerShape(16.dp), color = cs.surface.copy(alpha = 0.92f)) {
                            Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text("Processing scan...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            } else {
                HidScanInput(
                    label = if (state.pickupScanMode) "Pickup credential QR" else "Student ID or pickup QR",
                    coordinator = coordinator,
                    onEvents = onHidEvents,
                    enabled = !state.scanProcessing,
                )
            }

            state.scanError?.let { SchoolOSErrorBanner(it) }
            state.scanResult?.let { result ->
                SchoolOSCard {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(result.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(listOfNotNull(result.admissionNumber, result.classSectionName).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
            state.dismissalPreview?.let { preview ->
                DismissalPreviewCard(
                    preview = preview,
                    photoBytes = state.dismissalPhotoBytes,
                    photoLoading = state.dismissalPhotoLoading,
                    onConfirm = onDismissalConfirm,
                    enabled = !state.scanProcessing,
                )
            }

            SchoolOSOutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
        }
    }

    if (state.dismissalConfirmOpen) {
        val preview = state.dismissalPreview ?: return
        AlertDialog(
            onDismissRequest = onCancelDismissal,
            title = { Text("Confirm student departure") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(preview.studentName ?: preview.admissionNumber ?: "Student", fontWeight = FontWeight.SemiBold)
                    Text(
                        listOfNotNull(preview.admissionNumber, preview.className, preview.classSectionName)
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text("Confirm that this student is leaving campus.")
                }
            },
            confirmButton = {
                Button(onClick = onConfirmDismissal, enabled = !state.scanProcessing) { Text("Confirm departure") }
            },
            dismissButton = { TextButton(onClick = onCancelDismissal) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DismissalPreviewCard(
    preview: GateDismissalPreviewDto,
    photoBytes: ByteArray?,
    photoLoading: Boolean,
    onConfirm: () -> Unit,
    enabled: Boolean,
) {
    val cs = MaterialTheme.colorScheme
    val photo = remember(photoBytes) { photoBytes?.let { decodeImageBitmap(it) } }
    val allowed = preview.decision.allowed
    SchoolOSCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    color = cs.surfaceVariant,
                ) {
                    when {
                        photo != null -> Image(
                            bitmap = photo,
                            contentDescription = "Student photo",
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                        photoLoading -> Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                        else -> Box(contentAlignment = Alignment.Center) {
                            Text(initialsFromName(preview.studentName), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(preview.studentName ?: "Student", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(preview.admissionNumber ?: "Admission number unavailable", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    Text(
                        listOfNotNull(preview.branchName, preview.className, preview.classSectionName).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            Text(
                if (allowed) "ALLOWED TO LEAVE" else "NOT ALLOWED TO LEAVE",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (allowed) cs.primary else cs.error,
            )
            Text(
                preview.decision.explanation ?: "The school could not provide a dismissal explanation.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
            )
            if (allowed) {
                SchoolOSButton("Confirm departure", onClick = onConfirm, enabled = enabled, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun NoCardScreen(
    state: GateState,
    onBack: () -> Unit,
    onQuery: (String) -> Unit,
    onClass: (String) -> Unit,
    onSection: (String) -> Unit,
    onSearch: () -> Unit,
    onSelect: (StudentDto) -> Unit,
    onDismissConfirm: () -> Unit,
    onConfirm: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val filteredSections = remember(state.selectedClassId, state.sections) { state.sections.filter { state.selectedClassId.isBlank() || it.classId == state.selectedClassId } }
    SchoolOSScreen(title = "No Card", onBack = onBack, subtitle = "Find the student and confirm ${state.mode.label.lowercase()}") { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            item { Text("Search by name or admission number. You can also narrow by class and section.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
            item { SchoolOSTextField(state.studentQuery, onQuery, "Student name or admission number") }
            item {
                SchoolOSDropdownField(
                    label = "Class",
                    value = state.classes.firstOrNull { it.id == state.selectedClassId }?.name ?: "All classes",
                    options = listOf("" to "All classes") + state.classes.map { it.id to it.name },
                    onSelect = onClass
                )
            }
            item {
                SchoolOSDropdownField(
                    label = "Section",
                    value = filteredSections.firstOrNull { it.id == state.selectedSectionId }?.name ?: "All sections",
                    options = listOf("" to "All sections") + filteredSections.map { it.id to it.name },
                    onSelect = onSection
                )
            }
            item { SchoolOSButton("Search students", onClick = onSearch, enabled = !state.studentsLoading) }
            if (state.studentsLoading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (!state.studentsLoading && state.students.isEmpty()) {
                item { SchoolOSEmptyState("No students found", "Try a different name, class, or section.") }
            } else items(state.students, key = { it.id ?: it.admissionNumber ?: it.displayName }) { student ->
                SchoolOSCard(modifier = Modifier.clickable { onSelect(student) }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(shape = CircleShape, color = cs.primaryContainer, modifier = Modifier.size(44.dp)) {
                            Box(contentAlignment = Alignment.Center) { Text(initials(student.firstName, student.lastName), color = cs.onPrimaryContainer, fontWeight = FontWeight.SemiBold) }
                        }
                        Column(Modifier.weight(1f)) {
                            Text(student.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(student.admissionNumber, student.enrollmentStatus?.pretty()).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }

    val selected = state.selectedStudent
    if (state.confirmOpen && selected != null) {
        AlertDialog(
            onDismissRequest = onDismissConfirm,
            title = { Text("Confirm ${state.mode.label.lowercase()}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(selected.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    DetailRow("Admission no.", selected.admissionNumber ?: "-")
                    DetailRow("Status", selected.enrollmentStatus?.pretty() ?: "-")
                    Spacer(Modifier.height(4.dp))
                    Text("Record this student's ${state.mode.label.lowercase()} now?", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { Button(onClick = onConfirm, enabled = !state.busy) { Text("Confirm") } },
            dismissButton = { TextButton(onClick = onDismissConfirm) { Text("Cancel") } }
        )
    }
}


@Composable
private fun GateAdminScreen(state: GateState, vm: GateViewModel) {
    val tab = state.adminTab ?: return
    SchoolOSScreen(title = tab.label, onBack = vm::closeAdmin, subtitle = "Gate administration") { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(SchoolOSSpace.lg), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
            state.notice?.let { item { AssistChip(onClick = vm::clearNotice, label = { Text(it) }) } }
            state.error?.let { item { SchoolOSErrorBanner(it) } }
            if (state.loading || state.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }

            when (tab) {
                GateAdminTab.ACTIVITY -> {
                    item { SchoolOSTextField(state.search, vm::searchAdmin, "Search name or admission no.") }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("" to "All", "ARRIVAL" to "Arrivals", "DEPARTURE" to "Departures").forEach { (v, label) ->
                                FilterChip(selected = state.eventType == v, onClick = { vm.filterEventType(v) }, label = { Text(label) })
                            }
                        }
                    }
                    if (state.activity.content.isEmpty() && !state.loading) item { SchoolOSEmptyState("No activity", "No gate events match this filter.") }
                    items(state.activity.content, key = { it.id ?: (it.eventTime + it.studentProfileId) }) { event -> ActivityRow(event = event, onClick = { vm.openActivity(event) }) }
                    item { PagingRow(page = state.activity.page.number, totalPages = state.activity.page.totalPages, onPrev = { vm.page(false) }, onNext = { vm.page(true) }) }
                }
                GateAdminTab.REPORTS -> {
                    item { SchoolOSSectionHeading("Pickup report", "Recent pickup releases") }
                    if (state.pickupReport.content.isEmpty() && !state.loading) item { SchoolOSEmptyState("No pickup releases", "Pickup release records will appear here.") }
                    items(state.pickupReport.content, key = { it.releaseId ?: (it.studentProfileId + it.releaseTime) }) { row ->
                        SchoolOSCard { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(row.fullName, fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(row.releaseType?.pretty(), row.status?.pretty(), row.collectorName).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(formatEventTime(row.releaseTime), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } }
                    }
                    item { SchoolOSSectionHeading("Reconciliation", "Students still on campus") }
                    if (state.reconciliation.content.isEmpty() && !state.loading) item { SchoolOSEmptyState("No unresolved entries", "No students are currently pending reconciliation.") }
                    items(state.reconciliation.content, key = { it.studentProfileId ?: it.admissionNumber.orEmpty() }) { row ->
                        SchoolOSCard { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(row.fullName, fontWeight = FontWeight.SemiBold)
                            Text(listOfNotNull(row.classSectionName, row.admissionNumber).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Last arrival: ${formatEventTime(row.lastArrivalAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } }
                    }
                }
                GateAdminTab.SETTINGS -> {
                    val s = state.settings
                    if (s == null && !state.loading) item { SchoolOSEmptyState("Settings unavailable", "Gate settings could not be loaded for this campus.") }
                    if (s != null) item {
                        GateSettingsEditor(
                            settings = s,
                            busy = state.busy,
                            onSave = vm::saveSettings,
                        )
                    }
                }
                GateAdminTab.PICKUP -> item { PickupAdmin(state = state, vm = vm) }
                GateAdminTab.CARDS -> item { CardAdmin(state = state, vm = vm) }
            }
        }
    }
    state.selectedActivity?.let { event -> ActivityDetailSheet(event = event, onDismiss = vm::closeActivity) }
}

@Composable
private fun PagingRow(page: Int, totalPages: Int, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onPrev, enabled = page > 0) { Text("Previous") }
        Text("Page ${page + 1} of ${maxOf(totalPages, 1)}", style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = onNext, enabled = page + 1 < totalPages) { Text("Next") }
    }
}

@Composable
private fun GateSettingsEditor(
    settings: GateSettingsDto,
    busy: Boolean,
    onSave: (GateSettingsUpdateRequest) -> Unit,
) {
    val s = settings
    var expected by remember(s.id) { mutableStateOf(s.expectedArrivalTime ?: "07:45") }
    var grace by remember(s.id) { mutableStateOf((s.gracePeriodMinutes ?: 15).toString()) }
    var dismissal by remember(s.id) { mutableStateOf(s.dismissalTime ?: "14:00") }
    var notifications by remember(s.id) { mutableStateOf(s.parentNotificationsEnabled ?: true) }
    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        SchoolOSTextField(expected, { expected = it }, "Expected arrival time (HH:mm)")
        SchoolOSTextField(grace, { grace = it.filter(Char::isDigit) }, "Grace period (minutes)")
        SchoolOSTextField(dismissal, { dismissal = it }, "Dismissal time (HH:mm)")
        Row(verticalAlignment = Alignment.CenterVertically) { Switch(checked = notifications, onCheckedChange = { notifications = it }); Spacer(Modifier.width(8.dp)); Text("Parent notifications enabled") }
        SchoolOSButton("Save settings", onClick = {
            onSave(GateSettingsUpdateRequest(expectedArrivalTime = expected, gracePeriodMinutes = grace.toIntOrNull(), dismissalTime = dismissal, parentNotificationsEnabled = notifications))
        }, enabled = !busy)
    }
}

private data class DismissalWindowDraft(val day: Int, val start: String, val end: String)

@Composable
private fun DismissalPolicyEditor(
    policy: DismissalPolicyDto,
    classes: List<ClassOption>,
    busy: Boolean,
    onSave: (GateDismissalPolicyUpdateRequest) -> Unit,
) {
    var selfEnabled by remember(policy.branchId) { mutableStateOf(policy.selfDismissalEnabled) }
    var parentManagement by remember(policy.branchId) { mutableStateOf(policy.parentManagementEnabled) }
    var schoolManagement by remember(policy.branchId) { mutableStateOf(policy.schoolManagementEnabled) }
    var minimumAge by remember(policy.branchId) { mutableStateOf(policy.minimumAge?.toString().orEmpty()) }
    var maximumAge by remember(policy.branchId) { mutableStateOf(policy.maximumAge?.toString().orEmpty()) }
    var eligibleClassIds by remember(policy.branchId) { mutableStateOf(policy.eligibleClassIds) }
    var windows by remember(policy.branchId) {
        mutableStateOf(policy.windows.map { DismissalWindowDraft(it.dayOfWeek, it.startTime.take(5), it.endTime.take(5)) })
    }
    val classOptions = remember(classes, policy.eligibleClasses) {
        if (classes.isNotEmpty()) classes
        else policy.eligibleClasses.mapNotNull { item -> item.classId?.let { ClassOption(it, item.className ?: "Class") } }
    }
    val minAgeValue = minimumAge.toIntOrNull()
    val maxAgeValue = maximumAge.toIntOrNull()
    val ageRangeValid = (minimumAge.isBlank() || minAgeValue != null && minAgeValue in 0..120) &&
        (maximumAge.isBlank() || maxAgeValue != null && maxAgeValue in 0..120) &&
        (minAgeValue == null || maxAgeValue == null || minAgeValue <= maxAgeValue)
    val windowsValid = !selfEnabled || dismissalWindowsValid(windows)
    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        SchoolOSSectionHeading("Independent dismissal policy", policy.branchName ?: "Branch policy")
        SchoolOSKeyValueRow("Branch time zone", policy.timeZone.orEmpty())
        SchoolOSKeyValueRow("Pickup verification required", if (policy.pickupVerificationRequired) "Yes" else "No")
        Text(
            if (!policy.pickupVerificationRequired && !selfEnabled) {
                "With pickup verification off and self-dismissal disabled, a valid student card can still support a standard departure after authenticated staff confirmation when there is no explicit student authorization record. Existing student-specific grants and restrictions remain subject to strict evaluation."
            } else if (policy.pickupVerificationRequired) {
                "When pickup verification is required, the scanner uses the verified pickup workflow unless the server evaluates an explicit student authorization as allowed."
            } else {
                "Every student dismissal is evaluated against this branch policy and any student-specific authorization, restriction or suspension."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = selfEnabled, onCheckedChange = { selfEnabled = it }, enabled = !busy)
            Spacer(Modifier.width(8.dp))
            Text("Enable self-dismissal policy")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = parentManagement, onCheckedChange = { parentManagement = it }, enabled = !busy)
            Spacer(Modifier.width(8.dp))
            Text("Allow parents to manage consent")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(checked = schoolManagement, onCheckedChange = { schoolManagement = it }, enabled = !busy)
            Spacer(Modifier.width(8.dp))
            Text("Allow school-issued student decisions")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
            SchoolOSTextField(minimumAge, { minimumAge = it.filter(Char::isDigit).take(3) }, "Minimum age", modifier = Modifier.weight(1f))
            SchoolOSTextField(maximumAge, { maximumAge = it.filter(Char::isDigit).take(3) }, "Maximum age", modifier = Modifier.weight(1f))
        }
        Text("Eligible classes (no selection means all active classes)", style = MaterialTheme.typography.titleSmall)
        if (classOptions.isEmpty()) {
            Text("Class list is unavailable. Existing class restrictions will be retained.", style = MaterialTheme.typography.bodySmall)
        } else {
            classOptions.forEach { option ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = option.id in eligibleClassIds,
                        onCheckedChange = { checked ->
                            eligibleClassIds = if (checked) eligibleClassIds + option.id else eligibleClassIds - option.id
                        },
                        enabled = !busy,
                    )
                    Text(option.name)
                }
            }
        }
        DismissalWindowsEditor(
            windows = windows,
            onChange = { windows = it },
            enabled = !busy,
        )
        SchoolOSButton(
            "Save dismissal policy",
            onClick = {
                val requestClasses = if (classOptions.isEmpty()) policy.eligibleClassIds else eligibleClassIds
                onSave(
                    GateDismissalPolicyUpdateRequest(
                        selfDismissalEnabled = selfEnabled,
                        parentManagementEnabled = parentManagement,
                        schoolManagementEnabled = schoolManagement,
                        minimumAge = minAgeValue,
                        maximumAge = maxAgeValue,
                        eligibleClassIds = requestClasses,
                        windows = windows.map { DismissalTimeWindowRequest(it.day, it.start, it.end) },
                    ),
                )
            },
            enabled = !busy && ageRangeValid && windowsValid,
        )
    }
}

@Composable
private fun DismissalWindowsEditor(
    windows: List<DismissalWindowDraft>,
    onChange: (List<DismissalWindowDraft>) -> Unit,
    enabled: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
        Text("Permitted days and times", style = MaterialTheme.typography.titleSmall)
        windows.forEachIndexed { index, window ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SchoolOSChoiceField(
                    "Day",
                    (1..7).map { it.toString() to dismissalDayName(it) },
                    window.day.toString(),
                    { day -> if (enabled) onChange(windows.updated(index, window.copy(day = day.toIntOrNull() ?: window.day))) },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    SchoolOSTextField(window.start, { value -> onChange(windows.updated(index, window.copy(start = value))) }, "Start (HH:mm)", modifier = Modifier.weight(1f), enabled = enabled)
                    SchoolOSTextField(window.end, { value -> onChange(windows.updated(index, window.copy(end = value))) }, "End (HH:mm)", modifier = Modifier.weight(1f), enabled = enabled)
                }
                SchoolOSTextButton(onClick = { onChange(windows.filterIndexed { i, _ -> i != index }) }, enabled = enabled) { Text("Remove window") }
            }
        }
        SchoolOSOutlinedButton(
            onClick = { onChange(windows + DismissalWindowDraft(1, "14:00", "17:00")) },
            enabled = enabled,
        ) { Text("Add time window") }
        if (windows.isNotEmpty() && !dismissalWindowsValid(windows)) {
            Text("Each window needs a day and an end time after its start time.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun List<DismissalWindowDraft>.updated(index: Int, value: DismissalWindowDraft): List<DismissalWindowDraft> =
    mapIndexed { current, old -> if (current == index) value else old }

private fun dismissalWindowsValid(windows: List<DismissalWindowDraft>): Boolean =
    windows.isNotEmpty() && windows.all { window ->
        val timePattern = Regex("\\d{2}:\\d{2}")
        window.day in 1..7 && timePattern.matches(window.start) && timePattern.matches(window.end) &&
            window.start < window.end
    }

private fun dismissalDayName(day: Int): String = when (day) {
    1 -> "Monday"
    2 -> "Tuesday"
    3 -> "Wednesday"
    4 -> "Thursday"
    5 -> "Friday"
    6 -> "Saturday"
    7 -> "Sunday"
    else -> "Day $day"
}

@Composable
private fun PickupAdmin(state: GateState, vm: GateViewModel) {
    var code by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var collectorId by remember { mutableStateOf("") }
    var collectorName by remember { mutableStateOf("") }
    val pickupPhoto = remember(state.pickupPhotoBytes) { state.pickupPhotoBytes?.let { decodeImageBitmap(it) } }
    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        SchoolOSSectionHeading("Verify pickup", "Verify a pickup credential before release")
        SchoolOSButton("Scan pickup QR", onClick = vm::openPickupScanner, enabled = !state.busy)
        SchoolOSTextField(code, { code = it }, "Pickup code")
        SchoolOSTextField(secret, { secret = it }, "One-time secret")
        SchoolOSButton("Verify", onClick = { vm.verifyPickup(code, secret) }, enabled = !state.busy)
        state.verification?.let { v ->
            SchoolOSCard { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(modifier = Modifier.size(72.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                        when {
                            pickupPhoto != null -> Image(
                                bitmap = pickupPhoto,
                                contentDescription = "Student photo",
                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            state.pickupPhotoLoading -> Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                            else -> Box(contentAlignment = Alignment.Center) {
                                Text(initialsFromName(v.studentName), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(v.studentName ?: "Student", fontWeight = FontWeight.SemiBold)
                        Text(v.admissionNumber ?: "Admission number unavailable", style = MaterialTheme.typography.bodySmall)
                        Text(v.classSectionName ?: "Class unavailable", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text(
                    if (v.status == "VALID") "ALLOWED TO PICKUP" else "NOT ALLOWED TO PICKUP",
                    fontWeight = FontWeight.Bold,
                    color = if (v.status == "VALID") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
                Text("Credential status: ${v.status ?: "-"}", style = MaterialTheme.typography.bodySmall)
                Text("Authorized collector: ${v.collectorName ?: "-"} (${v.collectorRelationship ?: "-"})", style = MaterialTheme.typography.bodySmall)
            } }
            SchoolOSTextField(collectorId, { collectorId = it }, "Collector ID (from authorization)")
            SchoolOSTextField(collectorName, { collectorName = it }, "Collector name")
            SchoolOSButton("Confirm and release student", onClick = { vm.releasePickup(secret, collectorId, collectorName, "VISUAL_ID") }, enabled = !state.busy && v.status == "VALID")
        }
        state.releaseResult?.let { r -> AssistChip(onClick = {}, label = { Text("Release: ${r.status ?: "recorded"}") }) }
    }
}

@Composable
private fun CardAdmin(state: GateState, vm: GateViewModel) {
    val cs = MaterialTheme.colorScheme
    val filteredSections = remember(state.cardClassId, state.sections) { state.sections.filter { state.cardClassId.isBlank() || it.classId == state.cardClassId } }
    val studentOptions = remember(state.cardStudents) {
        state.cardStudents.mapNotNull { s -> s.id?.let { it to "${s.displayName}${s.admissionNumber?.let { n -> " ($n)" } ?: ""}" } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        SchoolOSSectionHeading(
            if (state.hasCardAccess) "Student ID cards and dismissal" else "Student dismissal management",
            "Select a student whose gate decisions you are authorized to manage",
        )
        SchoolOSDropdownField(
            label = "Class",
            value = state.classes.firstOrNull { it.id == state.cardClassId }?.name ?: "All classes",
            options = listOf("" to "All classes") + state.classes.map { it.id to it.name },
            onSelect = vm::setCardClass
        )
        SchoolOSDropdownField(
            label = "Section",
            value = filteredSections.firstOrNull { it.id == state.cardSectionId }?.name ?: "All sections",
            options = listOf("" to "All sections") + filteredSections.map { it.id to it.name },
            onSelect = vm::setCardSection
        )

        if (state.cardStudentsLoading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        SchoolOSDropdownField(
            label = "Student",
            value = state.cardSelectedStudentName.ifBlank { "Select a student" },
            options = if (studentOptions.isEmpty()) listOf("" to "No students found") else studentOptions,
            onSelect = { if (it.isNotBlank()) vm.selectCardStudentId(it) },
            enabled = studentOptions.isNotEmpty() && !state.cardStudentsLoading
        )

        if (state.hasCardAccess) {
            state.cardStatus?.let { st ->
                Text(
                    if (st.active) "Card active (version ${st.cardVersion ?: "-"})" else "No active card for this student",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (st.active) cs.primary else cs.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SchoolOSButton("Issue", onClick = vm::issueCard, enabled = !state.busy && state.cardStudentId.isNotBlank())
                SchoolOSOutlinedButton(onClick = { vm.viewCard() }, enabled = !state.busy && state.cardStudentId.isNotBlank()) { Text("View") }
                SchoolOSOutlinedButton(onClick = { vm.revokeCard() }, enabled = !state.busy && state.cardStudentId.isNotBlank()) { Text("Revoke") }
            }

            state.issuedCard?.let { card ->
                val exporter = rememberIdCardExporter()
                var exportMsg by remember { mutableStateOf<String?>(null) }
                StudentIdCardPreview(card = card, photoBytes = state.cardPhotoBytes, assetBytes = state.cardAssetBytes)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SchoolOSButton("Download", onClick = {
                        exportMsg = runCatching { exporter.save(card, state.cardPhotoBytes, state.cardAssetBytes) }.getOrElse { it.message ?: "Could not save ID card" }
                    })
                    SchoolOSOutlinedButton(onClick = {
                        runCatching { exporter.print(card, state.cardPhotoBytes, state.cardAssetBytes) }
                            .onFailure { exportMsg = it.message ?: "Could not print ID card" }
                    }) { Text("Print") }
                }
                exportMsg?.let { msg -> AssistChip(onClick = { exportMsg = null }, label = { Text(msg) }) }
            }

            state.cardSettings?.let { cfg ->
                Text("Card design: ${cfg.layout ?: "-"} · ${cfg.primaryColor ?: "-"}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }

    }
}


@Composable
internal fun StudentIdCardPreview(
    card: StudentIdCardIssueDto,
    photoBytes: ByteArray? = null,
    assetBytes: Map<String, ByteArray> = emptyMap(),
) {
    val cs = MaterialTheme.colorScheme
    val config = card.config
    val primary = parseHexColor(config?.primaryColor, cs.primary)
    val accent = parseHexColor(config?.accentColor, cs.secondary)
    val qr = rememberQrImageBitmap(card.qrPayload, 512)
    val photo = remember(photoBytes) { photoBytes?.let { decodeImageBitmap(it) } }
    val logo = remember(assetBytes, card.schoolLogoAssetId) { card.schoolLogoAssetId?.let { assetBytes[it] }?.let { decodeImageBitmap(it) } }
    val teacherSig = remember(assetBytes, card.teacherSignatureAssetId) { card.teacherSignatureAssetId?.let { assetBytes[it] }?.let { decodeImageBitmap(it) } }
    val headSig = remember(assetBytes, card.headTeacherSignatureAssetId) { card.headTeacherSignatureAssetId?.let { assetBytes[it] }?.let { decodeImageBitmap(it) } }
    val stamp = remember(assetBytes, card.schoolStampAssetId) { card.schoolStampAssetId?.let { assetBytes[it] }?.let { decodeImageBitmap(it) } }

    Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        Text("ID card preview", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        // Front
        Surface(shape = RoundedCornerShape(16.dp), color = primary, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth().heightIn(min = 190.dp)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(shape = RoundedCornerShape(8.dp), color = Color.White, modifier = Modifier.size(34.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            if (logo != null) Image(bitmap = logo, contentDescription = "School logo", modifier = Modifier.fillMaxSize().padding(2.dp), contentScale = ContentScale.Fit)
                            else Text(card.schoolName?.take(1)?.uppercase() ?: "S", color = primary, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(card.schoolName ?: "School", color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.35f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(card.studentName ?: "Student", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Admission no. ${card.admissionNumber ?: "-"}", color = Color.White.copy(alpha = 0.95f), style = MaterialTheme.typography.bodySmall)
                        if (config?.showClass != false && !card.classSectionName.isNullOrBlank()) {
                            Text("Class: ${card.classSectionName}", color = Color.White.copy(alpha = 0.95f), style = MaterialTheme.typography.bodySmall)
                        }
                        if (config?.showBranch != false && !card.branchName.isNullOrBlank()) {
                            Text("Campus: ${card.branchName}", color = Color.White.copy(alpha = 0.95f), style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Student identity card • v${card.cardVersion}", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                    }
                    Surface(shape = RoundedCornerShape(10.dp), color = Color.White, modifier = Modifier.size(width = 88.dp, height = 108.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            if (photo != null) {
                                Image(bitmap = photo, contentDescription = "Student photo", modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                            } else {
                                Text(initialsFromName(card.studentName), color = Color.Gray, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Back
        Surface(shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(10.dp), color = accent.copy(alpha = 0.18f), modifier = Modifier.size(132.dp)) {
                    Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                        if (qr != null) {
                            Image(bitmap = qr, contentDescription = "Student ID QR code", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        } else {
                            Text("QR", color = cs.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(card.schoolName ?: "School", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                    Text(config?.returnInstructions?.ifBlank { "If found, please return this card to the school office." } ?: "If found, please return this card to the school office.",
                        style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155))
                    card.schoolAddress?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155)) }
                    card.schoolPhone?.takeIf { it.isNotBlank() }?.let { Text("Tel: $it", style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155)) }
                    card.schoolEmail?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFF334155)) }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SignatoryBlock(title = "Class Teacher", name = card.classTeacherName ?: "Not assigned", signature = teacherSig, stamp = null, modifier = Modifier.weight(1f))
                        SignatoryBlock(title = card.headTeacherTitle ?: "Head Teacher", name = card.headTeacherName ?: "Not assigned", signature = headSig, stamp = stamp, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SignatoryBlock(title: String, name: String, signature: ImageBitmap?, stamp: ImageBitmap?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Box(Modifier.fillMaxWidth().height(34.dp)) {
            HorizontalDivider(color = Color(0xFF94A3B8), modifier = Modifier.align(Alignment.BottomCenter))
            if (signature != null) {
                Image(bitmap = signature, contentDescription = "$title signature", modifier = Modifier.align(Alignment.Center).fillMaxHeight().padding(bottom = 2.dp), contentScale = ContentScale.Fit)
            } else {
                Text(name, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp), style = MaterialTheme.typography.labelSmall, color = Color(0xFF334155), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (stamp != null) {
                Image(bitmap = stamp, contentDescription = "School stamp", modifier = Modifier.align(Alignment.TopEnd).size(42.dp), contentScale = ContentScale.Fit, alpha = 0.78f)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(name, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = Color(0xFF0F172A), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(title, style = MaterialTheme.typography.labelSmall, color = Color(0xFF475569), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun parseHexColor(value: String?, fallback: Color): Color {
    if (value.isNullOrBlank()) return fallback
    val hex = value.removePrefix("#")
    return runCatching {
        when (hex.length) {
            6 -> Color(("FF$hex").toLong(16))
            8 -> Color(hex.toLong(16))
            else -> fallback
        }
    }.getOrDefault(fallback)
}

private fun initialsFromName(name: String?): String {
    val parts = name?.trim()?.split(Regex("\\s+"))?.filter { it.isNotBlank() }.orEmpty()
    return parts.take(2).mapNotNull { it.firstOrNull()?.uppercaseChar()?.toString() }.joinToString("").ifBlank { "S" }
}
