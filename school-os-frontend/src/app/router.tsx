import { createRootRoute, createRoute, createRouter, Navigate, Outlet, notFound } from '@tanstack/react-router'
import type { ComponentType } from 'react'
import { api } from '@/lib/api/client'
import { ApiError } from '@/lib/api/errors'
import { ALL_ITEMS } from './navigation'
import { WorkspaceProvider } from './workspace'
import { AppShell } from '@/components/layout/app-shell'
import { NotFoundPage } from '@/components/layout/forbidden'
import { AuthGate } from '@/features/auth/auth-gate'
import { BrandProvider } from '@/features/settings/brand-context'
import { PlatformThemeProvider } from '@/features/settings/platform-theme-provider'
import { PreloaderProvider } from '@/features/settings/preloader-context'
import { LoginPage } from '@/features/auth/login-page'
import { DiscoveryLoginPage } from '@/features/auth/discovery-login-page'
import { SchoolPicker } from '@/features/auth/school-picker'
import { buildPublicSiteRoute } from '@/public-site/app/routes'
import { CareersLoginPage } from '@/features/careers/auth/careers-login-page'
import { CareersRegisterPage } from '@/features/careers/auth/careers-register-page'
import { CareersVerifyEmailPage } from '@/features/careers/auth/careers-verify-email-page'
import { CareersForgotPasswordPage } from '@/features/careers/auth/careers-forgot-password-page'
import { CareersResetPasswordPage } from '@/features/careers/auth/careers-reset-password-page'
import { CareersVacanciesPage } from '@/features/careers/careers-vacancies-page'
import { CareersVacancyDetailPage } from '@/features/careers/careers-vacancy-detail-page'
import { CareersMyApplicationsPage } from '@/features/careers/careers-my-applications-page'
import { CareersProfilePage } from '@/features/careers/careers-profile-page'
import { RecruitmentVacanciesPage } from '@/features/careers/recruitment/recruitment-vacancies-page'
import { RecruitmentApplicationsPage } from '@/features/careers/recruitment/recruitment-applications-page'
import { RecruitmentInterviewsPage } from '@/features/careers/recruitment/recruitment-interviews-page'
import { RecruitmentEvaluationTemplatesPage } from '@/features/careers/recruitment/recruitment-evaluation-templates-page'
import { RecruitmentOnboardingPage } from '@/features/careers/recruitment/recruitment-onboarding-page'
import { RecruitmentOnboardingDetailPage } from '@/features/careers/recruitment/recruitment-onboarding-detail-page'
import { RecruitmentOnboardingTemplatesPage } from '@/features/careers/recruitment/recruitment-onboarding-templates-page'
import { RegisterPage } from '@/features/auth/register-page'
import { ImpersonatePage } from '@/features/auth/impersonate-page'
import { ForgotPasswordPage, ResetPasswordPage } from '@/features/auth/recovery-pages'
import { DashboardPage } from '@/features/dashboard/dashboard-page'
import { OrganizationDashboardPage } from '@/features/dashboard/organization-dashboard-page'
import { PlannedPage, RouteGuard } from '@/features/planned-page'
import { AttendancePage } from '@/features/attendance/attendance-page'
import { GatePage } from '@/features/gate/gate-page'
import { StudentSafetyPage } from '@/features/gate/student-safety-page'
import { GradingPage } from '@/features/grading/grading-page'
import { FeesPage } from '@/features/finance/fees-page'
import { BillsPage } from '@/features/finance/bills-page'
import { PaymentsPage } from '@/features/finance/payments-page'
import { FinancialReportsPage } from '@/features/finance/reports-page'
import { NewsPage } from '@/features/communication/news-page'
import { BroadcastsPage } from '@/features/communication/broadcasts-page'
import { MessagesPage } from '@/features/communication/messages-page'
import { NotificationsPage } from '@/features/notifications/notifications-page'
import { StudentsPage } from '@/features/students/students-page'
import { StudentDetailPage } from '@/features/students/student-detail-page'
import { ReportCardsPage } from '@/features/report-cards/report-cards-page'
import { ReportCardDesignerPage } from '@/features/report-cards/designer/report-card-designer-page'
import { OrganizationPage } from '@/features/settings/organization-page'
import { PaymentSettingsPage } from '@/features/settings/payment-settings-page'
import { BranchesPage } from '@/features/settings/branches-page'
import { SecurityPage } from '@/features/settings/security-page'
import { ProfilePage } from '@/features/settings/profile-page'
import { UsersPage } from '@/features/access/users-page'
import { UserDetailPage } from '@/features/access/user-detail-page'
import { RolesPage } from '@/features/access/roles-page'
import { StaffPage } from '@/features/staff/staff-page'
import { ParentsPage } from '@/features/parents/parents-page'
import { SessionsPage } from '@/features/academics/sessions-page'
import { ClassesPage } from '@/features/academics/classes-page'
import { SubjectsPage } from '@/features/academics/subjects-page'
import { SchemeOfWorkPage } from '@/features/academics/curriculum/scheme-of-work-page'
import { CalendarPage } from '@/features/academics/calendar-page'
import { TimetablesPage } from '@/features/academics/scheduling/timetables-page'
import { TimetableDetailPage } from '@/features/academics/scheduling/timetable-detail-page'
import { TimetablePeriodsPage } from '@/features/academics/scheduling/timetable-periods-page'
import { VenuesPage } from '@/features/academics/scheduling/venues-page'
import { AssessmentsPage } from '@/features/academics/scheduling/assessments-page'
import { AssessmentDetailPage } from '@/features/academics/scheduling/assessment-detail-page'
import { AssessmentCalendarPage } from '@/features/academics/scheduling/assessment-calendar-page'
import { AssessmentDevicesPage } from '@/features/academics/scheduling/assessment-devices-page'
import { AssessmentOperationsPage } from '@/features/academics/scheduling/assessment-operations-page'
import { AssessmentDeviceKioskPage } from '@/features/academics/scheduling/assessment-device-kiosk-page'
import { QuestionBankPage } from '@/features/academics/question-bank/question-bank-page'
import { SchedulePublicSettingsPage } from '@/features/academics/scheduling/schedule-public-settings-page'
import { MySchedulePage } from '@/features/academics/scheduling/my-schedule-page'
import { ChildSchedulePage } from '@/features/academics/scheduling/children-schedule-page'
import { AssignmentsPage } from '@/features/assignments/assignments-page'
import { AssignmentDetailPage } from '@/features/assignments/assignment-detail-page'
import { ChildAssignmentsPage } from '@/features/assignments/child-assignments-page'
import { MyChildrenPage } from '@/features/parents/my-children-page'
import { ChildCurriculumPage } from '@/features/parents/child-curriculum-page'
import { ChildSafetyPage } from '@/features/parents/child-safety-page'
import { PublicAssessmentsPage, PublicTimetablePage } from '@/features/academics/scheduling/public-schedule-pages'
import { PublicFormFillPage } from '@/features/forms/public-form-fill-page'
import { LegalPage } from '@/features/legal/legal-page'
import { SupportPage } from '@/features/support/support-page'
import { SubscriptionPage } from '@/features/subscription/subscription-page'
import { PaymentCallbackPage } from '@/features/subscription/payment-callback-page'
import { LibraryPage } from '@/features/library/library-page'
import { HostelPage } from '@/features/hostel/hostel-page'
import { TransportPage } from '@/features/transport/transport-page'
import { ChildBoardingTransportPage } from '@/features/parent/child-boarding-transport-page'
import { ReportsPage } from '@/features/reports/reports-page'
import { AuditPage } from '@/features/audit/audit-page'
import { FilesPage } from '@/features/files/files-page'
import { TicketDetailPage } from '@/features/support/ticket-detail-page'
import { LegalGate } from '@/features/legal/legal-gate'
import { PoliciesPage, PolicyPage, PrivacyRequestPage } from '@/features/legal/public-pages'
import { FormsPage } from '@/features/forms/forms-page'
import { FormBuilderPage } from '@/features/forms/form-builder-page'
import { FormFillPage } from '@/features/forms/form-fill-page'
import { SubmissionsPage } from '@/features/forms/submissions-page'
import { CustomFieldsSettingsPage } from '@/features/forms/custom-fields-settings-page'
import type { Rule } from '@/lib/permissions/use-permissions'
import type { PermissionCode } from '@/lib/permissions/codes'
import { scope } from '@/lib/tenant/scope'
import { useAuth } from '@/stores/auth'
import { Toaster } from '@/components/ui/toaster'

const root = createRootRoute({ component: () => (<><PlatformThemeProvider><PreloaderProvider><Outlet /></PreloaderProvider></PlatformThemeProvider><Toaster /></>), notFoundComponent: NotFoundPage })

// Email-first school discovery (tenantless). School-specific /:schoolSlug/login remains supported.
const discoveryLoginRoute = createRoute({ getParentRoute: () => root, path: 'login', component: DiscoveryLoginPage })
const schoolFinderRoute = createRoute({ getParentRoute: () => root, path: 'school-finder', component: SchoolPicker })

// Careers candidate auth (tenantless, separate from school auth). `/careers` landing is owned by public-site routes.
const careersLoginRoute = createRoute({ getParentRoute: () => root, path: 'careers/login', component: CareersLoginPage })
const careersRegisterRoute = createRoute({ getParentRoute: () => root, path: 'careers/register', component: CareersRegisterPage })
const careersVerifyEmailRoute = createRoute({
  getParentRoute: () => root,
  path: 'careers/verify-email',
  validateSearch: (s: Record<string, unknown>) => ({ token: typeof s.token === 'string' ? s.token : undefined }),
  component: function CareersVerifyEmail() { const { token } = careersVerifyEmailRoute.useSearch(); return <CareersVerifyEmailPage token={token} /> },
})
const careersForgotPasswordRoute = createRoute({ getParentRoute: () => root, path: 'careers/forgot-password', component: CareersForgotPasswordPage })
const careersResetPasswordRoute = createRoute({
  getParentRoute: () => root,
  path: 'careers/reset-password',
  validateSearch: (s: Record<string, unknown>) => ({ token: typeof s.token === 'string' ? s.token : undefined }),
  component: function CareersResetPassword() { const { token } = careersResetPasswordRoute.useSearch(); return <CareersResetPasswordPage token={token} /> },
})
const careersVacanciesRoute = createRoute({ getParentRoute: () => root, path: 'careers/vacancies', component: CareersVacanciesPage })
const careersVacancyDetailRoute = createRoute({ getParentRoute: () => root, path: 'careers/vacancies/$vacancyId', component: function CV() { return <CareersVacancyDetailPage vacancyId={careersVacancyDetailRoute.useParams().vacancyId} /> } })
const careersMyApplicationsRoute = createRoute({ getParentRoute: () => root, path: 'careers/me/applications', component: CareersMyApplicationsPage })
const careersProfileRoute = createRoute({ getParentRoute: () => root, path: 'careers/me/profile', component: CareersProfilePage })

/** The school in the address is applied synchronously, before any child can send a request. */
const schoolRoute = createRoute({
  getParentRoute: () => root,
  path: '$schoolSlug',
  beforeLoad: async ({ params }) => {
    // Validate school existence via dedicated public resolve endpoint
    try {
      await api.get('/public/schools/resolve', { params: { schoolSlug: params.schoolSlug }, timeout: 10_000 })
    } catch (e) {
      if (e instanceof ApiError && (e.status === 400 || e.status === 404)) {
        throw notFound()
      }
      if (e instanceof ApiError && (e.status === 401 || e.status === 403)) {
        throw new Error('Unable to verify school. Please try again.')
      }
      // Network/timeout/5xx: do not treat as missing school
      throw new Error('Unable to verify school right now. Please check your connection and try again.')
    }
    scope.setSlug(params.schoolSlug)
    useAuth.getState().switchTenant(params.schoolSlug)
  },
  component: Outlet,
})

// TanStack Router JSON-parses search values, so `?verified=1` arrives as the number 1.
// Normalise these flags back to text; otherwise the confirmation banner is silently dropped.
const searchText = (value: unknown) => value == null ? undefined : String(value)

const loginRoute = createRoute({
  getParentRoute: () => schoolRoute,
  path: 'login',
  validateSearch: (s: Record<string, unknown>) => ({
    redirect: searchText(s.redirect),
    verified: searchText(s.verified),
    verify: searchText(s.verify),
  }),
  component: function Login() { return <LoginPage slug={schoolRoute.useParams().schoolSlug} /> },
})
const forgotRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'forgot-password', component: function Forgot() { return <ForgotPasswordPage slug={schoolRoute.useParams().schoolSlug} /> } })
const resetRoute = createRoute({
  getParentRoute: () => schoolRoute,
  path: 'reset-password',
  validateSearch: (s: Record<string, unknown>) => ({ token: typeof s.token === 'string' ? s.token : undefined }),
  component: function Reset() { return <ResetPasswordPage slug={schoolRoute.useParams().schoolSlug} /> },
})
// Registering a school happens before the school exists, so it lives outside any school address.
const registerRoute = createRoute({ getParentRoute: () => root, path: 'register', component: RegisterPage })
const impersonateRoute = createRoute({ getParentRoute: () => root, path: 'impersonate', component: ImpersonatePage })

// Public pages: anyone can read the terms and send a data request, signed in or not.
const policiesRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'policies', component: function P() { return <PoliciesPage slug={schoolRoute.useParams().schoolSlug} /> } })
const policyRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'policies/$docKey', component: function P() { return <PolicyPage slug={schoolRoute.useParams().schoolSlug} docKey={policyRoute.useParams().docKey} /> } })
const privacyRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'privacy-request', component: function P() { return <PrivacyRequestPage slug={schoolRoute.useParams().schoolSlug} /> } })
// Published schedules are readable without signing in; the backend enforces the branch's public flags.
const publicTimetableRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'public/timetable', validateSearch: (s: Record<string, unknown>) => ({ branchId: typeof s.branchId === 'string' ? s.branchId : undefined, sessionId: typeof s.sessionId === 'string' ? s.sessionId : undefined, termId: typeof s.termId === 'string' ? s.termId : undefined }), component: function P() { const search = publicTimetableRoute.useSearch(); return <PublicTimetablePage slug={schoolRoute.useParams().schoolSlug} branchId={search.branchId} sessionId={search.sessionId} termId={search.termId} /> } })
const publicAssessmentsRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'public/assessments', validateSearch: (s: Record<string, unknown>) => ({ branchId: typeof s.branchId === 'string' ? s.branchId : undefined, sessionId: typeof s.sessionId === 'string' ? s.sessionId : undefined, termId: typeof s.termId === 'string' ? s.termId : undefined, assessmentId: typeof s.assessmentId === 'string' ? s.assessmentId : undefined }), component: function P() { const search = publicAssessmentsRoute.useSearch(); return <PublicAssessmentsPage slug={schoolRoute.useParams().schoolSlug} branchId={search.branchId} sessionId={search.sessionId} termId={search.termId} assessmentId={search.assessmentId} /> } })
const assessmentDeviceKioskRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'assessment-kiosk', component: AssessmentDeviceKioskPage })
const publicFormRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'public/forms/$formId', validateSearch: (s: Record<string, unknown>) => ({ branchId: typeof s.branchId === 'string' ? s.branchId : undefined }), component: function P() { return <PublicFormFillPage /> } })
// The same pages without a school, for the registration screen.
const rootPoliciesRoute = createRoute({ getParentRoute: () => root, path: 'policies', component: () => <PoliciesPage /> })
const rootPolicyRoute = createRoute({ getParentRoute: () => root, path: 'policies/$docKey', component: function P() { return <PolicyPage docKey={rootPolicyRoute.useParams().docKey} /> } })
const rootPrivacyRoute = createRoute({ getParentRoute: () => root, path: 'privacy-request', component: () => <PrivacyRequestPage /> })
const notFoundRoute = createRoute({ getParentRoute: () => root, path: '404', component: NotFoundPage })
const notFoundLoginRedirect = createRoute({ getParentRoute: () => root, path: '404/login', component: () => <Navigate to="/404" replace /> })
const notFoundAnyRedirect = createRoute({ getParentRoute: () => root, path: '404/$', component: () => <Navigate to="/404" replace /> })

const appRoute = createRoute({
  getParentRoute: () => schoolRoute,
  id: 'app',
  notFoundComponent: NotFoundPage,
  component: () => (
    <AuthGate>
      <WorkspaceProvider>
        <BrandProvider>
          <AppShell />
          <LegalGate />
        </BrandProvider>
      </WorkspaceProvider>
    </AuthGate>
  ),
})
const dashboardRoute = createRoute({ getParentRoute: () => appRoute, path: '/', component: DashboardPage })
const subscriptionCallbackRoute = createRoute({ getParentRoute: () => appRoute, path: 'subscription/callback', component: PaymentCallbackPage })

// Screens that are built. Everything else in the navigation opens a labelled placeholder until its phase lands.
const BUILT: Record<string, ComponentType> = {
  '/organization-overview': OrganizationDashboardPage,
  '/students': StudentsPage, '/parents': ParentsPage, '/staff': StaffPage,
  '/academics/sessions': SessionsPage, '/academics/classes': ClassesPage, '/academics/subjects': SubjectsPage, '/calendar': CalendarPage,
  '/academics/scheme-of-work': SchemeOfWorkPage,
  '/academics/timetables': TimetablesPage, '/academics/timetable-periods': TimetablePeriodsPage, '/academics/venues': VenuesPage,
  '/academics/assessments': AssessmentsPage, '/academics/assessment-calendar': AssessmentCalendarPage,
  '/academics/assessment-devices': AssessmentDevicesPage,
  '/academics/assessment-operations': AssessmentOperationsPage,
  '/academics/question-bank': QuestionBankPage,
  '/academics/schedule-public-settings': SchedulePublicSettingsPage,
  '/my-schedule': MySchedulePage, '/children': MyChildrenPage, '/child-curriculum': ChildCurriculumPage, '/child-safety': ChildSafetyPage, '/child-schedule': ChildSchedulePage,
  '/assignments': AssignmentsPage, '/child-assignments': ChildAssignmentsPage, '/child-boarding-transport': ChildBoardingTransportPage,
  '/report-cards': ReportCardsPage, '/report-card-designer': ReportCardDesignerPage, '/attendance': AttendancePage, '/gate': GatePage, '/student-safety': StudentSafetyPage, '/grading': GradingPage,
  '/finance/fees': FeesPage, '/finance/bills': BillsPage, '/finance/payments': PaymentsPage, '/finance/reports': FinancialReportsPage,
  '/communication/news': NewsPage, '/communication/broadcasts': BroadcastsPage, '/communication/messages': MessagesPage, '/forms': FormsPage, '/admin/custom-fields': CustomFieldsSettingsPage, '/notifications': NotificationsPage,

  '/careers/recruitment/vacancies': RecruitmentVacanciesPage, '/careers/recruitment/applications': RecruitmentApplicationsPage, '/careers/recruitment/interviews': RecruitmentInterviewsPage, '/careers/recruitment/evaluation-templates': RecruitmentEvaluationTemplatesPage, '/careers/recruitment/onboarding': RecruitmentOnboardingPage, '/careers/recruitment/onboarding-templates': RecruitmentOnboardingTemplatesPage,
  '/admin/users': UsersPage, '/admin/roles': RolesPage, '/admin/branches': BranchesPage, '/admin/organization': OrganizationPage, '/admin/payment-settings': PaymentSettingsPage, '/legal': LegalPage, '/support': SupportPage, '/library': LibraryPage, '/hostel': HostelPage, '/transport': TransportPage, '/reports': ReportsPage, '/audit': AuditPage, '/files': FilesPage,
  '/account/profile': ProfilePage,
  '/account/security': SecurityPage,
  '/subscription': SubscriptionPage,
}


const itemRoutes = ALL_ITEMS.filter((i) => i.path !== '').map((item) => {
  const Page = BUILT[item.path]
  return createRoute({
    getParentRoute: () => appRoute,
    path: item.path.slice(1),
    component: () => (Page ? <RouteGuard item={item}><Page /></RouteGuard> : <PlannedPage item={item} />),
  })
})
const studentsItem = ALL_ITEMS.find((i) => i.path === '/students')!
const studentDetailRoute = createRoute({
  getParentRoute: () => appRoute,
  path: 'students/$studentId',
  component: () => <RouteGuard item={studentsItem}><StudentDetailPage /></RouteGuard>,
})

const timetablesItem = ALL_ITEMS.find((i) => i.path === '/academics/timetables')!
const timetableDetailRoute = createRoute({
  getParentRoute: () => appRoute,
  path: 'academics/timetables/$timetableId',
  component: () => <RouteGuard item={timetablesItem}><TimetableDetailPage /></RouteGuard>,
})

const assessmentsItem = ALL_ITEMS.find((i) => i.path === '/academics/assessments')!
const assessmentDetailRoute = createRoute({
  getParentRoute: () => appRoute,
  path: 'academics/assessments/$assessmentId',
  component: () => <RouteGuard item={assessmentsItem}><AssessmentDetailPage /></RouteGuard>,
})

const assignmentsItem = ALL_ITEMS.find((i) => i.path === '/assignments')!
const assignmentDetailRoute = createRoute({
  getParentRoute: () => appRoute,
  path: 'assignments/$assignmentId',
  component: () => <RouteGuard item={assignmentsItem}><AssignmentDetailPage /></RouteGuard>,
})

const usersItem = ALL_ITEMS.find((i) => i.path === '/admin/users')!
const userDetailRoute = createRoute({
  getParentRoute: () => appRoute,
  path: 'admin/users/$userId',
  component: () => <RouteGuard item={usersItem}><UserDetailPage /></RouteGuard>,
})

const onboardingItem = ALL_ITEMS.find((i) => i.path === '/careers/recruitment/onboarding')!
const onboardingDetailRoute = createRoute({
  getParentRoute: () => appRoute,
  path: 'careers/recruitment/onboarding/$id',
  component: () => <RouteGuard item={onboardingItem}><RecruitmentOnboardingDetailPage /></RouteGuard>,
})

const supportItem = ALL_ITEMS.find((i) => i.path === '/support')!
const ticketDetailRoute = createRoute({
  getParentRoute: () => appRoute,
  path: 'support/$ticketId',
  component: () => <RouteGuard item={supportItem}><TicketDetailPage /></RouteGuard>,
})

// Form screens are reached from the Forms page. Each needs its own permission, not just the one that shows the menu entry.
const formsItem = ALL_ITEMS.find((i) => i.path === '/forms')!
const onlyWith = (code: PermissionCode): typeof formsItem => ({ ...formsItem, rule: { any: [code] } satisfies Rule })
const formBuilderItem = onlyWith('FORM_VIEW'), formFillItem = onlyWith('FORM_SUBMIT'), formResponsesItem = onlyWith('FORM_SUBMISSION_VIEW')
const formBuilderRoute = createRoute({ getParentRoute: () => appRoute, path: 'forms/$formId', component: () => <RouteGuard item={formBuilderItem}><FormBuilderPage /></RouteGuard> })
const formFillRoute = createRoute({ getParentRoute: () => appRoute, path: 'forms/$formId/fill', component: () => <RouteGuard item={formFillItem}><FormFillPage /></RouteGuard> })
const formResponsesRoute = createRoute({ getParentRoute: () => appRoute, path: 'forms/$formId/submissions', component: () => <RouteGuard item={formResponsesItem}><SubmissionsPage /></RouteGuard> })

const publicSiteRoute = buildPublicSiteRoute(root)

const routeTree = root.addChildren([
  publicSiteRoute,
  discoveryLoginRoute,
  schoolFinderRoute,
  careersLoginRoute,
  careersRegisterRoute,
  careersVerifyEmailRoute,
  careersForgotPasswordRoute,
  careersResetPasswordRoute,
  careersVacanciesRoute,
  careersVacancyDetailRoute,
  careersMyApplicationsRoute,
  careersProfileRoute,
  registerRoute, impersonateRoute, rootPoliciesRoute, rootPolicyRoute, rootPrivacyRoute, notFoundRoute, notFoundLoginRedirect, notFoundAnyRedirect,
  schoolRoute.addChildren([loginRoute, forgotRoute, resetRoute, policiesRoute, policyRoute, privacyRoute, publicTimetableRoute, publicAssessmentsRoute, assessmentDeviceKioskRoute, publicFormRoute, appRoute.addChildren([dashboardRoute, subscriptionCallbackRoute, studentDetailRoute, userDetailRoute, ticketDetailRoute, timetableDetailRoute, assessmentDetailRoute, assignmentDetailRoute, onboardingDetailRoute, formBuilderRoute, formFillRoute, formResponsesRoute, ...itemRoutes])]),
])

export const router = createRouter({ routeTree, defaultPreload: 'intent', scrollRestoration: true })

declare module '@tanstack/react-router' {
  interface Register { router: typeof router }
}
export { Navigate }
