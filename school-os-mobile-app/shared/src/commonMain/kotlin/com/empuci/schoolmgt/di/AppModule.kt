
package com.empuci.schoolmgt.di

import com.empuci.schoolmgt.feature.assessment.data.AssessmentApi
import com.empuci.schoolmgt.feature.assessment.domain.AssessmentRepository
import com.empuci.schoolmgt.feature.assessment.domain.AssessmentRepositoryImpl
import com.empuci.schoolmgt.feature.assessment.presentation.AssessmentViewModel
import com.empuci.schoolmgt.feature.attendance.data.AttendanceSyncCoordinator
import com.empuci.schoolmgt.feature.attendance.data.AttendanceApi
import com.empuci.schoolmgt.feature.attendance.domain.AttendanceRepository
import com.empuci.schoolmgt.feature.attendance.domain.AttendanceRepositoryImpl
import com.empuci.schoolmgt.feature.attendance.presentation.AttendanceViewModel
import com.empuci.schoolmgt.feature.parents.data.ParentApi
import com.empuci.schoolmgt.feature.parents.domain.ParentRepository
import com.empuci.schoolmgt.feature.parents.domain.ParentRepositoryImpl
import com.empuci.schoolmgt.feature.parents.presentation.ParentViewModel
import com.empuci.schoolmgt.feature.staff.data.StaffApi
import com.empuci.schoolmgt.feature.staff.domain.StaffRepository
import com.empuci.schoolmgt.feature.staff.domain.StaffRepositoryImpl
import com.empuci.schoolmgt.feature.staff.presentation.StaffViewModel
import com.empuci.schoolmgt.feature.academicsetup.data.AcademicSetupApi
import com.empuci.schoolmgt.feature.academicsetup.domain.AcademicSetupRepository
import com.empuci.schoolmgt.feature.academicsetup.domain.AcademicSetupRepositoryImpl
import com.empuci.schoolmgt.feature.academicsetup.presentation.AcademicSetupViewModel
import com.empuci.schoolmgt.feature.academics.data.AcademicApi
import com.empuci.schoolmgt.feature.academics.domain.AcademicRepository
import com.empuci.schoolmgt.feature.academics.domain.AcademicRepositoryImpl
import com.empuci.schoolmgt.feature.academics.presentation.AcademicViewModel
import com.empuci.schoolmgt.core.network.createHttpClient
import com.empuci.schoolmgt.core.security.SessionManager
import com.empuci.schoolmgt.feature.auth.data.AuthApi
import com.empuci.schoolmgt.feature.auth.data.AuthRepositoryImpl
import com.empuci.schoolmgt.feature.auth.domain.AuthRepository
import com.empuci.schoolmgt.feature.auth.presentation.LoginViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import com.empuci.schoolmgt.core.network.AuthenticatedSchoolApiClient

import com.empuci.schoolmgt.feature.students.data.StudentApi
import com.empuci.schoolmgt.feature.students.data.StudentRepositoryImpl
import com.empuci.schoolmgt.feature.students.domain.StudentRepository
import com.empuci.schoolmgt.feature.students.presentation.StudentsViewModel

import com.empuci.schoolmgt.feature.access.data.AccessApi
import com.empuci.schoolmgt.feature.access.data.AccessRepositoryImpl
import com.empuci.schoolmgt.feature.access.domain.AccessRepository
import com.empuci.schoolmgt.feature.access.presentation.AccessAdminViewModel

val appModule = module {
    single<com.empuci.schoolmgt.feature.settings.SettingsRepository> { com.empuci.schoolmgt.feature.settings.SettingsApi(get()) }
    single { com.empuci.schoolmgt.feature.settings.SchoolSettingsStore(get(),get()) }
    viewModel { com.empuci.schoolmgt.feature.settings.SchoolSettingsViewModel(get()) }

    single { com.empuci.schoolmgt.feature.parentportal.data.ParentPortalApi(get()) }
    single<com.empuci.schoolmgt.feature.parentportal.domain.ParentPortalRepository> {
        com.empuci.schoolmgt.feature.parentportal.domain.ParentPortalRepositoryImpl(get())
    }
    viewModel { com.empuci.schoolmgt.feature.parentportal.presentation.ParentPortalViewModel(get(), get(), get()) }
    viewModel { com.empuci.schoolmgt.feature.parentportal.presentation.MyChildrenViewModel(get(), get()) }

    single { com.empuci.schoolmgt.feature.assignments.data.AssignmentApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.assignments.presentation.AssignmentsViewModel(get(), get(), get(), get(), get()) }

    single { com.empuci.schoolmgt.feature.timetables.data.TimetableApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.timetables.presentation.TimetableAuthoringViewModel(get(), get(), get(), get()) }

    single { com.empuci.schoolmgt.feature.forms.data.FormApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.forms.presentation.FormsViewModel(get(), get()) }

    single { com.empuci.schoolmgt.feature.assessmentscheduling.data.AssessmentSchedulingApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.assessmentscheduling.presentation.AssessmentSchedulingViewModel(get(), get(), get(), get()) }

    single { com.empuci.schoolmgt.feature.finance.data.FinanceApi(get()) }
    single<com.empuci.schoolmgt.feature.finance.domain.FinanceRepository> { com.empuci.schoolmgt.feature.finance.domain.FinanceRepositoryImpl(get()) }
    viewModel { com.empuci.schoolmgt.feature.finance.presentation.FinanceViewModel(get(), get()) }

    single { com.empuci.schoolmgt.feature.subscription.data.SubscriptionApi(get()) }
    single<com.empuci.schoolmgt.feature.subscription.domain.SubscriptionRepository> {
        com.empuci.schoolmgt.feature.subscription.domain.SubscriptionRepositoryImpl(get())
    }
    viewModel { com.empuci.schoolmgt.feature.subscription.presentation.SubscriptionViewModel(get()) }
    single { AssessmentApi(client = get()) }
    single<AssessmentRepository> { AssessmentRepositoryImpl(api = get()) }
    viewModel { AssessmentViewModel(repository = get(), sessionManager = get()) }
    single { AttendanceApi(client = get()) }
    single<AttendanceRepository> { AttendanceRepositoryImpl(api = get()) }
    single { AttendanceSyncCoordinator(api = get(), sessionManager = get()) }
    viewModel { AttendanceViewModel(repository = get(), sessionManager = get(), coordinator = get()) }
    single { ParentApi(client = get()) }
    single<ParentRepository> { ParentRepositoryImpl(api = get()) }
    viewModel { ParentViewModel(repository = get(), sessionManager = get()) }
    single { StaffApi(client = get()) }
    single<StaffRepository> { StaffRepositoryImpl(api = get()) }
    viewModel { StaffViewModel(repository = get(), sessionManager = get()) }
    single { AcademicSetupApi(client = get()) }
    single<AcademicSetupRepository> { AcademicSetupRepositoryImpl(api = get()) }
    viewModel { AcademicSetupViewModel(repository = get(), sessionManager = get()) }
    single { AcademicApi(client = get()) }
    single<AcademicRepository> { AcademicRepositoryImpl(api = get()) }
    viewModel { AcademicViewModel(repository = get(), sessionManager = get()) }

    single {
        createHttpClient()
    }

    single {
        AuthApi(client = get())
    }
    single { com.empuci.schoolmgt.feature.auth.data.PublicAuthApi(get()) }
    single { com.empuci.schoolmgt.feature.auth.data.PublicAuthRepository(get()) }
    single { com.empuci.schoolmgt.feature.auth.data.SchoolDiscoveryApi(get()) }

    single {
        SessionManager(
            sessionStore = get(),
            authApi = get()
        )
    }

    single<AuthRepository> {
        AuthRepositoryImpl(
            api = get(),
            sessionManager = get()
        )
    }

    viewModel {
        LoginViewModel(
            publicAuth = get(),
            authRepository = get(),
            discoveryApi = get(),
        )
    }

    single {
        AuthenticatedSchoolApiClient(
            client = get(),
            sessionManager = get()
        )
    }

    single {
        StudentApi(schoolApi = get())
    }

    single<StudentRepository> {
        StudentRepositoryImpl(api = get())
    }

    viewModel {
        StudentsViewModel(
            settingsStore = get(),
            repository = get(),
            sessionManager = get(),
            gateApi = get()
        )
    }

    single<com.empuci.schoolmgt.feature.calendar.CalendarRepository> { com.empuci.schoolmgt.feature.calendar.CalendarApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.calendar.CalendarViewModel(get(), get()) }

    single<com.empuci.schoolmgt.feature.communication.CommunicationRepository> { com.empuci.schoolmgt.feature.communication.CommunicationApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.communication.CommunicationViewModel(get(), get(), get()) }

    single { com.empuci.schoolmgt.feature.communication.NotificationCenter(get(), get()) }

    // Phase 2: notification management, delivery settings and test email.
    single<com.empuci.schoolmgt.feature.notifyadmin.NotifyAdminRepository> { com.empuci.schoolmgt.feature.notifyadmin.NotifyAdminApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.notifyadmin.NotifyAdminViewModel(get(), get(), get()) }

    // First-time setup guide.
    single { com.empuci.schoolmgt.feature.onboarding.OnboardingProbe(get()) }
    single { com.empuci.schoolmgt.feature.onboarding.OnboardingStore() }
    viewModel { com.empuci.schoolmgt.feature.onboarding.OnboardingViewModel(get(), get(), get(), get()) }

    // Phase 7: legal documents, acceptances and privacy requests.
    single<com.empuci.schoolmgt.feature.legal.LegalRepository> { com.empuci.schoolmgt.feature.legal.LegalApi(get()) }
    single { com.empuci.schoolmgt.feature.legal.PublicLegalApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.legal.LegalViewModel(get(), get(), get()) }
    viewModel { com.empuci.schoolmgt.feature.legal.LegalGateViewModel(get(), get()) }

    // Phase 6: files library and school logo.
    single<com.empuci.schoolmgt.feature.assets.AssetRepository> { com.empuci.schoolmgt.feature.assets.AssetApi(get()) }
    single { com.empuci.schoolmgt.feature.assets.PublicBrandingApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.assets.AssetViewModel(get(), get()) }

    // Phase 5: support tickets.
    single<com.empuci.schoolmgt.feature.support.SupportRepository> { com.empuci.schoolmgt.feature.support.SupportApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.support.SupportViewModel(get(), get()) }

    // Phase 4.7: school-scoped reports and audit; server authorization is authoritative.
    single<com.empuci.schoolmgt.feature.broadcast.data.AnnouncementBroadcastRepository> { com.empuci.schoolmgt.feature.broadcast.data.AnnouncementBroadcastApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.broadcast.presentation.TemplateVariablesViewModel(get(), get()) }
    viewModel { com.empuci.schoolmgt.feature.broadcast.presentation.AnnouncementBroadcastViewModel(get(), get(), get()) }
    single<com.empuci.schoolmgt.feature.reports.ReportsRepository> { com.empuci.schoolmgt.feature.reports.ReportsApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.reports.ReportsViewModel(get(), get()) }

    single<com.empuci.schoolmgt.feature.library.LibraryRepository> { com.empuci.schoolmgt.feature.library.LibraryApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.library.LibraryViewModel(get(), get()) }

    // Phase 3.4 ÃƒÂ¢Ã¢â€šÂ¬Ã¢â‚¬Â User Management & Access Administration

    single {
        AccessApi(client = get())
    }

    single<AccessRepository> {
        AccessRepositoryImpl(api = get())
    }

    viewModel {
        AccessAdminViewModel(repository = get())
    }
    single { com.empuci.schoolmgt.feature.gradescales.GradeScaleApi(get()) }
    single { com.empuci.schoolmgt.feature.gradescales.GradeScaleRepository(get()) }
    viewModel { com.empuci.schoolmgt.feature.gradescales.GradeScaleViewModel(get(), get()) }
    single { com.empuci.schoolmgt.feature.broadcast.data.BroadcastHistoryApi(get()) }
    single { com.empuci.schoolmgt.feature.broadcast.data.BroadcastHistoryRepository(get()) }
    viewModel { com.empuci.schoolmgt.feature.broadcast.presentation.BroadcastHistoryViewModel(get(), get()) }
    single { com.empuci.schoolmgt.feature.branches.BranchApi(get()) }
    single { com.empuci.schoolmgt.feature.branches.BranchRepository(get()) }
    viewModel { com.empuci.schoolmgt.feature.branches.BranchViewModel(get(), get()) }
    single { com.empuci.schoolmgt.feature.dashboard.presentation.DashboardSummaryApi(get()) }
    single { com.empuci.schoolmgt.feature.dashboard.presentation.DashboardSummaryRepository(get()) }
    viewModel { com.empuci.schoolmgt.feature.dashboard.presentation.DashboardSummaryViewModel(get(), get()) }

    single { com.empuci.schoolmgt.feature.dashboard.presentation.OrganizationOverviewApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.dashboard.presentation.OrganizationOverviewViewModel(get()) }

    single { com.empuci.schoolmgt.feature.profile.data.SecurityApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.profile.presentation.SecurityViewModel(get()) }

    single { com.empuci.schoolmgt.feature.profile.data.TenantDataApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.profile.presentation.TenantDataViewModel(get()) }

    // Phase 5: gate, student safety and pickup credentials.
    single { com.empuci.schoolmgt.feature.gate.data.GateApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.gate.presentation.GateViewModel(get(), get(), get(), get()) }
viewModel { com.empuci.schoolmgt.feature.studentsafety.presentation.StudentSafetyViewModel(get(), get()) }
    single { com.empuci.schoolmgt.feature.childsafety.data.ChildSafetyApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.childsafety.presentation.ChildSafetyViewModel(get(), get()) }
    single { com.empuci.schoolmgt.feature.careers.data.CareersApi(get()) }
    viewModel { com.empuci.schoolmgt.feature.careers.presentation.CareersViewModel(get(), get()) }
    viewModel { com.empuci.schoolmgt.feature.dashboard.presentation.ParentDashboardViewModel(get()) }
}
