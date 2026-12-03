import { createRootRoute, createRoute, createRouter, Navigate, Outlet } from '@tanstack/react-router'
import type { ComponentType } from 'react'
import { ALL_ITEMS } from './navigation'
import { WorkspaceProvider } from './workspace'
import { AppShell } from '@/components/layout/app-shell'
import { NotFoundPage } from '@/components/layout/forbidden'
import { AuthGate } from '@/features/auth/auth-gate'
import { BrandProvider } from '@/features/settings/brand-context'
import { PlatformThemeProvider } from '@/features/settings/platform-theme-provider'
import { LoginPage } from '@/features/auth/login-page'
import { SchoolPicker } from '@/features/auth/school-picker'
import { RegisterPage } from '@/features/auth/register-page'
import { ImpersonatePage } from '@/features/auth/impersonate-page'
import { ForgotPasswordPage, ResetPasswordPage } from '@/features/auth/recovery-pages'
import { DashboardPage } from '@/features/dashboard/dashboard-page'
import { OrganizationDashboardPage } from '@/features/dashboard/organization-dashboard-page'
import { PlannedPage, RouteGuard } from '@/features/planned-page'
import { AttendancePage } from '@/features/attendance/attendance-page'
import { GatePage } from '@/features/gate/gate-page'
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
import { CalendarPage } from '@/features/academics/calendar-page'
import { TimetablesPage } from '@/features/academics/scheduling/timetables-page'
import { TimetableDetailPage } from '@/features/academics/scheduling/timetable-detail-page'
import { TimetablePeriodsPage } from '@/features/academics/scheduling/timetable-periods-page'
import { VenuesPage } from '@/features/academics/scheduling/venues-page'
import { AssessmentsPage } from '@/features/academics/scheduling/assessments-page'
import { AssessmentDetailPage } from '@/features/academics/scheduling/assessment-detail-page'
import { AssessmentCalendarPage } from '@/features/academics/scheduling/assessment-calendar-page'
import { SchedulePublicSettingsPage } from '@/features/academics/scheduling/schedule-public-settings-page'
import { MySchedulePage } from '@/features/academics/scheduling/my-schedule-page'
import { ChildSchedulePage } from '@/features/academics/scheduling/children-schedule-page'
import { AssignmentsPage } from '@/features/assignments/assignments-page'
import { AssignmentDetailPage } from '@/features/assignments/assignment-detail-page'
import { ChildAssignmentsPage } from '@/features/assignments/child-assignments-page'
import { MyChildrenPage } from '@/features/parents/my-children-page'
import { ChildSafetyPage } from '@/features/parents/child-safety-page'
import { PublicAssessmentsPage, PublicTimetablePage } from '@/features/academics/scheduling/public-schedule-pages'
import { LegalPage } from '@/features/legal/legal-page'
import { SupportPage } from '@/features/support/support-page'
import { SubscriptionPage } from '@/features/subscription/subscription-page'
import { PaymentCallbackPage } from '@/features/subscription/payment-callback-page'
import { LibraryPage } from '@/features/library/library-page'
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

const root = createRootRoute({ component: () => (<><PlatformThemeProvider><Outlet /></PlatformThemeProvider><Toaster /></>), notFoundComponent: NotFoundPage })

const indexRoute = createRoute({
  getParentRoute: () => root,
  path: '/',
  component: SchoolPicker,
})

/** The school in the address is applied synchronously, before any child can send a request. */
const schoolRoute = createRoute({
  getParentRoute: () => root,
  path: '$schoolSlug',
  beforeLoad: ({ params }) => {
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
const publicTimetableRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'public/timetable', component: function P() { return <PublicTimetablePage slug={schoolRoute.useParams().schoolSlug} /> } })
const publicAssessmentsRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'public/assessments', component: function P() { return <PublicAssessmentsPage slug={schoolRoute.useParams().schoolSlug} /> } })
// The same pages without a school, for the registration screen.
const rootPoliciesRoute = createRoute({ getParentRoute: () => root, path: 'policies', component: () => <PoliciesPage /> })
const rootPolicyRoute = createRoute({ getParentRoute: () => root, path: 'policies/$docKey', component: function P() { return <PolicyPage docKey={rootPolicyRoute.useParams().docKey} /> } })
const rootPrivacyRoute = createRoute({ getParentRoute: () => root, path: 'privacy-request', component: () => <PrivacyRequestPage /> })

const appRoute = createRoute({
  getParentRoute: () => schoolRoute,
  id: 'app',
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
  '/academics/timetables': TimetablesPage, '/academics/timetable-periods': TimetablePeriodsPage, '/academics/venues': VenuesPage,
  '/academics/assessments': AssessmentsPage, '/academics/assessment-calendar': AssessmentCalendarPage,
  '/academics/schedule-public-settings': SchedulePublicSettingsPage,
  '/my-schedule': MySchedulePage, '/children': MyChildrenPage, '/child-safety': ChildSafetyPage, '/child-schedule': ChildSchedulePage,
  '/assignments': AssignmentsPage, '/child-assignments': ChildAssignmentsPage,
  '/report-cards': ReportCardsPage, '/report-card-designer': ReportCardDesignerPage, '/attendance': AttendancePage, '/gate': GatePage, '/grading': GradingPage,
  '/finance/fees': FeesPage, '/finance/bills': BillsPage, '/finance/payments': PaymentsPage, '/finance/reports': FinancialReportsPage,
  '/communication/news': NewsPage, '/communication/broadcasts': BroadcastsPage, '/communication/messages': MessagesPage, '/forms': FormsPage, '/admin/custom-fields': CustomFieldsSettingsPage, '/notifications': NotificationsPage,

  '/admin/users': UsersPage, '/admin/roles': RolesPage, '/admin/branches': BranchesPage, '/admin/organization': OrganizationPage, '/admin/payment-settings': PaymentSettingsPage, '/legal': LegalPage, '/support': SupportPage, '/library': LibraryPage, '/reports': ReportsPage, '/audit': AuditPage, '/files': FilesPage,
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

const routeTree = root.addChildren([
  indexRoute,
  registerRoute, impersonateRoute, rootPoliciesRoute, rootPolicyRoute, rootPrivacyRoute,
  schoolRoute.addChildren([loginRoute, forgotRoute, resetRoute, policiesRoute, policyRoute, privacyRoute, publicTimetableRoute, publicAssessmentsRoute, appRoute.addChildren([dashboardRoute, subscriptionCallbackRoute, studentDetailRoute, userDetailRoute, ticketDetailRoute, timetableDetailRoute, assessmentDetailRoute, assignmentDetailRoute, formBuilderRoute, formFillRoute, formResponsesRoute, ...itemRoutes])]),
])

export const router = createRouter({ routeTree, defaultPreload: 'intent', scrollRestoration: true })

declare module '@tanstack/react-router' {
  interface Register { router: typeof router }
}
export { Navigate }
