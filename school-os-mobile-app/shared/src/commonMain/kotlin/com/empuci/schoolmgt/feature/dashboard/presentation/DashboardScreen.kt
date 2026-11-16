package com.empuci.schoolmgt.feature.dashboard.presentation

import com.empuci.schoolmgt.core.ui.components.*
import com.empuci.schoolmgt.feature.finance.domain.FinancePermissions
import com.empuci.schoolmgt.feature.finance.presentation.FinanceRoute
import com.empuci.schoolmgt.core.ui.theme.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.unit.dp
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.empuci.schoolmgt.core.security.ModuleAccess
import com.empuci.schoolmgt.feature.onboarding.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import com.empuci.schoolmgt.core.security.PermissionEvaluator
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.core.security.UserSession
import com.empuci.schoolmgt.feature.auth.data.AuthApi
import com.empuci.schoolmgt.feature.students.presentation.StudentsRoute
import com.empuci.schoolmgt.feature.access.presentation.AccessAdminRoute
import com.empuci.schoolmgt.feature.academics.presentation.AcademicRoute
import com.empuci.schoolmgt.feature.academicsetup.presentation.AcademicSetupRoute
import com.empuci.schoolmgt.feature.staff.presentation.StaffRoute
import com.empuci.schoolmgt.feature.parents.presentation.ParentRoute
import com.empuci.schoolmgt.feature.attendance.presentation.AttendanceRoute
import com.empuci.schoolmgt.feature.assessment.presentation.AssessmentRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import androidx.compose.runtime.LaunchedEffect

private val Ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
private val Navy: Color @Composable get() = MaterialTheme.colorScheme.primary
private val Slate: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val Blue: Color @Composable get() = MaterialTheme.colorScheme.primary
private val Page: Color @Composable get() = MaterialTheme.colorScheme.background
private val Line: Color @Composable get() = MaterialTheme.colorScheme.outline

internal data class ModuleEntry(
    val title: String,
    val permission: String,
    val description: String,
    val icon: ImageVector
)

// Permission codes gate legacy entries; *_MODULE values are navigation IDs.
// Where the API omits permission declarations, the server authorizes each request.
private val knownModules = listOf(
    ModuleEntry("Campuses", "CAMPUSES_MODULE", "Campus names, addresses & timezones", Icons.Filled.School),
    ModuleEntry("Grade scales", "GRADE_SCALES_MODULE", "Score ranges, grade labels & remarks", Icons.Filled.Assessment),
    ModuleEntry("School settings & branding", "SETTINGS_MODULE", "School identity, appearance & admission numbers", Icons.Filled.Settings),
    ModuleEntry("School", "SCHOOL_VIEW", "School details", Icons.Filled.School),
    ModuleEntry("Students", "STUDENT_VIEW", "Student records", Icons.Filled.People),
    ModuleEntry("Academic calendar", "ACADEMIC_SESSION_VIEW", "Sessions & terms", Icons.Filled.DateRange),
    ModuleEntry("Academic setup", "CLASS_SECTION_VIEW", "Classes, sections & subjects", Icons.Filled.AccountTree),
    ModuleEntry("Staff", "STAFF_VIEW", "Staff records & roles", Icons.Filled.People),
    ModuleEntry("Parents & children", "PARENT_VIEW", "Family links & children", Icons.Filled.People),
    ModuleEntry("Attendance", "ATTENDANCE_VIEW", "Daily attendance", Icons.Filled.People),
    ModuleEntry("Assessments", "ASSESSMENT_VIEW", "CA, exams & grading rules", Icons.Filled.DateRange),
    ModuleEntry("Announcement broadcast", "ANNOUNCEMENT_VIEW", "Compose and send school broadcasts", Icons.Filled.Campaign),
    ModuleEntry("Reports & audit", "REPORTS_AUDIT_MODULE", "Report jobs & activity history", Icons.Filled.Assessment),
    ModuleEntry("Library management", "LIBRARY_MODULE", "Books, loans & returns", Icons.Filled.MenuBook),
    ModuleEntry("Communication & notifications", "COMMUNICATION_MODULE", "Announcements, messages & alerts", Icons.Filled.Campaign),
    ModuleEntry("Calendar & events", "CALENDAR_MODULE", "Events & school closures", Icons.Filled.Event),
    ModuleEntry("School fees & finance", "FINANCE_MODULE", "Fees, invoices & payments", Icons.Filled.AccountBalance),
    ModuleEntry("Report cards", "RESULT_VIEW", "Review and download PDFs", Icons.Filled.DateRange)
)

internal fun visibleModules(permissions: List<String>): List<ModuleEntry> {
    val granted = permissions.toSet()
    return knownModules.filter { ModuleAccess.visible(it.permission, granted) }
}

internal fun moduleMenuDestinations(permissions: List<String>): List<SchoolOSModuleDestination> = buildList {

        add(SchoolOSModuleDestination("HOME", "Home", Icons.Filled.Home))
        addAll(visibleModules(permissions).map { SchoolOSModuleDestination(it.permission, it.title, it.icon) })
        if (ModuleAccess.visible("MANAGE_ACCESS", permissions.toSet()))
            add(SchoolOSModuleDestination("MANAGE_ACCESS", "Users & access", Icons.Filled.Security))
        add(SchoolOSModuleDestination("MY_ACCESS", "My access", Icons.Filled.Security))
        add(SchoolOSModuleDestination("PROFILE", "Profile & theme", Icons.Filled.Person))
    
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DashboardRoute(session: UserSession) {
    val manager = koinInject<SessionManager>()
    val authApi = koinInject<AuthApi>()
    val activeBranchId by manager.activeBranchId.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var loggingOut by remember { mutableStateOf(false) }
    var remoteLogoutFailed by remember { mutableStateOf(false) }
    var studentsOpen by remember { mutableStateOf(false) }
    var accessAdminOpen by remember { mutableStateOf(false) }
    var academicsOpen by remember { mutableStateOf(false) }
    var academicSetupOpen by remember { mutableStateOf(false) }
    var staffOpen by remember { mutableStateOf(false) }
    var parentsOpen by remember { mutableStateOf(false) }
    var attendanceOpen by remember { mutableStateOf(false) }
    var reportCardsOpen by remember { mutableStateOf(false) }
    var assessmentOpen by remember { mutableStateOf(false) }
    var communicationEntry by remember { mutableIntStateOf(0) }
    var communicationStart by remember { mutableStateOf(com.empuci.schoolmgt.feature.communication.CommTab.ANNOUNCEMENTS) }
    val notificationCenter=org.koin.compose.koinInject<com.empuci.schoolmgt.feature.communication.NotificationCenter>()
    val notificationCount by notificationCenter.state.collectAsStateWithLifecycle()
    val notificationLifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(notificationLifecycle,notificationCenter) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event -> if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME)notificationCenter.refresh() }
        notificationLifecycle.lifecycle.addObserver(observer)
        onDispose { notificationLifecycle.lifecycle.removeObserver(observer) }
    }
    var broadcastOpen by remember { mutableStateOf(false) }
    var campusesOpen by remember { mutableStateOf(false) }
    var gradeScalesOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var reportsOpen by remember { mutableStateOf(false) }
    var libraryOpen by remember { mutableStateOf(false) }
    var communicationOpen by remember { mutableStateOf(false) }
    var supportOpen by remember { mutableStateOf(false) }
    var legalOpen by remember { mutableStateOf(false) }
    var guideOpen by remember { mutableStateOf(false) }
    var guideSheet by remember { mutableStateOf<String?>(null) }
    val guideVm: OnboardingViewModel = org.koin.compose.viewmodel.koinViewModel()
    val guide by guideVm.state.collectAsStateWithLifecycle()
    var calendarOpen by remember { mutableStateOf(false) }
    var financeOpen by remember { mutableStateOf(false) }
    var dashboardTab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val menuPermissions = remember(session, activeBranchId) { PermissionEvaluator.visiblePermissionCodes(session, activeBranchId) }
    val menuDestinations = moduleMenuDestinations(menuPermissions)
    val selectedModule = when {
        broadcastOpen -> "ANNOUNCEMENT_VIEW"
        campusesOpen -> "CAMPUSES_MODULE"
        gradeScalesOpen -> "GRADE_SCALES_MODULE"
        settingsOpen -> "SETTINGS_MODULE"
        reportsOpen -> "REPORTS_AUDIT_MODULE"
        libraryOpen -> "LIBRARY_MODULE"
        communicationOpen -> "COMMUNICATION_MODULE"
        calendarOpen -> "CALENDAR_MODULE"
        financeOpen -> "FINANCE_MODULE"
        studentsOpen -> "STUDENT_VIEW"
        accessAdminOpen -> "MANAGE_ACCESS"
        academicsOpen -> "ACADEMIC_SESSION_VIEW"
        academicSetupOpen -> "CLASS_SECTION_VIEW"
        staffOpen -> "STAFF_VIEW"
        parentsOpen -> "PARENT_VIEW"
        attendanceOpen -> "ATTENDANCE_VIEW"
        assessmentOpen -> "ASSESSMENT_VIEW"
        reportCardsOpen -> "RESULT_VIEW"
        dashboardTab == 1 -> "MY_ACCESS"
        dashboardTab == 2 -> "PROFILE"
        dashboardTab == 3 -> "SCHOOL_VIEW"
        else -> "HOME"
    }
    androidx.compose.runtime.LaunchedEffect(selectedModule,activeBranchId) { notificationCenter.refresh() }
    fun selectMenuModule(id: String) {
        if (id!="NOTIFICATIONS_HISTORY" && menuDestinations.none { it.id == id }) return
        guideOpen = false; campusesOpen = false; gradeScalesOpen = false; broadcastOpen = false; settingsOpen = false; reportsOpen = false; libraryOpen = false; communicationOpen = false; supportOpen = false; legalOpen = false; calendarOpen = false; financeOpen = false; studentsOpen = false; accessAdminOpen = false; academicsOpen = false
        academicSetupOpen = false; staffOpen = false; parentsOpen = false
        attendanceOpen = false; assessmentOpen = false; reportCardsOpen = false
        when (id) {
            "ANNOUNCEMENT_VIEW" -> broadcastOpen = true
            "CAMPUSES_MODULE" -> campusesOpen = true
            "GRADE_SCALES_MODULE" -> gradeScalesOpen = true
            "SETTINGS_MODULE" -> settingsOpen = true
            "REPORTS_AUDIT_MODULE" -> reportsOpen = true
            "LIBRARY_MODULE" -> libraryOpen = true
            "NOTIFICATIONS_HISTORY" -> {communicationStart=com.empuci.schoolmgt.feature.communication.CommTab.INBOX;communicationEntry++;communicationOpen=true}
            "COMMUNICATION_MODULE" -> {communicationStart=com.empuci.schoolmgt.feature.communication.CommTab.ANNOUNCEMENTS;communicationEntry++;communicationOpen=true}
            "CALENDAR_MODULE" -> calendarOpen = true
            "FINANCE_MODULE" -> financeOpen = true
            "STUDENT_VIEW" -> studentsOpen = true
            "MANAGE_ACCESS" -> accessAdminOpen = true
            "ACADEMIC_SESSION_VIEW" -> academicsOpen = true
            "CLASS_SECTION_VIEW" -> academicSetupOpen = true
            "STAFF_VIEW" -> staffOpen = true
            "PARENT_VIEW" -> parentsOpen = true
            "ATTENDANCE_VIEW" -> attendanceOpen = true
            "ASSESSMENT_VIEW" -> assessmentOpen = true
            "RESULT_VIEW" -> reportCardsOpen = true
            "MY_ACCESS" -> dashboardTab = 1
            "PROFILE" -> dashboardTab = 2
            "SCHOOL_VIEW" -> dashboardTab = 3
            else -> dashboardTab = 0
        }
    }
    BackHandler(enabled = studentsOpen && !accessAdminOpen) { studentsOpen = false }

    fun logoutFromServer() {
        if (loggingOut) return
        scope.launch {
            loggingOut = true
            try {
                authApi.logout(session)
                manager.logout()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                remoteLogoutFailed = true
            } finally {
                loggingOut = false
            }
        }
    }

    val goToGuideStep: (GuideStep) -> Unit = { step ->
        guideVm.startStep(step.id); guideOpen = false; guideSheet = null; selectMenuModule(step.target)
    }
    val guideCard: (@Composable () -> Unit)? = if (guide.eligible && !guide.cardHidden && !guide.allRequiredDone) ({
        GuideHomeCard(guide, onContinue = { next -> if (next == null) guideOpen = true else goToGuideStep(next) },
            onOpenGuide = { guideOpen = true }, onHide = guideVm::hideCard)
    }) else null
    val openGuide: (() -> Unit)? = if (guide.eligible) ({ guideOpen = true }) else null
    // Re-check progress whenever the person moves between screens while a step is active.
    LaunchedEffect(selectedModule, guideOpen, guide.active) { if (guide.active != null) guideVm.refresh() }
    CompositionLocalProvider(LocalGuideCard provides guideCard, LocalOpenGuide provides openGuide, LocalSchoolOSBell provides SchoolOSBellState(notificationCount.count,notificationCount.known,notificationCount.partial,notificationCenter::refresh)) {
    SchoolOSModuleDrawer(menuDestinations, selectedModule, ::selectMenuModule) {
    val coachShown = guide.active != null && !guideOpen
    Column(Modifier.fillMaxSize()) {
    if (coachShown) GuideCoachBar(guide, onHowTo = { guideSheet = guide.active }, onDone = { guide.active?.let(guideVm::confirm) },
        onCheck = guideVm::refresh, onClose = guideVm::stopCoach, onNext = goToGuideStep)
    Box(Modifier.weight(1f).then(if (coachShown) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)) {
    if (guideOpen) {
        OnboardingRoute(guide, guideVm, onBack = { guideOpen = false }, onGo = goToGuideStep)
    } else if (campusesOpen) {
        com.empuci.schoolmgt.feature.branches.BranchRoute(onBack = { campusesOpen = false })
    } else if (gradeScalesOpen) {
        com.empuci.schoolmgt.feature.gradescales.GradeScaleRoute(onBack = { gradeScalesOpen = false })
    } else if (settingsOpen) {
        com.empuci.schoolmgt.feature.settings.SchoolSettingsRoute(onBack = { settingsOpen = false })
    } else if (broadcastOpen) {
        com.empuci.schoolmgt.feature.broadcast.presentation.AnnouncementBroadcastRoute(onBack = { broadcastOpen = false })
    } else if (reportsOpen) {
        com.empuci.schoolmgt.feature.reports.ReportsRoute(onBack = { reportsOpen = false })
    } else if (libraryOpen) {
        com.empuci.schoolmgt.feature.library.LibraryRoute(onBack = { libraryOpen = false })
    } else if (legalOpen) {
        com.empuci.schoolmgt.feature.legal.LegalRoute(onBack = { legalOpen = false })
    } else if (supportOpen) {
        com.empuci.schoolmgt.feature.support.SupportRoute(onBack = { supportOpen = false })
    } else if (communicationOpen) {
        key(communicationEntry) { com.empuci.schoolmgt.feature.communication.CommunicationRoute(onBack = { communicationOpen = false },initialTab=communicationStart) }
    } else if (calendarOpen) {
        com.empuci.schoolmgt.feature.calendar.CalendarRoute(onBack = { calendarOpen = false })
    } else if (financeOpen) {
        FinanceRoute(onBack = { financeOpen = false })
    } else if (reportCardsOpen) {
        com.empuci.schoolmgt.feature.reportcards.ReportCardsRoute(onBack = { reportCardsOpen = false })
    } else if (assessmentOpen) {
        AssessmentRoute(onBack = { assessmentOpen = false })
    } else if (attendanceOpen) {
        AttendanceRoute(onBack = { attendanceOpen = false })
    } else if (parentsOpen) {
        ParentRoute(onBack = { parentsOpen = false })
    } else if (staffOpen) {
        StaffRoute(onBack = { staffOpen = false })
    } else if (academicSetupOpen) {
        AcademicSetupRoute(onBack = { academicSetupOpen = false })
    } else if (academicsOpen) {
        AcademicRoute(onBack = { academicsOpen = false })
    } else if (accessAdminOpen) {
        AccessAdminRoute(onBack = { accessAdminOpen = false })
    } else if (studentsOpen) {
        StudentsRoute(onBack = { studentsOpen = false })
    } else {
        SchoolDashboard(
            tab = dashboardTab, onTabChange = { dashboardTab = it },
            session = session,
            activeBranchId = activeBranchId,
            onSelectBranch = manager::selectBranch,
            onLogout = ::logoutFromServer,
            loggingOut = loggingOut,
            onOpenStudents = { studentsOpen = true },
            onOpenAccessAdmin = { accessAdminOpen = true },
            onOpenAcademics = { academicsOpen = true },
            onOpenAcademicSetup = { academicSetupOpen = true },
            onOpenStaff = { staffOpen = true },
            onOpenParents = { parentsOpen = true },
            onOpenAttendance = { attendanceOpen = true },
            onOpenAssessments = { assessmentOpen = true },
            onOpenReportCards = { reportCardsOpen = true },
            onOpenBroadcast = { selectMenuModule("ANNOUNCEMENT_VIEW") },
            onOpenCampuses = { selectMenuModule("CAMPUSES_MODULE") },
            onOpenGradeScales = { selectMenuModule("GRADE_SCALES_MODULE") },
            onOpenSettings = { selectMenuModule("SETTINGS_MODULE") },
            onOpenSupport = { supportOpen = true },
            onOpenLegal = { legalOpen = true },
            onOpenReports = { selectMenuModule("REPORTS_AUDIT_MODULE") },
            onOpenLibrary = { selectMenuModule("LIBRARY_MODULE") },
            onOpenCommunication = { selectMenuModule("COMMUNICATION_MODULE") },
            onOpenCalendar = { calendarOpen = true },
            onOpenFinance = { financeOpen = true }
        )
    }
    }
    }
    }

    }
    if (guide.welcome && !guideOpen) GuideWelcomeDialog(onStart = { guideVm.dismissWelcome(); guideOpen = true }, onLater = guideVm::dismissWelcome)
    guideSheet?.let { id ->
        guideStep(id)?.let { step -> GuideStepSheet(step, guide, guideVm, onClose = { guideSheet = null }, onGo = { goToGuideStep(step) }) }
    }
    if (remoteLogoutFailed) {
        AlertDialog(
            tonalElevation = SchoolOSSpace.none,
            onDismissRequest = { remoteLogoutFailed = false },
            title = { Text("Server sign-out failed") },
            text = {
                Text(
                    "The server has not confirmed token revocation. " +
                            "You can retry or clear credentials on this device only."
                )
            },
            confirmButton = {
                SchoolOSTextButton(onClick = {
                    remoteLogoutFailed = false
                    scope.launch { manager.logout() }
                }) { Text("Sign out here") }
            },
            dismissButton = {
                SchoolOSTextButton(onClick = {
                    remoteLogoutFailed = false
                    logoutFromServer()
                }) { Text("Retry") }
            }
        )
    }
}

@Composable
private fun SchoolDashboard(
    tab: Int, onTabChange: (Int) -> Unit,
    session: UserSession,
    activeBranchId: String?,
    onSelectBranch: (String?) -> Unit,
    onLogout: () -> Unit,
    loggingOut: Boolean,
    onOpenStudents: () -> Unit,
    onOpenAccessAdmin: () -> Unit,
    onOpenAcademics: () -> Unit,
    onOpenAcademicSetup: () -> Unit,
    onOpenStaff: () -> Unit,
    onOpenParents: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenAssessments: () -> Unit,
    onOpenBroadcast: () -> Unit,
    onOpenCampuses: () -> Unit,
    onOpenGradeScales: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSupport: () -> Unit,
    onOpenLegal: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenCommunication: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenReportCards: () -> Unit
) {
    val branches = remember(session) { PermissionEvaluator.explicitBranches(session) }
    val permissions = remember(session, activeBranchId) {
        PermissionEvaluator.visiblePermissionCodes(session, activeBranchId)
    }
    val modules = remember(permissions) {
        visibleModules(permissions)
    }
    val schoolName = remember(session) {
        session.user.assignments.firstNotNullOfOrNull { it.scope.organization?.name }
            ?: session.schoolSlug.replace('-', ' ').replaceFirstChar { it.uppercase() }
    }
    val selectedContext = if (activeBranchId == null) {
        "Organization context"
    } else {
        branches.firstOrNull { it.first == activeBranchId }?.second ?: "Selected branch"
    }

    Scaffold(
        topBar = { SchoolOSTopBar(if (tab == 3) "School" else "SchoolOS") },
        containerColor = Page,
        bottomBar = {
            // Floating pill navigation: sits above the content with a soft shadow.
            Box(Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = SchoolOSSpace.screen, vertical = SchoolOSSpace.sm),
                contentAlignment = Alignment.Center) {
                Surface(Modifier.widthIn(max = SchoolOSSize.navBarMax).fillMaxWidth(), shape = SchoolOSShape.hero,
                    color = MaterialTheme.colorScheme.surface, shadowElevation = 12.dp,
                    border = androidx.compose.foundation.BorderStroke(SchoolOSSize.hairline, MaterialTheme.colorScheme.outlineVariant)) {
                    NavigationBar(containerColor = Color.Transparent, tonalElevation = SchoolOSSpace.none,
                        windowInsets = androidx.compose.foundation.layout.WindowInsets(0.dp, 0.dp, 0.dp, 0.dp)) {
                        listOf(
                            Triple("Home", Icons.Filled.Home, 0),
                            Triple("Access", Icons.Filled.Security, 1),
                            Triple("Profile", Icons.Filled.Person, 2)
                        ).forEach { (label, icon, index) ->
                            NavigationBarItem(
                                selected = tab == index,
                                onClick = { onTabChange(index) },
                                icon = { Icon(icon, contentDescription = null, modifier = Modifier.size(SchoolOSSize.icon)) },
                                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant)
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        when (tab) {
            0 -> HomeContent(
                modifier = Modifier.padding(innerPadding),
                firstName = session.user.firstName,
                schoolName = schoolName,
                contextName = selectedContext,
                branchNames = branches,
                activeBranchId = activeBranchId,
                onSelectBranch = onSelectBranch,
                modules = modules,
                permissionCount = permissions.size,
                assignmentCount = session.user.assignments.size,
                onLogout = onLogout,
                loggingOut = loggingOut,
                onOpenStudents = onOpenStudents,
                onOpenAcademics = onOpenAcademics,
                onOpenAcademicSetup = onOpenAcademicSetup,
                onOpenStaff = onOpenStaff,
                onOpenParents = onOpenParents,
                onOpenAttendance = onOpenAttendance,
                onOpenAssessments = onOpenAssessments,
                onOpenBroadcast = onOpenBroadcast,
                onOpenCampuses = onOpenCampuses,
                onOpenGradeScales = onOpenGradeScales,
                onOpenSettings = onOpenSettings,
                onOpenReports = onOpenReports,
                onOpenLibrary = onOpenLibrary,
                onOpenCommunication = onOpenCommunication,
                onOpenCalendar = onOpenCalendar,
                onOpenFinance = onOpenFinance,
                onOpenReportCards = onOpenReportCards,
                onOpenSchool = { onTabChange(3) }
            )
            1 -> AccessContent(
                modifier = Modifier.padding(innerPadding),
                session = session,
                contextName = selectedContext,
                permissions = permissions,
                activeBranchId = activeBranchId,
                onOpenAccessAdmin = onOpenAccessAdmin
            )
            2 -> ProfileContent(
                modifier = Modifier.padding(innerPadding),
                session = session,
                schoolName = schoolName,
                onLogout = onLogout,
                loggingOut = loggingOut,
                onOpenSupport = onOpenSupport,
                onOpenLegal = onOpenLegal
            )
            else -> Box(Modifier.padding(innerPadding).fillMaxSize(), contentAlignment = Alignment.TopCenter) { Column(Modifier.widthIn(max = SchoolOSSize.contentMax).fillMaxWidth().padding(SchoolOSSpace.screen),
                verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                SchoolOSSectionHeading(schoolName, "School overview")
                SchoolOSKeyValueRow("School identifier", session.schoolSlug)
                SchoolOSKeyValueRow("Working context", selectedContext)
            } }
        }
    }
}

@Composable
private fun HomeContent(
    modifier: Modifier,
    firstName: String,
    schoolName: String,
    contextName: String,
    branchNames: List<Pair<String, String>>,
    activeBranchId: String?,
    onSelectBranch: (String?) -> Unit,
    modules: List<ModuleEntry>,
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
    onOpenBroadcast: () -> Unit,
    onOpenCampuses: () -> Unit,
    onOpenGradeScales: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenCommunication: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenReportCards: () -> Unit,
    onOpenSchool: () -> Unit
) {
    SchoolOSDashboardHome(
        modifier = modifier,
        firstName = firstName,
        schoolName = schoolName,
        contextName = contextName,
        branchNames = branchNames,
        activeBranchId = activeBranchId,
        onSelectBranch = onSelectBranch,
        modules = modules.map {
            SchoolOSHomeModule(
                title = it.title,
                permission = it.permission,
                description = it.description,
                icon = it.icon
            )
        },
        permissionCount = permissionCount,
        assignmentCount = assignmentCount,
        onLogout = onLogout,
        loggingOut = loggingOut,
        onOpenStudents = onOpenStudents,
        onOpenAcademics = onOpenAcademics,
        onOpenAcademicSetup = onOpenAcademicSetup,
        onOpenStaff = onOpenStaff,
        onOpenParents = onOpenParents,
        onOpenAttendance = onOpenAttendance,
                onOpenAssessments = onOpenAssessments,
                onOpenBroadcast = onOpenBroadcast,
                onOpenCampuses = onOpenCampuses,
                onOpenGradeScales = onOpenGradeScales,
                onOpenSettings = onOpenSettings,
                onOpenReports = onOpenReports,
                onOpenLibrary = onOpenLibrary,
                onOpenCommunication = onOpenCommunication,
                onOpenCalendar = onOpenCalendar,
                onOpenFinance = onOpenFinance,
                onOpenReportCards = onOpenReportCards,
                onOpenSchool = onOpenSchool
    )
}

@Composable
private fun SectionHeader(title: String, subtitle: String) = SchoolOSSectionHeading(title, subtitle)

@Composable
private fun WhitePanel(content: @Composable ColumnScope.() -> Unit) = SchoolOSPanel(Modifier.fillMaxWidth(), content = content)

@Composable
private fun ProfileContent(modifier: Modifier, session: UserSession, schoolName: String,
    onLogout: () -> Unit, loggingOut: Boolean, onOpenSupport: () -> Unit = {}, onOpenLegal: () -> Unit = {}) {
    val theme = LocalThemeController.current
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = SchoolOSSize.contentMax).fillMaxWidth(),
            contentPadding = PaddingValues(SchoolOSSpace.screen), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xl)) {
            item {
                SchoolOSHeroCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SchoolOSSpace.md)) {
                        SchoolOSAvatar(session.user.firstName, size = SchoolOSSize.touch + SchoolOSSpace.sm, onHero = true)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SchoolOSSpace.xs)) {
                            Text("${session.user.firstName} ${session.user.lastName}", style = MaterialTheme.typography.titleLarge,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(session.user.email, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(schoolName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            item { SchoolOSSection("Account") {
                SchoolOSListRow("${session.user.firstName} ${session.user.lastName}", session.user.email, icon = Icons.Default.Person)
                SchoolOSListRow("School", schoolName)
                SchoolOSListRow("Assignments", session.user.assignments.size.toString())
            } }
            item { SchoolOSSection("Appearance", subtitle = "Choose how SchoolOS looks on this device") {
                SchoolOSSegmented(theme.mode, ThemeMode.entries.map { it to it.name }, theme::select)
            } }
            item { SchoolOSSection("Help", subtitle = "Report a problem or ask the SchoolOS team") {
                LocalOpenGuide.current?.let { open ->
                    SchoolOSListRow("Setup guide", "Step-by-step help to set up your school", icon = Icons.Default.Info, onClick = open)
                }
                SchoolOSListRow("Help & support", "Open a ticket and follow the conversation", icon = Icons.Default.Info, onClick = onOpenSupport)
                SchoolOSListRow("Legal & privacy", "Terms, privacy policy and your data rights", icon = Icons.Default.Lock, onClick = onOpenLegal)
            } }
            item {
                if (loggingOut) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                SchoolOSCenteredAction { SchoolOSButton(if (loggingOut) "Signing out…" else "Sign out", onLogout, Modifier, style = SchoolOSButtonStyle.Secondary, enabled = !loggingOut) }
            }
        }
    }
}
