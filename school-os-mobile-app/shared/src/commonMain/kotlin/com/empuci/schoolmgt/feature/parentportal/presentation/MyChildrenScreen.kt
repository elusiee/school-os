package com.empuci.schoolmgt.feature.parentportal.presentation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.empuci.schoolmgt.core.network.SchoolRequestScope
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.SessionState
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.parents.data.ParentApi
import com.empuci.schoolmgt.feature.parents.data.ParentChildSummaryDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

data class MyChildrenState(
    val loading: Boolean = false,
    val children: List<ParentChildSummaryDto> = emptyList(),
    val error: String? = null,
    val isParent: Boolean = false,
)

class MyChildrenViewModel(
    private val childrenApi: ParentApi,
    private val sessionManager: SessionManager,
) : ViewModel() {
    private val mutable = MutableStateFlow(MyChildrenState())
    val state = mutable.asStateFlow()

    fun refresh() {
        val session = (sessionManager.state.value as? SessionState.SignedIn)?.session ?: return
        val branch = sessionManager.activeBranchId.value
        val isParent = PermissionEvaluator.hasPermissionForMenu(session, branch, "PARENT_PORTAL_VIEW")
        if (!isParent) {
            mutable.value = MyChildrenState(isParent = false, error = "This view is available to parent accounts.")
            return
        }
        if (mutable.value.loading) return
        mutable.value = mutable.value.copy(loading = true, error = null, isParent = true)
        viewModelScope.launch {
            try {
                val rows = runCatching { childrenApi.myChildrenSummary(SchoolRequestScope.ORGANIZATION) }
                    .getOrElse {
                        childrenApi.myChildren(SchoolRequestScope.ORGANIZATION).map {
                            ParentChildSummaryDto(
                                studentProfileId = it.studentProfileId, firstName = it.firstName, lastName = it.lastName,
                                admissionNumber = it.admissionNumber, branchId = it.branchId, branchName = it.branchName,
                                classSectionName = it.classSectionName, relationship = it.relationship, isPrimaryContact = it.isPrimaryContact
                            )
                        }
                    }
                mutable.value = mutable.value.copy(children = rows)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(error = e.message ?: "Unable to load children")
            } finally {
                mutable.value = mutable.value.copy(loading = false)
            }
        }
    }
}

@Composable
fun MyChildrenRoute(
    onBack: () -> Unit,
    onOpenSchedule: (childId: String?, tab: String) -> Unit,
    onOpenChildSafety: () -> Unit,
    vm: MyChildrenViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }
    MyChildrenScreen(state, onBack, onOpenSchedule, onOpenChildSafety, vm::refresh)
}

@Composable
internal fun MyChildrenScreen(
    s: MyChildrenState,
    onBack: () -> Unit,
    onOpenSchedule: (childId: String?, tab: String) -> Unit,
    onOpenChildSafety: () -> Unit,
    onRefresh: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
            SchoolOSTopBar("My children", leading = {
                SchoolOSIconAction(onClick = onBack, enabled = !s.loading, description = "Back", icon = Icons.Default.ArrowBack)
            }, actions = {
                SchoolOSIconAction(onClick = onRefresh, enabled = !s.loading, description = "Refresh", icon = Icons.Default.Refresh)
            })
        }) { padding ->
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(SchoolOSSpace.screen),
                verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)
            ) {
                if (s.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                item { SchoolOSSectionHeading("Linked children", "The children linked to your account, across every campus of this school.") }
                s.error?.let { item { SchoolOSErrorBanner(it) } }
                if (!s.loading && s.error == null && s.children.isEmpty()) item {
                    Text("No children are linked to this account yet. Ask the school office to link your account to your child's record.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(s.children, key = { it.studentProfileId.orEmpty() }) { child ->
                    val id = child.studentProfileId
                    SchoolOSCard {
                        Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(child.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(child.admissionNumber?.takeIf { it.isNotBlank() } ?: "No admission number",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (child.isPrimaryContact == true) SchoolOSStatusPill("Primary contact")
                            }
                            ChildDetailLine("Class", child.classSectionName)
                            ChildDetailLine("Campus", child.branchName)
                            ChildDetailLine("Class teacher", child.classTeacherName)
                            ChildDetailLine("Teacher phone", child.classTeacherPhone)
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                                ChildStat("Position", positionText(child), Modifier.weight(1f))
                                ChildStat("Attendance", attendanceText(child), Modifier.weight(1f))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                                ChildStat("Fees", feeLabel(child), Modifier.weight(1f))
                                ChildStat("Average", averageText(child), Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), modifier = Modifier.fillMaxWidth()) {
                                SchoolOSOutlinedButton(onClick = { onOpenSchedule(id, "Timetable") }, enabled = id != null, modifier = Modifier.weight(1f)) { Text("Timetable & assessments") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), modifier = Modifier.fillMaxWidth()) {
                                SchoolOSTextButton(onClick = { onOpenSchedule(id, "Assignments") }, enabled = id != null) { Text("Assignments") }
                                SchoolOSTextButton(onClick = onOpenChildSafety) { Text("Child safety & pickup") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChildDetailLine(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(min = 96.dp))
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ChildStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun isPublishedReport(child: ParentChildSummaryDto): Boolean =
    child.reportStatus?.uppercase() == "FINALIZED" && child.reportAccessRestricted != true

private fun isRestrictedReport(child: ParentChildSummaryDto): Boolean =
    child.reportStatus?.uppercase() == "FINALIZED" && child.reportAccessRestricted == true

private fun positionText(child: ParentChildSummaryDto): String {
    if (isRestrictedReport(child)) return "Fee clearance required"
    val pos = child.reportPosition
    if (!isPublishedReport(child) || pos == null || pos <= 0) return "Not available"
    val suffix = if (pos % 100 in 11..13) "th" else when (pos % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$pos$suffix"
}

private fun attendanceText(child: ParentChildSummaryDto): String {
    val present = child.presentCount ?: 0
    val absent = child.absentCount ?: 0
    val late = child.lateCount ?: 0
    val excused = child.excusedCount ?: 0
    val total = present + absent + late + excused
    if (total <= 0L) return "No records"
    val rate = child.attendanceRatePercentage ?: (((present + late).toDouble() / total.toDouble()) * 1000.0).let { kotlin.math.round(it) / 10.0 }
    return "$present present · $absent absent · ${rate}%"
}

private fun feeLabel(child: ParentChildSummaryDto): String {
    val status = child.feeStatus?.uppercase()
    val balance = child.feeBalanceDue ?: 0.0
    val paid = child.feeAmountPaid ?: 0.0
    val hasAmounts = (child.feeBillCount ?: 0) > 0 || (child.feeTotalAmount ?: 0.0) > 0.0 || paid > 0.0 || balance > 0.0
    return when {
        !hasAmounts && status.isNullOrBlank() -> "No bills"
        status == "PAID" || (balance <= 0.0 && hasAmounts) -> "Paid"
        status == "PARTIALLY_PAID" || (paid > 0.0 && balance > 0.0) -> "Partially paid (${balance})"
        status == "UNPAID" || status == "PENDING" || balance > 0.0 -> "Not paid (${balance})"
        else -> "No bills"
    }
}

private fun averageText(child: ParentChildSummaryDto): String {
    if (isRestrictedReport(child)) return "Locked"
    if (!isPublishedReport(child)) return "Not available"
    val avg = child.reportAverageScore?.let { ((kotlin.math.round(it * 10.0)) / 10.0).toString() } ?: "-"
    val grade = child.reportGradeLabel?.takeIf { it.isNotBlank() }
    return listOfNotNull(avg, grade).joinToString(" · ")
}
