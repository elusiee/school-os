package com.empuci.schoolmgt.feature.dashboard.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.core.ui.theme.*

/** Presentation-only navigation model: actual access continues to use the existing permission filter. */
internal data class SchoolOSHomeModule(
    val title: String,
    val permission: String,
    val description: String,
    val icon: ImageVector
)

@Composable
internal fun SchoolOSDashboardHome(
    modifier: Modifier,
    firstName: String,
    schoolName: String,
    contextName: String,
    branchNames: List<Pair<String, String>>,
    activeBranchId: String?,
    onSelectBranch: (String?) -> Unit,
    modules: List<SchoolOSHomeModule>,
    canViewTotals: Boolean,
    permissionCount: Int,
    assignmentCount: Int,
    onLogout: () -> Unit,
    loggingOut: Boolean,
    onOpenStudents: () -> Unit,
    onOpenAcademics: () -> Unit,
    onOpenAcademicSetup: () -> Unit,
    onOpenStaff: () -> Unit,
    onOpenParents: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenAssessments: () -> Unit,
    onOpenReportCards: () -> Unit,
    onOpenBroadcast: () -> Unit = {},
    onOpenNews: () -> Unit = {},
    onOpenMessages: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenCampuses: () -> Unit = {},
    onOpenGradeScales: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenReports: () -> Unit = {},
    onOpenLibrary: () -> Unit = {},
    onOpenCommunication: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    onOpenFinance: () -> Unit = {},
    onOpenPaymentSettings: () -> Unit = {},
    onOpenSubscription: () -> Unit = {},
    onOpenParentPortal: () -> Unit = {},
    onOpenChildSchedule: () -> Unit = {},
    onOpenChildAssignments: () -> Unit = {},
    onOpenPublicScheduleSettings: () -> Unit = {},
    onOpenAssignments: () -> Unit = {},
    onOpenTimetableAuthoring: () -> Unit = {},
    onOpenForms: () -> Unit = {},
    onOpenCustomFields: () -> Unit = {},
    onOpenAssessmentScheduling: () -> Unit = {},
    onOpenFiles: () -> Unit = {},
    onOpenOrganizationOverview: () -> Unit = {},
    onOpenGate: () -> Unit = {},
    onOpenCareers: () -> Unit = {},
onOpenStudentSafety: () -> Unit = {},
    onOpenChildSafety: () -> Unit = {},
    onOpenMyChildren: () -> Unit = {},
    onOpenSchool: () -> Unit = {}
) {
    val destinations: Map<String, () -> Unit> = mapOf(
        "ANNOUNCEMENT_VIEW" to onOpenBroadcast,
        "CAMPUSES_MODULE" to onOpenCampuses,
        "GRADE_SCALES_MODULE" to onOpenGradeScales,
        "SETTINGS_MODULE" to onOpenSettings,
        "REPORTS_AUDIT_MODULE" to onOpenReports,
        "LIBRARY_MODULE" to onOpenLibrary,
        "COMMUNICATION_MODULE" to onOpenCommunication,
        "NEWS_MODULE" to onOpenNews,
        "MESSAGES_MODULE" to onOpenMessages,
        "NOTIFICATIONS_MODULE" to onOpenNotifications,
        "CALENDAR_MODULE" to onOpenCalendar,
        "FINANCE_MODULE" to onOpenFinance,
        "PAYMENT_SETTINGS_MODULE" to onOpenPaymentSettings,
        "SUBSCRIPTION_MODULE" to onOpenSubscription,
        "PARENT_PORTAL_VIEW" to onOpenMyChildren,
        "PARENT_PORTAL_SCHEDULE_MODULE" to onOpenParentPortal,
        "MY_CHILDREN_MODULE" to onOpenMyChildren,
        "CHILD_SCHEDULE_MODULE" to onOpenChildSchedule,
        "CHILD_ASSIGNMENTS_MODULE" to onOpenChildAssignments,
        "PUBLIC_SCHEDULE_SETTINGS_MODULE" to onOpenPublicScheduleSettings,
        "ASSIGNMENTS_MODULE" to onOpenAssignments,
        "TIMETABLE_AUTHORING_MODULE" to onOpenTimetableAuthoring,
        "FORMS_MODULE" to onOpenForms,
        "CUSTOM_FIELDS_MODULE" to onOpenCustomFields,
        "ASSESSMENT_SCHEDULING_MODULE" to onOpenAssessmentScheduling,
        "FILES_MODULE" to onOpenFiles,
        "ORGANIZATION_OVERVIEW_MODULE" to onOpenOrganizationOverview,
        "GATE_MODULE" to onOpenGate,
        "CAREERS_MODULE" to onOpenCareers,
"STUDENT_SAFETY_MODULE" to onOpenStudentSafety,
        "CHILD_SAFETY_MODULE" to onOpenChildSafety,
        "SCHOOL_VIEW" to onOpenSchool,
        "STUDENT_VIEW" to onOpenStudents,
        "ACADEMIC_SESSION_VIEW" to onOpenAcademics,
        "CLASS_SECTION_VIEW" to onOpenAcademicSetup,
        "STAFF_VIEW" to onOpenStaff,
        "PARENT_VIEW" to onOpenParents,
        "ATTENDANCE_VIEW" to onOpenAttendance,
        "ASSESSMENT_VIEW" to onOpenAssessments,
        "RESULT_VIEW" to onOpenReportCards
    )
    val quickOrder = listOf(
        "ATTENDANCE_VIEW", "ASSESSMENT_VIEW", "RESULT_VIEW", "STUDENT_VIEW", "CLASS_SECTION_VIEW", "STAFF_VIEW", "PARENT_VIEW"
    )
    val quickActions = remember(modules) {
        quickOrder.mapNotNull { code -> modules.firstOrNull { it.permission == code } }
    }

    val colors = MaterialTheme.colorScheme
    val guideCard = com.empuci.schoolmgt.feature.onboarding.LocalGuideCard.current
    val summaryVm: DashboardSummaryViewModel = org.koin.compose.viewmodel.koinViewModel()
    val summary by summaryVm.state.collectAsStateWithLifecycle()
    // Re-read the totals whenever Home appears, so a campus created a moment ago is counted straight away.
    // Roles without DASHBOARD_VIEW (parents, for example) must never call the protected totals endpoint.
    LaunchedEffect(canViewTotals) { if (canViewTotals) summaryVm.refresh() }
    val campusCount = summary.totals?.campuses?.toInt() ?: branchNames.size
    BoxWithConstraints(modifier.fillMaxSize().background(colors.background), contentAlignment = Alignment.TopCenter) {
        val contentWidth = minOf(maxWidth, SchoolOSSize.contentMax) - SchoolOSSpace.screen * 2
        val quickColumns = (contentWidth / (SchoolOSSize.quickActionMin * LocalDensity.current.fontScale)).toInt().coerceIn(2, 4)
        LazyColumn(Modifier.widthIn(max = SchoolOSSize.contentMax).fillMaxWidth(),
            contentPadding = PaddingValues(start = SchoolOSSpace.screen, end = SchoolOSSpace.screen,
                top = SchoolOSSpace.sm, bottom = SchoolOSSpace.xl),
            verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xl)) {
            // 1. Welcome hero
            item {
                SchoolOSHeroCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                        SchoolOSAvatar(firstName, onHero = true)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                            Text(schoolName, style = MaterialTheme.typography.labelMedium,
                                color = LocalContentColor.current.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Welcome back, $firstName", style = MaterialTheme.typography.headlineSmall,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        SchoolOSIconButton(onClick = onLogout, enabled = !loggingOut) {
                            SchoolOSActionIcon(Icons.Default.Logout, "Sign out")
                        }
                    }
                    if (loggingOut) {
                        Spacer(Modifier.height(SchoolOSSpace.md))
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = LocalContentColor.current,
                            trackColor = LocalContentColor.current.copy(alpha = 0.25f))
                    }
                    Spacer(Modifier.height(SchoolOSSpace.lg))
                    Row(Modifier.clip(SchoolOSShape.pill).background(LocalContentColor.current.copy(alpha = 0.16f))
                        .padding(horizontal = SchoolOSSpace.md, vertical = SchoolOSSpace.sm),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                        Icon(Icons.Default.LocationOn, null, Modifier.size(SchoolOSSize.buttonIcon))
                        Text(contextName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            guideCard?.let { card -> item { card() } }
            // 2. Access overview
            item {
                SchoolOSCard {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                        val stats = listOf(modules.size.toString() to "Modules", permissionCount.toString() to "Access",
                            campusCount.toString() to "Campuses", assignmentCount.toString() to "Roles")
                        stats.forEachIndexed { index, (value, label) ->
                            if (index > 0) VerticalDivider(thickness = SchoolOSSize.hairline, color = colors.outlineVariant)
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                                Text(value, style = MaterialTheme.typography.titleLarge, color = colors.primary)
                                Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            // 3. Live school totals (only for roles allowed to read the protected summary endpoint)
            if (canViewTotals) item { DashboardSummaryCard() }
            // 4. Quick actions
            if (quickActions.isNotEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                    SchoolOSSectionHeader("Quick actions")
                    quickActions.chunked(quickColumns).forEachIndexed { rowIndex, row ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                            row.forEachIndexed { column, module ->
                                SchoolOSCard(Modifier.weight(1f).fillMaxHeight(),
                                    onClick = { destinations[module.permission]?.invoke() }) {
                                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                                        SchoolOSIconTile(module.icon, accent = rowIndex * quickColumns + column)
                                        Text(module.title, style = MaterialTheme.typography.labelMedium,
                                            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            repeat(quickColumns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            // 5. Modules (grouped to reduce scrolling)
            item {
                val categories = listOf(
                    "People" to listOf("STUDENT_VIEW","STAFF_VIEW","PARENT_VIEW","PARENT_PORTAL_VIEW"),
                    "Academics" to listOf("ACADEMIC_SESSION_VIEW","CLASS_SECTION_VIEW","GRADE_SCALES_MODULE","ATTENDANCE_VIEW","ASSESSMENT_VIEW","RESULT_VIEW","ASSIGNMENTS_MODULE","TIMETABLE_AUTHORING_MODULE","ASSESSMENT_SCHEDULING_MODULE"),
                    "Communication" to listOf("NEWS_MODULE","ANNOUNCEMENT_VIEW","MESSAGES_MODULE","NOTIFICATIONS_MODULE"),
                    "Operations" to listOf("CALENDAR_MODULE","FORMS_MODULE","CUSTOM_FIELDS_MODULE","FILES_MODULE","LIBRARY_MODULE","GATE_MODULE","STUDENT_SAFETY_MODULE","CHILD_SAFETY_MODULE"),
                    "Finance & admin" to listOf("FINANCE_MODULE","PAYMENT_SETTINGS_MODULE","SUBSCRIPTION_MODULE","REPORTS_AUDIT_MODULE","ORGANIZATION_OVERVIEW_MODULE"),
                    "School setup" to listOf("SCHOOL_VIEW","CAMPUSES_MODULE","SETTINGS_MODULE","PUBLIC_SCHEDULE_SETTINGS_MODULE","PARENT_PORTAL_SCHEDULE_MODULE")
                )
                val categorized = linkedMapOf<String, List<SchoolOSHomeModule>>()
                val used = mutableSetOf<String>()
                categories.forEach { (name, ids) ->
                    val itemsIn = modules.filter { it.permission in ids }
                    if (itemsIn.isNotEmpty()) { categorized[name] = itemsIn; used += itemsIn.map { it.permission } }
                }
                val rest = modules.filter { it.permission !in used }
                if (rest.isNotEmpty()) categorized["More"] = rest
                var expanded by remember { mutableStateOf(categorized.keys.firstOrNull()?.let { setOf(it) } ?: emptySet()) }

                Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm)) {
                    SchoolOSSectionHeader("Your modules", count = modules.size)
                    Text("Grouped by area. Tap a category to show or hide modules.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (modules.isEmpty()) SchoolOSEmptyState("No modules in this context",
                        "Switch campus or ask an administrator to review your access.")
                    categorized.entries.forEachIndexed { catIndex, (name, itemsIn) ->
                        val isOpen = name in expanded
                        SchoolOSCard(onClick = { expanded = if (isOpen) expanded - name else expanded + name }) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(name, style = MaterialTheme.typography.titleSmall)
                                    Text("${itemsIn.size} module${if (itemsIn.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(if (isOpen) "Hide" else "Show", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (isOpen) {
                            Column(verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.sm), modifier = Modifier.padding(start = SchoolOSSpace.xs)) {
                                itemsIn.forEachIndexed { index, module ->
                                    val action = destinations[module.permission]
                                    SchoolOSModuleCard(module.title, module.description, module.icon, accent = catIndex * 3 + index, onClick = action,
                                        trailing = if (action == null) ({ SchoolOSStatusPill("Coming soon") }) else null)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
