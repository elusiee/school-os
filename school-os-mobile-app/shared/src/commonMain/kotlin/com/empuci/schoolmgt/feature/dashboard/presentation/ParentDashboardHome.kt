package com.empuci.schoolmgt.feature.dashboard.presentation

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
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*
import com.empuci.schoolmgt.feature.parents.data.ParentApi
import com.empuci.schoolmgt.feature.parents.data.ParentChildSummaryDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

data class ParentDashboardState(
    val loading: Boolean = false,
    val children: List<ParentChildSummaryDto> = emptyList(),
    val error: String? = null,
)

class ParentDashboardViewModel(private val api: ParentApi) : ViewModel() {
    private val mutable = MutableStateFlow(ParentDashboardState())
    val state = mutable.asStateFlow()
    fun refresh() {
        if (mutable.value.loading) return
        mutable.value = mutable.value.copy(loading = true, error = null)
        viewModelScope.launch {
            try {
                val rows = runCatching { api.myChildrenSummary(SchoolRequestScope.ORGANIZATION) }
                    .getOrElse { api.myChildren(SchoolRequestScope.ORGANIZATION).map {
                        ParentChildSummaryDto(studentProfileId = it.studentProfileId, firstName = it.firstName, lastName = it.lastName,
                            admissionNumber = it.admissionNumber, branchId = it.branchId, branchName = it.branchName,
                            classSectionName = it.classSectionName, relationship = it.relationship, isPrimaryContact = it.isPrimaryContact)
                    } }
                mutable.value = mutable.value.copy(children = rows)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { mutable.value = mutable.value.copy(error = e.message ?: "Unable to load children") }
            finally { mutable.value = mutable.value.copy(loading = false) }
        }
    }
}

@Composable
internal fun ParentDashboardHome(
    modifier: Modifier,
    firstName: String,
    onOpenChildren: () -> Unit,
    onOpenChildSafety: () -> Unit,
    onOpenChildSchedule: () -> Unit,
    onOpenChildAssignments: () -> Unit,
    onOpenReportCards: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenBills: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenNotifications: () -> Unit,
    vm: ParentDashboardViewModel = koinViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.refresh() }
    val children = s.children
    val campuses = children.mapNotNull { it.branchName?.takeIf(String::isNotBlank) }.distinct().size
    val feesOutstanding = children.sumOf { (it.feeBalanceDue ?: 0.0).coerceAtLeast(0.0) }
    val attendanceRates = children.mapNotNull { c ->
        val total = (c.presentCount ?: 0) + (c.absentCount ?: 0) + (c.lateCount ?: 0) + (c.excusedCount ?: 0)
        if (total <= 0L) null else (c.attendanceRatePercentage ?: (((c.presentCount ?: 0) + (c.lateCount ?: 0)).toDouble() / total.toDouble() * 100.0))
    }
    val avgAttendance = if (attendanceRates.isEmpty()) null else attendanceRates.average()

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
        item {
            Text("Good day, $firstName", style = MaterialTheme.typography.headlineSmall)
            Text("Only children linked to your account appear here, across every campus of this school.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (s.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        s.error?.let { item { SchoolOSErrorBanner(it) } }

        item { SchoolOSSectionHeading("Family at a glance", null) }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                StatCard("Linked children", children.size.toString(), Modifier.weight(1f))
                StatCard("Campuses", campuses.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                StatCard("Fees outstanding", formatMoney(feesOutstanding), Modifier.weight(1f))
                StatCard("Avg attendance", avgAttendance?.let { "${((kotlin.math.round(it * 10.0)) / 10.0)}%" } ?: "-", Modifier.weight(1f))
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SchoolOSSectionHeading("Performance summary", null)
                SchoolOSTextButton(onClick = onOpenReportCards) { Text("Report cards") }
            }
        }
        if (!s.loading && children.isEmpty() && s.error == null) item {
            Text("No children are linked to this account yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(children, key = { "perf-" + it.studentProfileId.orEmpty() }) { child ->
            SchoolOSCard {
                Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    Text(child.displayName, style = MaterialTheme.typography.titleSmall)
                    Text(listOfNotNull(child.classSectionName, child.branchName).joinToString(" ? "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (child.reportTeacherRemark.isNullOrBlank()) "No teacher remark published yet." else child.reportTeacherRemark!!, style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        MiniStat("Position", positionText(child), Modifier.weight(1f))
                        MiniStat("Average", avgText(child), Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        MiniStat("Fees", feeText(child), Modifier.weight(1f))
                        MiniStat("Attendance", attText(child), Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                SchoolOSSectionHeading("My children", null)
                SchoolOSTextButton(onClick = onOpenChildren) { Text("View children") }
            }
        }
        items(children, key = { "child-" + it.studentProfileId.orEmpty() }) { child ->
            SchoolOSCard {
                Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                    Text(child.displayName, style = MaterialTheme.typography.titleMedium)
                    if (child.isPrimaryContact == true) SchoolOSStatusPill("Primary contact")
                    Text(child.admissionNumber ?: "No admission number", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    InfoLine("Class", child.classSectionName)
                    InfoLine("Campus", child.branchName)
                    InfoLine("Class teacher", child.classTeacherName)
                    InfoLine("Teacher phone", child.classTeacherPhone)
                    InfoLine("Position", positionText(child))
                    InfoLine("Attendance", attText(child))
                    InfoLine("Fees", feeText(child))
                    InfoLine("Average", avgText(child))
                }
            }
        }

        item { SchoolOSSectionHeading("Child information", "Quick links") }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                LinkRow("My children", onOpenChildren)
                LinkRow("Child safety & pickup", onOpenChildSafety)
                LinkRow("Child schedule", onOpenChildSchedule)
                LinkRow("Assignments", onOpenChildAssignments)
                LinkRow("Sessions & terms", onOpenSessions)
                LinkRow("Attendance", onOpenAttendance)
                LinkRow("Report cards", onOpenReportCards)
                LinkRow("Bills", onOpenBills)
            }
        }
    }
}

@Composable private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    SchoolOSCard(modifier = modifier) { Column { Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, style = MaterialTheme.typography.titleMedium) } }
}
@Composable private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) { Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, style = MaterialTheme.typography.bodyMedium) }
}
@Composable private fun InfoLine(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) { Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(min = 110.dp)); Text(value, style = MaterialTheme.typography.bodySmall) }
}
@Composable private fun LinkRow(label: String, onClick: () -> Unit) {
    SchoolOSListRow(label, icon = Icons.Default.ChevronRight, onClick = onClick)
}

private fun formatMoney(amount: Double): String {
    val rounded = kotlin.math.round(amount * 100.0) / 100.0
    return "NGN ${rounded}"
}
private fun isPublished(child: ParentChildSummaryDto) = child.reportStatus?.uppercase() == "FINALIZED" && child.reportAccessRestricted != true
private fun isRestricted(child: ParentChildSummaryDto) = child.reportStatus?.uppercase() == "FINALIZED" && child.reportAccessRestricted == true
private fun positionText(child: ParentChildSummaryDto): String {
    if (isRestricted(child)) return "Fee clearance required"
    val pos = child.reportPosition
    if (!isPublished(child) || pos == null || pos <= 0) return "Not available"
    val suffix = if (pos % 100 in 11..13) "th" else when (pos % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$pos$suffix"
}
private fun avgText(child: ParentChildSummaryDto): String {
    if (isRestricted(child)) return "Locked"
    if (!isPublished(child)) return "Not available"
    val avg = child.reportAverageScore?.let { ((kotlin.math.round(it * 10.0)) / 10.0).toString() } ?: "-"
    val grade = child.reportGradeLabel?.takeIf { it.isNotBlank() }
    return listOfNotNull(avg, grade).joinToString(" / ")
}
private fun attText(child: ParentChildSummaryDto): String {
    val p = child.presentCount ?: 0; val a = child.absentCount ?: 0; val l = child.lateCount ?: 0; val e = child.excusedCount ?: 0
    val total = p + a + l + e
    if (total <= 0L) return "No records this term"
    val rate = child.attendanceRatePercentage ?: (((p + l).toDouble() / total.toDouble()) * 100.0)
    return "$p present - $a absent (${((kotlin.math.round(rate * 10.0)) / 10.0)}%)"
}
private fun feeText(child: ParentChildSummaryDto): String {
    val status = child.feeStatus?.uppercase(); val balance = child.feeBalanceDue ?: 0.0; val paid = child.feeAmountPaid ?: 0.0
    val has = (child.feeBillCount ?: 0) > 0 || (child.feeTotalAmount ?: 0.0) > 0.0 || paid > 0.0 || balance > 0.0
    return when {
        !has && status.isNullOrBlank() -> "No bills"
        status == "PAID" || (balance <= 0.0 && has) -> "Paid"
        status == "PARTIALLY_PAID" || (paid > 0.0 && balance > 0.0) -> "Partially paid (NGN $balance due)"
        status == "UNPAID" || status == "PENDING" || balance > 0.0 -> "Not paid (NGN $balance due)"
        else -> "No bills"
    }
}
