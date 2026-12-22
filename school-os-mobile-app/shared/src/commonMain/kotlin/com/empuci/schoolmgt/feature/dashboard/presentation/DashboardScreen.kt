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
import com.empuci.schoolmgt.core.navigation.AppRoute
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
import androidx.compose.runtime.saveable.rememberSaveable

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
    ModuleEntry("News", "NEWS_MODULE", "School news posts", Icons.Filled.Newspaper),
    ModuleEntry("Announcements", "ANNOUNCEMENT_VIEW", "Send and track broadcast announcements", Icons.Filled.Campaign),
    ModuleEntry("Messages", "MESSAGES_MODULE", "Internal messages", Icons.Filled.Email),
    ModuleEntry("Notifications", "NOTIFICATIONS_MODULE", "Your alerts and notifications", Icons.Filled.Notifications),
    ModuleEntry("Reports & audit", "REPORTS_AUDIT_MODULE", "Report jobs & activity history", Icons.Filled.Assessment),
    ModuleEntry("Library management", "LIBRARY_MODULE", "Books, loans & returns", Icons.Filled.MenuBook),

    ModuleEntry("Calendar & events", "CALENDAR_MODULE", "Events & school closures", Icons.Filled.Event),
    ModuleEntry("School fees & finance", "FINANCE_MODULE", "Fees, invoices & payments", Icons.Filled.AccountBalance),
    ModuleEntry("Payment settings", "PAYMENT_SETTINGS_MODULE", "Bank details, currency and Paystack keys", Icons.Filled.Payment),
    ModuleEntry("Subscription & limits", "SUBSCRIPTION_MODULE", "School plan, entitlements and billing", Icons.Filled.CreditCard),
    ModuleEntry("My schedule", "PARENT_PORTAL_SCHEDULE_MODULE", "Your timetable, assessments and linked children", Icons.Filled.CalendarMonth),
    ModuleEntry("My children", "MY_CHILDREN_MODULE", "Children linked to your account", Icons.Filled.EscalatorWarning),
    ModuleEntry("Child schedule", "CHILD_SCHEDULE_MODULE", "Published timetable and assessments for a child", Icons.Filled.CalendarMonth),
    ModuleEntry("Child assignments", "CHILD_ASSIGNMENTS_MODULE", "Assignments, marks and feedback for a linked child", Icons.Filled.Assignment),
    ModuleEntry("Public schedule & form access", "PUBLIC_SCHEDULE_SETTINGS_MODULE", "Publish timetables, assessments and forms", Icons.Filled.Public),
    ModuleEntry("Assignments", "ASSIGNMENTS_MODULE", "Create, publish and track assignments", Icons.Filled.Assignment),
    ModuleEntry("Timetable authoring", "TIMETABLE_AUTHORING_MODULE", "Venues, periods and timetables", Icons.Filled.CalendarMonth),
    ModuleEntry("Forms", "FORMS_MODULE", "Forms, submissions and custom fields", Icons.Filled.Description),
    ModuleEntry("Custom fields", "CUSTOM_FIELDS_MODULE", "Extra information collected for users and students", Icons.Filled.ListAlt),
    ModuleEntry("Assessment scheduling", "ASSESSMENT_SCHEDULING_MODULE", "Assessment versions, sessions and invigilators", Icons.Filled.EventNote),
    ModuleEntry("Files", "FILES_MODULE", "School files and uploads", Icons.Filled.Folder),
    ModuleEntry("Organization overview", "ORGANIZATION_OVERVIEW_MODULE", "Cross-campus summary", Icons.Filled.Business),
    ModuleEntry("Gate", "GATE_MODULE", "Record arrivals, departures, scan cards and verified pickups", Icons.Filled.Security),
    ModuleEntry("Recruitment & onboarding", "CAREERS_MODULE", "Vacancies, applications, interviews, evaluations, offers and onboarding", Icons.Filled.Work),
    ModuleEntry("Student safety", "STUDENT_SAFETY_MODULE", "Read-only presence, late arrivals and movements", Icons.Filled.ChildCare),
    ModuleEntry("Child safety & pickup", "CHILD_SAFETY_MODULE", "Your child's presence, pickup codes and timeline", Icons.Filled.ChildCare),
    ModuleEntry("Report cards", "RESULT_VIEW", "Review and download PDFs", Icons.Filled.DateRange)
)

internal fun visibleModules(permissions: List<String>): List<ModuleEntry> {
    val granted = permissions.toSet()
    return knownModules.filter { ModuleAccess.visible(it.permission, granted) }
}

internal fun moduleMenuDestinations(
    permissions: List<String>,
    isParentPortal: Boolean = false,
): List<SchoolOSModuleDestination> = buildList {
    val granted = permissions.toSet()
    add(SchoolOSModuleDestination("HOME", "Dashboard", Icons.Filled.Home))
    if (isParentPortal) {
        fun addIfAllowed(moduleId: String, title: String, icon: ImageVector, fallbackPermission: String? = null) {
            val allowed = ModuleAccess.visible(moduleId, granted) || (fallbackPermission != null && fallbackPermission in granted)
            if (allowed) add(SchoolOSModuleDestination(moduleId, title, icon))
        }
        addIfAllowed("MY_CHILDREN_MODULE", "My children", Icons.Filled.EscalatorWarning, "PARENT_PORTAL_VIEW")
        addIfAllowed("CHILD_SAFETY_MODULE", "Child safety & pickup", Icons.Filled.Shield, "PARENT_PORTAL_VIEW")
        addIfAllowed("CHILD_SCHEDULE_MODULE", "Child schedule", Icons.Filled.CalendarMonth)
        addIfAllowed("CHILD_ASSIGNMENTS_MODULE", "Assignments", Icons.Filled.Assignment, "PARENT_PORTAL_VIEW")
        addIfAllowed("ACADEMIC_SESSION_VIEW", "Sessions & terms", Icons.Filled.DateRange, "ACADEMIC_SESSION_VIEW")
        addIfAllowed("ATTENDANCE_VIEW", "Attendance", Icons.Filled.HowToReg, "ATTENDANCE_VIEW")
        addIfAllowed("RESULT_VIEW", "Report cards", Icons.Filled.Description, "RESULT_VIEW")
        addIfAllowed("FINANCE_MODULE", "Bills", Icons.Filled.ReceiptLong)
        addIfAllowed("MESSAGES_MODULE", "Messages", Icons.Filled.Mail, "MESSAGES_MODULE")
        addIfAllowed("NOTIFICATIONS_MODULE", "Notifications", Icons.Filled.Notifications, "NOTIFICATIONS_MODULE")
        add(SchoolOSModuleDestination("PROFILE", "My profile", Icons.Filled.Person))
        add(SchoolOSModuleDestination("SECURITY_SETTINGS", "Security", Icons.Filled.Lock))
        return@buildList
    }

    addAll(visibleModules(permissions).map { SchoolOSModuleDestination(it.permission, it.title, it.icon) })
    if (ModuleAccess.visible("MANAGE_ACCESS", granted))
        add(SchoolOSModuleDestination("MANAGE_ACCESS", "Users", Icons.Filled.Security))
    if (ModuleAccess.visible("ROLE_VIEW", granted))
        add(SchoolOSModuleDestination("ROLE_VIEW", "Roles & permissions", Icons.Filled.Key))
    add(SchoolOSModuleDestination("MY_ACCESS", "My access", Icons.Filled.Security))
    add(SchoolOSModuleDestination("PROFILE", "Profile & theme", Icons.Filled.Person))
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DashboardRoute(session: UserSession) {
    val manager = koinInject<SessionManager>()
    val authApi = koinInject<AuthApi>()
    val activeBranchId by manager.activeBranchId.collectAsStateWithLifecycle()
    val activeAssignmentId by manager.activeAssignmentId.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var loggingOut by remember { mutableStateOf(false) }
    var remoteLogoutFailed by remember { mutableStateOf(false) }
    var routeKey by rememberSaveable { mutableStateOf(AppRoute.Home.key) }
    val route = AppRoute.fromKey(routeKey)
    var communicationGeneration by remember { mutableIntStateOf(0) }
    val notificationCenter=org.koin.compose.koinInject<com.empuci.schoolmgt.feature.communication.NotificationCenter>()
    val notificationCount by notificationCenter.state.collectAsStateWithLifecycle()
    val notificationLifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(notificationLifecycle,notificationCenter) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _,event -> if(event==androidx.lifecycle.Lifecycle.Event.ON_RESUME)notificationCenter.refresh() }
        notificationLifecycle.lifecycle.addObserver(observer)
        onDispose { notificationLifecycle.lifecycle.removeObserver(observer) }
    }
    var guideOpen by remember { mutableStateOf(false) }
    var guideSheet by remember { mutableStateOf<String?>(null) }
    val guideVm: OnboardingViewModel = org.koin.compose.viewmodel.koinViewModel()
    val guide by guideVm.state.collectAsStateWithLifecycle()
    var dashboardTab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val menuPermissions = remember(session, activeBranchId, activeAssignmentId) {
        PermissionEvaluator.visiblePermissionCodes(session, activeBranchId, activeAssignmentId)
    }
    val isParentPortal = remember(session, activeBranchId, activeAssignmentId) {
        PermissionEvaluator.isParentPortal(session, activeBranchId, activeAssignmentId)
    }
    val menuDestinations = remember(menuPermissions, isParentPortal) { moduleMenuDestinations(menuPermissions, isParentPortal) }
    val selectedModule = route.moduleId.ifEmpty {
        when (dashboardTab) {
            1 -> "MY_ACCESS"
            2 -> "PROFILE"
            3 -> "SCHOOL_VIEW"
            else -> "HOME"
        }
    }
    androidx.compose.runtime.LaunchedEffect(selectedModule, activeBranchId, activeAssignmentId) { notificationCenter.refresh() }
    androidx.compose.runtime.LaunchedEffect(notificationCenter, activeBranchId, activeAssignmentId) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            notificationCenter.refresh()
        }
    }
    fun navigate(to: AppRoute) {
        guideOpen = false
        routeKey = to.key
    }

    fun navigateHome() {
        routeKey = AppRoute.Home.key
    }

    fun selectMenuModule(id: String) {
        if (id != "NOTIFICATIONS_HISTORY" && menuDestinations.none { it.id == id }) return
        val target = when (id) {
            "NOTIFICATIONS_HISTORY" -> AppRoute.Communication("INBOX", communicationGeneration + 1).also {
                communicationGeneration++
            }
            "COMMUNICATION_MODULE" -> AppRoute.Communication("ANNOUNCEMENTS", communicationGeneration + 1).also {
                communicationGeneration++
            }
            "SECURITY_SETTINGS" -> AppRoute.Security
            "PROFILE" -> { dashboardTab = 2; AppRoute.Home }
            else -> AppRoute.fromModuleId(id) ?: AppRoute.Home
        }
        if (id != "PROFILE") navigate(target)
        when (id) {
            "MY_ACCESS" -> dashboardTab = 1
            "PROFILE" -> dashboardTab = 2
            "SCHOOL_VIEW" -> dashboardTab = 3
            else -> Unit
        }
    }

    BackHandler(enabled = route != AppRoute.Home) { routeKey = AppRoute.Home.key }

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
        guideVm.startStep(step.id); guideSheet = null; selectMenuModule(step.target)
    }
    val guideCard: (@Composable () -> Unit)? = if (guide.eligible && !guide.cardHidden && !guide.allRequiredDone) ({
        GuideHomeCard(guide, onContinue = { next -> if (next == null) navigate(AppRoute.Onboarding) else goToGuideStep(next) },
            onOpenGuide = { navigate(AppRoute.Onboarding) }, onHide = guideVm::hideCard)
    }) else null
    val openGuide: (() -> Unit)? = if (guide.eligible) ({ navigate(AppRoute.Onboarding) }) else null
    // Re-check progress whenever the person moves between screens while a step is active.
    LaunchedEffect(selectedModule, guideOpen, guide.active) { if (guide.active != null) guideVm.refresh() }
    CompositionLocalProvider(LocalGuideCard provides guideCard, LocalOpenGuide provides openGuide, LocalSchoolOSBell provides SchoolOSBellState(notificationCount.count,notificationCount.known,notificationCount.partial,notificationCenter::refresh)) {
    SchoolOSModuleDrawer(menuDestinations, selectedModule, ::selectMenuModule) {
    val coachShown = guide.active != null && !guideOpen
    Column(Modifier.fillMaxSize()) {
    if (coachShown) GuideCoachBar(guide, onHowTo = { guideSheet = guide.active }, onDone = { guide.active?.let(guideVm::confirm) },
        onCheck = guideVm::refresh, onClose = guideVm::stopCoach, onNext = goToGuideStep)
    Box(Modifier.weight(1f).then(if (coachShown) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier)) {
    key(activeBranchId, activeAssignmentId) {
    when (route) {
        AppRoute.Onboarding -> OnboardingRoute(guide, guideVm, onBack = { navigate(AppRoute.Home) }, onGo = goToGuideStep)
        AppRoute.Campuses -> com.empuci.schoolmgt.feature.branches.BranchRoute(onBack = ::navigateHome)
        AppRoute.GradeScales -> com.empuci.schoolmgt.feature.gradescales.GradeScaleRoute(onBack = ::navigateHome)
        AppRoute.Settings -> com.empuci.schoolmgt.feature.settings.SchoolSettingsRoute(onBack = ::navigateHome)
        AppRoute.Broadcast -> com.empuci.schoolmgt.feature.broadcast.presentation.AnnouncementBroadcastRoute(onBack = ::navigateHome)
        AppRoute.Reports -> com.empuci.schoolmgt.feature.reports.ReportsRoute(onBack = ::navigateHome)
        AppRoute.Library -> com.empuci.schoolmgt.feature.library.LibraryRoute(onBack = ::navigateHome)
        AppRoute.Legal -> com.empuci.schoolmgt.feature.legal.LegalRoute(onBack = ::navigateHome)
        is AppRoute.ParentPortal -> com.empuci.schoolmgt.feature.parentportal.presentation.ParentPortalRoute(onBack = ::navigateHome, initialChildId = route.childId, initialTab = route.tab)
        is AppRoute.ChildSchedule -> com.empuci.schoolmgt.feature.parentportal.presentation.ChildScheduleRoute(onBack = ::navigateHome, initialChildId = route.childId)
        is AppRoute.ChildAssignments -> com.empuci.schoolmgt.feature.parentportal.presentation.ChildAssignmentsRoute(onBack = ::navigateHome, initialChildId = route.childId)
        AppRoute.PublicScheduleSettings -> com.empuci.schoolmgt.feature.parentportal.presentation.PublicScheduleSettingsRoute(onBack = ::navigateHome)
        AppRoute.Assignments -> com.empuci.schoolmgt.feature.assignments.presentation.AssignmentsRoute(onBack = ::navigateHome)
        AppRoute.TimetableAuthoring -> com.empuci.schoolmgt.feature.timetables.presentation.TimetableAuthoringRoute(onBack = ::navigateHome)
        AppRoute.Forms -> com.empuci.schoolmgt.feature.forms.presentation.FormsRoute(onBack = ::navigateHome)
        AppRoute.CustomFields -> com.empuci.schoolmgt.feature.forms.presentation.FormsRoute(onBack = ::navigateHome, initialTab = 2)
        AppRoute.AssessmentScheduling -> com.empuci.schoolmgt.feature.assessmentscheduling.presentation.AssessmentSchedulingRoute(onBack = ::navigateHome)
        AppRoute.Files -> com.empuci.schoolmgt.feature.assets.AssetLibraryRoute(onBack = ::navigateHome)
        AppRoute.OrganizationOverview -> com.empuci.schoolmgt.feature.dashboard.presentation.OrganizationOverviewRoute(onBack = ::navigateHome)
        AppRoute.Gate -> com.empuci.schoolmgt.feature.gate.presentation.GateRoute(onBack = ::navigateHome)
        AppRoute.Careers -> com.empuci.schoolmgt.feature.careers.presentation.CareersRoute(onBack = ::navigateHome)
        AppRoute.StudentSafety -> com.empuci.schoolmgt.feature.studentsafety.presentation.StudentSafetyRoute(onBack = ::navigateHome)
        AppRoute.ChildSafety -> com.empuci.schoolmgt.feature.childsafety.presentation.ChildSafetyRoute(onBack = ::navigateHome)
        AppRoute.MyChildren -> com.empuci.schoolmgt.feature.parentportal.presentation.MyChildrenRoute(
            onBack = ::navigateHome,
            onOpenSchedule = { childId, tab ->
                when (tab) {
                    "Assignments" -> navigate(AppRoute.ChildAssignments(childId))
                    else -> navigate(AppRoute.ChildSchedule(childId))
                }
            },
            onOpenChildSafety = { navigate(AppRoute.ChildSafety) }
        )
        AppRoute.Security -> com.empuci.schoolmgt.feature.profile.presentation.SecurityRoute(onBack = ::navigateHome)
        AppRoute.TenantData -> com.empuci.schoolmgt.feature.profile.presentation.TenantDataRoute(onBack = ::navigateHome)
        AppRoute.Support -> com.empuci.schoolmgt.feature.support.SupportRoute(onBack = ::navigateHome)
        is AppRoute.Communication -> {
            val tab = runCatching {
                com.empuci.schoolmgt.feature.communication.CommTab.valueOf(route.tab)
            }.getOrDefault(com.empuci.schoolmgt.feature.communication.CommTab.ANNOUNCEMENTS)
            key(route.generation) {
                com.empuci.schoolmgt.feature.communication.CommunicationRoute(
                    onBack = ::navigateHome,
                    initialTab = tab
                )
            }
        }
        AppRoute.Calendar -> com.empuci.schoolmgt.feature.calendar.CalendarRoute(onBack = ::navigateHome)
        AppRoute.Finance -> FinanceRoute(onBack = ::navigateHome)
        AppRoute.PaymentSettings -> FinanceRoute(onBack = ::navigateHome, initialTab = "Settings")
        AppRoute.Subscription -> com.empuci.schoolmgt.feature.subscription.presentation.SubscriptionRoute(onBack = ::navigateHome)
        AppRoute.ReportCards -> com.empuci.schoolmgt.feature.reportcards.ReportCardsRoute(onBack = ::navigateHome)
        AppRoute.Assessment -> AssessmentRoute(onBack = ::navigateHome)
        AppRoute.Attendance -> AttendanceRoute(onBack = ::navigateHome)
        AppRoute.Parents -> ParentRoute(onBack = ::navigateHome)
        AppRoute.Staff -> StaffRoute(onBack = ::navigateHome)
        AppRoute.AcademicSetup -> AcademicSetupRoute(onBack = ::navigateHome)
        AppRoute.Academics -> AcademicRoute(onBack = ::navigateHome)
        AppRoute.AccessAdmin -> AccessAdminRoute(onBack = ::navigateHome, initialTab = 0)
        AppRoute.Roles -> AccessAdminRoute(onBack = ::navigateHome, initialTab = 3)
        AppRoute.Students -> StudentsRoute(onBack = ::navigateHome)
        else -> SchoolDashboard(
            tab = dashboardTab, onTabChange = { dashboardTab = it },
            session = session,
            activeBranchId = activeBranchId,
            activeAssignmentId = activeAssignmentId,
            onSelectBranch = manager::selectBranch,
            onLogout = ::logoutFromServer,
            loggingOut = loggingOut,
            isParentPortal = isParentPortal,
            onOpenStudents = { navigate(AppRoute.Students) },
            onOpenAccessAdmin = { navigate(AppRoute.AccessAdmin) },
            onOpenAcademics = { navigate(AppRoute.Academics) },
            onOpenAcademicSetup = { navigate(AppRoute.AcademicSetup) },
            onOpenStaff = { navigate(AppRoute.Staff) },
            onOpenParents = { navigate(AppRoute.Parents) },
            onOpenAttendance = { navigate(AppRoute.Attendance) },
            onOpenAssessments = { navigate(AppRoute.Assessment) },
            onOpenReportCards = { navigate(AppRoute.ReportCards) },
            onOpenBroadcast = { selectMenuModule("ANNOUNCEMENT_VIEW") },
            onOpenNews = { selectMenuModule("NEWS_MODULE") },
            onOpenMessages = { selectMenuModule("MESSAGES_MODULE") },
            onOpenNotifications = { selectMenuModule("NOTIFICATIONS_MODULE") },
            onOpenCampuses = { selectMenuModule("CAMPUSES_MODULE") },
            onOpenGradeScales = { selectMenuModule("GRADE_SCALES_MODULE") },
            onOpenSettings = { selectMenuModule("SETTINGS_MODULE") },
            onOpenSupport = { navigate(AppRoute.Support) },
            onOpenLegal = { navigate(AppRoute.Legal) },
            onOpenReports = { selectMenuModule("REPORTS_AUDIT_MODULE") },
            onOpenLibrary = { selectMenuModule("LIBRARY_MODULE") },
            onOpenCommunication = { selectMenuModule("COMMUNICATION_MODULE") },
            onOpenCalendar = { navigate(AppRoute.Calendar) },
            onOpenFinance = { navigate(AppRoute.Finance) },
            onOpenPaymentSettings = { navigate(AppRoute.PaymentSettings) },
            onOpenSubscription = { navigate(AppRoute.Subscription) },
            onOpenParentPortal = { navigate(AppRoute.ParentPortal()) },
            onOpenChildSchedule = { navigate(AppRoute.ChildSchedule()) },
            onOpenChildAssignments = { navigate(AppRoute.ChildAssignments()) },
            onOpenMyChildren = { navigate(AppRoute.MyChildren) },
            onOpenPublicScheduleSettings = { navigate(AppRoute.PublicScheduleSettings) },
            onOpenAssignments = { navigate(AppRoute.Assignments) },
            onOpenTimetableAuthoring = { navigate(AppRoute.TimetableAuthoring) },
            onOpenForms = { navigate(AppRoute.Forms) },
            onOpenCustomFields = { navigate(AppRoute.CustomFields) },
            onOpenAssessmentScheduling = { navigate(AppRoute.AssessmentScheduling) },
            onOpenFiles = { navigate(AppRoute.Files) },
            onOpenOrganizationOverview = { navigate(AppRoute.OrganizationOverview) },
            onOpenGate = { navigate(AppRoute.Gate) },
            onOpenCareers = { navigate(AppRoute.Careers) },
            onOpenStudentSafety = { navigate(AppRoute.StudentSafety) },
            onOpenChildSafety = { navigate(AppRoute.ChildSafety) },
            onOpenSecurity = { navigate(AppRoute.Security) },
            onOpenTenantData = { navigate(AppRoute.TenantData) }
        )
    }
    }
    }
    }
    }
    }

    if (guide.welcome && !guideOpen) GuideWelcomeDialog(onStart = { guideVm.dismissWelcome(); navigate(AppRoute.Onboarding) }, onLater = guideVm::dismissWelcome)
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
    activeAssignmentId: String? = null,
    onSelectBranch: (String?) -> Unit,
    onLogout: () -> Unit,
    loggingOut: Boolean,
    isParentPortal: Boolean,
    onOpenStudents: () -> Unit,
    onOpenAccessAdmin: () -> Unit,
    onOpenAcademics: () -> Unit,
    onOpenAcademicSetup: () -> Unit,
    onOpenStaff: () -> Unit,
    onOpenParents: () -> Unit,
    onOpenAttendance: () -> Unit,
    onOpenAssessments: () -> Unit,
    onOpenBroadcast: () -> Unit,
    onOpenNews: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenNotifications: () -> Unit,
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
    onOpenPaymentSettings: () -> Unit,
    onOpenSubscription: () -> Unit,
    onOpenParentPortal: () -> Unit,
    onOpenChildSchedule: () -> Unit,
    onOpenChildAssignments: () -> Unit,
    onOpenMyChildren: () -> Unit,
    onOpenPublicScheduleSettings: () -> Unit,
    onOpenAssignments: () -> Unit,
    onOpenTimetableAuthoring: () -> Unit,
    onOpenForms: () -> Unit,
    onOpenCustomFields: () -> Unit,
    onOpenAssessmentScheduling: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenOrganizationOverview: () -> Unit,
    onOpenGate: () -> Unit,
    onOpenCareers: () -> Unit,
    onOpenStudentSafety: () -> Unit,
    onOpenChildSafety: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenTenantData: () -> Unit,
    onOpenReportCards: () -> Unit
) {
    val branches = remember(session) { PermissionEvaluator.explicitBranches(session) }
    val permissions = remember(session, activeBranchId, activeAssignmentId) {
        PermissionEvaluator.visiblePermissionCodes(session, activeBranchId, activeAssignmentId)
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
            activeAssignmentId = activeAssignmentId,
                onSelectBranch = onSelectBranch,
                modules = modules,
                canViewTotals = "DASHBOARD_VIEW" in permissions,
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
                onOpenNews = onOpenNews,
                onOpenMessages = onOpenMessages,
                onOpenNotifications = onOpenNotifications,
                onOpenCampuses = onOpenCampuses,
                onOpenGradeScales = onOpenGradeScales,
                onOpenSettings = onOpenSettings,
                onOpenReports = onOpenReports,
                onOpenLibrary = onOpenLibrary,
                onOpenCommunication = onOpenCommunication,
                onOpenCalendar = onOpenCalendar,
                onOpenFinance = onOpenFinance,
                onOpenPaymentSettings = onOpenPaymentSettings,
                onOpenSubscription = onOpenSubscription,
                onOpenParentPortal = onOpenParentPortal,
                onOpenChildSchedule = onOpenChildSchedule,
                onOpenChildAssignments = onOpenChildAssignments,
                onOpenMyChildren = onOpenMyChildren,
                onOpenPublicScheduleSettings = onOpenPublicScheduleSettings,
                onOpenAssignments = onOpenAssignments,
                onOpenTimetableAuthoring = onOpenTimetableAuthoring,
                onOpenForms = onOpenForms,
                onOpenCustomFields = onOpenCustomFields,
                onOpenAssessmentScheduling = onOpenAssessmentScheduling,
                onOpenFiles = onOpenFiles,
                onOpenOrganizationOverview = onOpenOrganizationOverview,
                onOpenGate = onOpenGate,
                onOpenCareers = onOpenCareers,
                onOpenStudentSafety = onOpenStudentSafety,
                onOpenChildSafety = onOpenChildSafety,
                onOpenReportCards = onOpenReportCards,
                onOpenSchool = { onTabChange(3) },
                isParentPortal = isParentPortal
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
                onOpenLegal = onOpenLegal,
                onOpenSecurity = onOpenSecurity,
                onOpenTenantData = onOpenTenantData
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
    activeAssignmentId: String? = null,
    onSelectBranch: (String?) -> Unit,
    modules: List<ModuleEntry>,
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
    onOpenBroadcast: () -> Unit,
    onOpenNews: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenCampuses: () -> Unit,
    onOpenGradeScales: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenCommunication: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenPaymentSettings: () -> Unit,
    onOpenSubscription: () -> Unit,
    onOpenParentPortal: () -> Unit,
    onOpenChildSchedule: () -> Unit,
    onOpenChildAssignments: () -> Unit,
    onOpenMyChildren: () -> Unit,
    onOpenPublicScheduleSettings: () -> Unit,
    onOpenAssignments: () -> Unit,
    onOpenTimetableAuthoring: () -> Unit,
    onOpenForms: () -> Unit,
    onOpenCustomFields: () -> Unit,
    onOpenAssessmentScheduling: () -> Unit,
    onOpenFiles: () -> Unit,
    onOpenOrganizationOverview: () -> Unit,
    onOpenGate: () -> Unit,
    onOpenCareers: () -> Unit,
    onOpenStudentSafety: () -> Unit,
    onOpenChildSafety: () -> Unit,
    onOpenReportCards: () -> Unit,
    onOpenSchool: () -> Unit,
    isParentPortal: Boolean
) {
    if (isParentPortal) {
        ParentDashboardHome(
            modifier = modifier,
            firstName = firstName,
            onOpenChildren = onOpenMyChildren,
            onOpenChildSafety = onOpenChildSafety,
            onOpenChildSchedule = onOpenChildSchedule,
            onOpenChildAssignments = onOpenChildAssignments,
            onOpenReportCards = onOpenReportCards,
            onOpenAttendance = onOpenAttendance,
            onOpenBills = onOpenFinance,
            onOpenSessions = onOpenAcademics,
            onOpenMessages = onOpenMessages,
            onOpenNotifications = onOpenNotifications,
        )
        return
    }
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
        canViewTotals = canViewTotals,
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
                onOpenNews = onOpenNews,
                onOpenMessages = onOpenMessages,
                onOpenNotifications = onOpenNotifications,
                onOpenCampuses = onOpenCampuses,
                onOpenGradeScales = onOpenGradeScales,
                onOpenSettings = onOpenSettings,
                onOpenReports = onOpenReports,
                onOpenLibrary = onOpenLibrary,
                onOpenCommunication = onOpenCommunication,
                onOpenCalendar = onOpenCalendar,
                onOpenFinance = onOpenFinance,
                onOpenPaymentSettings = onOpenPaymentSettings,
                onOpenSubscription = onOpenSubscription,
                onOpenParentPortal = onOpenParentPortal,
                onOpenChildSchedule = onOpenChildSchedule,
                onOpenChildAssignments = onOpenChildAssignments,
        onOpenMyChildren = onOpenMyChildren,
                onOpenPublicScheduleSettings = onOpenPublicScheduleSettings,
                onOpenAssignments = onOpenAssignments,
                onOpenTimetableAuthoring = onOpenTimetableAuthoring,
                onOpenForms = onOpenForms,
                onOpenCustomFields = onOpenCustomFields,
                onOpenAssessmentScheduling = onOpenAssessmentScheduling,
                onOpenFiles = onOpenFiles,
                onOpenOrganizationOverview = onOpenOrganizationOverview,
                onOpenGate = onOpenGate,
                onOpenCareers = onOpenCareers,
                onOpenStudentSafety = onOpenStudentSafety,
                onOpenChildSafety = onOpenChildSafety,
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
    onLogout: () -> Unit, loggingOut: Boolean, onOpenSupport: () -> Unit = {}, onOpenLegal: () -> Unit = {}, onOpenSecurity: () -> Unit = {}, onOpenTenantData: () -> Unit = {}) {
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
                SchoolOSListRow("Security", "Change password and two-factor authentication", icon = Icons.Default.Security, onClick = onOpenSecurity)
                SchoolOSListRow("Data & privacy", "Exports, reCAPTCHA and deletion requests", icon = Icons.Default.Lock, onClick = onOpenTenantData)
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
