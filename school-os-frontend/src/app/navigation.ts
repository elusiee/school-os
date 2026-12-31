import {
  BookOpen, Building2, Briefcase, Bus, CalendarDays, CalendarClock, ClipboardCheck, ClipboardList, DoorOpen, FileBarChart, FileText, Globe2, GraduationCap, History, KeyRound,
  LayoutDashboard, Library, Megaphone, Newspaper, MessageSquare, Bell, Receipt, Settings, ShieldCheck, Table2, Users, UserCog, Wallet,
  Landmark, School, Layers, LifeBuoy, FolderOpen, Baby, ListPlus, CreditCard, UserRound, type LucideIcon,
} from 'lucide-react'
import type { Rule } from '@/lib/permissions/use-permissions'
import type { PermissionCode } from '@/lib/permissions/codes'
import { ENTITLEMENTS, type EntitlementCode } from '@/lib/permissions/entitlements'

/** Visible when the user holds at least one of these exact permission codes. */
const any = (...codes: PermissionCode[]): Rule => ({ any: codes })
/** Visible only when the permission comes from an organization-scoped assignment. */
const schoolWide = (code: PermissionCode): Rule => ({ schoolWide: code })
/** Visible when at least one permission comes from an organization-scoped assignment. */
const schoolWideAny = (...codes: PermissionCode[]): Rule => ({ schoolWideAny: codes })
/** Visible only when the user holds every one of these codes (the screen's main list call asks for all of them). */
const all = (...codes: PermissionCode[]): Rule => ({ all: codes })
/** All of `must`, plus at least one of `one`. */
const allAndAny = (must: PermissionCode[], one: PermissionCode[]): Rule => ({ all: must, any: one })

export type NavAudience = 'all' | 'staff' | 'parent'

export interface NavItem {
  label: string
  /** path under /{schoolSlug}, "" is the dashboard */
  path: string
  icon: LucideIcon
  /** visible only if the user holds one of these permission codes (checked against the active branch) */
  rule?: Rule
  /** parent portal identities get a different, relationship-scoped workspace */
  audience?: NavAudience
  /** plan entitlement(s) required in addition to RBAC */
  entitlement?: EntitlementCode | readonly EntitlementCode[]
  /** optional org+branch operational module toggle required in addition to entitlement and RBAC */
  managedModule?: 'HOSTEL' | 'TRANSPORTATION'
  /** this item is also available to authenticated users with a session-bound invigilator assignment */
  assignedInvigilatorAccess?: boolean
  /** build phase, shown on screens that are not built yet */
  phase?: 2 | 3 | 4
  purpose?: string
}
export interface NavGroup { label: string; items: NavItem[] }

/** One predicate for sidebar, breadcrumbs, route guards and dashboard links. */
export function navItemApplies(item: NavItem, isParentPortal: boolean): boolean {
  if (item.audience === 'parent') return isParentPortal
  if (item.audience === 'staff' && isParentPortal) return false
  return true
}

export function navItemPermissionAllowed(
  item: NavItem,
  isParentPortal: boolean,
  allows: (rule?: Rule) => boolean,
  hasAssignedInvigilatorSession = false,
): boolean {
  if (!navItemApplies(item, isParentPortal)) return false
  if (item.audience === 'parent') return true
  return allows(item.rule) || (item.assignedInvigilatorAccess === true && hasAssignedInvigilatorSession)
}

/** Module-activation guard for future Hostel and Transportation navigation items (ADR-01). */
export function navItemModuleAllowed(
  item: NavItem,
  effectiveModules: ReadonlySet<'HOSTEL' | 'TRANSPORTATION'> | undefined,
): boolean {
  if (!item.managedModule) return true
  return effectiveModules?.has(item.managedModule) ?? false
}

export const NAV: NavGroup[] = [
  { label: 'Overview', items: [
    { label: 'Dashboard', path: '', icon: LayoutDashboard },
    { label: 'Organization overview', path: '/organization-overview', icon: Building2, rule: any('ORGANIZATION_DASHBOARD_VIEW'), purpose: 'A whole-school summary for owners and anyone they grant this dashboard to.' },
  ] },
  {
    label: 'People',
    items: [
      { label: 'Students', path: '/students', icon: GraduationCap, entitlement: ENTITLEMENTS.STUDENT_RECORDS, rule: any('STUDENT_VIEW') },
      { label: 'Parents & guardians', path: '/parents', icon: Users, entitlement: ENTITLEMENTS.GUARDIAN_RECORDS, rule: all('USER_VIEW', 'PARENT_VIEW') },
      { label: 'Staff', path: '/staff', icon: UserCog, entitlement: ENTITLEMENTS.USER_MANAGEMENT, rule: any('STAFF_VIEW') },
      { label: 'My children', path: '/children', icon: Baby, entitlement: ENTITLEMENTS.PARENT_PORTAL, rule: any('PARENT_PORTAL_VIEW'), audience: 'parent', purpose: 'The children linked to your account, across every campus of this school.' },
      { label: "Children's learning", path: '/child-curriculum', icon: BookOpen, entitlement: ENTITLEMENTS.PARENT_PORTAL, rule: any('PARENT_PORTAL_VIEW'), audience: 'parent', purpose: 'Published schemes and teaching progress for your linked children.' },
      { label: 'Child safety & pickup', path: '/child-safety', icon: ShieldCheck, entitlement: ENTITLEMENTS.PARENT_PORTAL, rule: any('PARENT_PORTAL_VIEW'), audience: 'parent', purpose: 'Review school-day movements and manage temporary pickup authorizations for your linked children.' },
      { label: 'Child schedule', path: '/child-schedule', icon: CalendarClock, entitlement: ENTITLEMENTS.PARENT_PORTAL, rule: any('TIMETABLE_VIEW', 'ASSESSMENT_SCHEDULE_VIEW'), audience: 'parent', purpose: 'Published timetable and assessment dates for one linked child.' },
      { label: 'Assignments', path: '/child-assignments', entitlement: ENTITLEMENTS.PARENT_PORTAL, icon: BookOpen, audience: 'parent', purpose: 'Assignments, marks and feedback for each linked child.' },
      { label: 'Boarding & transport', path: '/child-boarding-transport', entitlement: ENTITLEMENTS.PARENT_PORTAL, rule: any('PARENT_PORTAL_VIEW'), icon: Bus, audience: 'parent', purpose: 'Linked-child hostel boarding and school transportation summary.' },
    ],
  },
  {
    label: 'Academics',
    items: [
      { label: 'Sessions & terms', path: '/academics/sessions', icon: CalendarDays, entitlement: ENTITLEMENTS.ACADEMIC_SESSIONS, rule: any('ACADEMIC_SESSION_VIEW') },
      { label: 'Classes & sections', path: '/academics/classes', icon: School, entitlement: ENTITLEMENTS.CLASSES_SECTIONS, rule: any('CLASS_VIEW') },
      { label: 'Subjects', path: '/academics/subjects', icon: BookOpen, entitlement: ENTITLEMENTS.SUBJECTS, rule: all('CLASS_VIEW', 'SUBJECT_VIEW') },
      { label: 'Timetables', path: '/academics/timetables', icon: Table2, entitlement: ENTITLEMENTS.TIMETABLES, rule: any('TIMETABLE_VIEW_ALL', 'TIMETABLE_CREATE', 'TIMETABLE_UPDATE', 'TIMETABLE_PUBLISH') },
      { label: 'Timetable periods', path: '/academics/timetable-periods', icon: ClipboardList, entitlement: ENTITLEMENTS.TIMETABLES, rule: any('TIMETABLE_MANAGE_PERIODS') },
      { label: 'Rooms & venues', path: '/academics/venues', icon: DoorOpen, entitlement: ENTITLEMENTS.TIMETABLES, rule: any('TIMETABLE_MANAGE_ROOMS', 'ASSESSMENT_MANAGE_VENUES') },
      { label: 'Public schedule access', path: '/academics/schedule-public-settings', icon: Globe2, entitlement: [ENTITLEMENTS.TIMETABLES, ENTITLEMENTS.ASSESSMENTS, ENTITLEMENTS.FORMS], rule: any('TIMETABLE_MANAGE_PUBLIC_ACCESS', 'ASSESSMENT_MANAGE_PUBLIC_ACCESS', 'FORM_MANAGE_PUBLIC_ACCESS') },
      { label: 'Calendar', path: '/calendar', icon: CalendarDays, entitlement: ENTITLEMENTS.CALENDAR, rule: any('CALENDAR_VIEW') },
    ],
  },
  {
    label: 'Assessment & Examination',
    items: [
      { label: 'Assessments', path: '/academics/assessments', icon: ClipboardCheck, entitlement: ENTITLEMENTS.ASSESSMENTS, rule: any('ASSESSMENT_VIEW', 'ASSESSMENT_VIEW_ALL', 'ASSESSMENT_CREATE', 'ASSESSMENT_UPDATE', 'ASSESSMENT_PUBLISH') },
      { label: 'Question bank', path: '/academics/question-bank', icon: BookOpen, entitlement: ENTITLEMENTS.QUESTION_BANK, rule: any('QUESTION_BANK_VIEW'), audience: 'staff', purpose: 'Browse questions available to you by type, difficulty and search terms.' },
      { label: 'Assessment calendar', path: '/academics/assessment-calendar', icon: CalendarClock, entitlement: ENTITLEMENTS.ASSESSMENTS, rule: any('ASSESSMENT_VIEW', 'ASSESSMENT_VIEW_ALL', 'ASSESSMENT_CREATE', 'ASSESSMENT_UPDATE', 'ASSESSMENT_PUBLISH') },
      { label: 'Assessment devices', path: '/academics/assessment-devices', icon: ShieldCheck, entitlement: ENTITLEMENTS.CBT_ASSESSMENTS, audience: 'staff', rule: any('ASSESSMENT_MANAGE_VENUES', 'ASSESSMENT_MANAGE_INVIGILATORS'), assignedInvigilatorAccess: true },
      { label: 'Assessment operations', path: '/academics/assessment-operations', icon: ClipboardCheck, entitlement: ENTITLEMENTS.CBT_ASSESSMENTS, rule: any('ASSESSMENT_VIEW', 'ASSESSMENT_VIEW_ALL', 'ASSESSMENT_MANAGE_INVIGILATORS') },
    ],
  },
  {
    label: 'Teaching',
    items: [
      { label: 'My schedule', path: '/my-schedule', icon: CalendarClock, entitlement: ENTITLEMENTS.TIMETABLES, rule: any('TIMETABLE_VIEW', 'ASSESSMENT_SCHEDULE_VIEW'), audience: 'staff' },
      { label: 'Scheme of Work', path: '/academics/scheme-of-work', icon: BookOpen, entitlement: ENTITLEMENTS.CURRICULUM, rule: any('SCHEME_OF_WORK_VIEW', 'CURRICULUM_PROGRESS_UPDATE'), audience: 'staff', purpose: 'View published curriculum and record teaching progress for assigned class sections.' },
      { label: 'Attendance', path: '/attendance', icon: ClipboardCheck, entitlement: ENTITLEMENTS.ATTENDANCE, rule: any('ATTENDANCE_VIEW', 'ATTENDANCE_MARK', 'ATTENDANCE_REPORT'), purpose: 'Record daily and subject attendance, review reports.' },
      { label: 'Gate', path: '/gate', icon: DoorOpen, entitlement: ENTITLEMENTS.GATE, rule: any('GATE_DASHBOARD_VIEW', 'GATE_ARRIVAL_RECORD', 'GATE_DEPARTURE_RECORD', 'GATE_SETTINGS_MANAGE', 'PICKUP_VERIFY'), audience: 'staff', purpose: 'Record arrivals and departures, scan student ID cards and manage branch gate policy.' },
      { label: 'Student safety', path: '/student-safety', icon: ShieldCheck, entitlement: ENTITLEMENTS.GATE, rule: any('GATE_CAMPUS_VIEW', 'GATE_HISTORY_VIEW', 'GATE_REPORT_VIEW', 'GATE_STUDENT_DISMISSAL_MANAGE'), audience: 'staff', purpose: 'Review student presence, pickup requirements and dismissal restrictions.' },
      { label: 'Scores & grading', path: '/grading', icon: Layers, entitlement: ENTITLEMENTS.GRADING, rule: any('ASSESSMENT_VIEW', 'SCORE_VIEW', 'GRADE_SCALE_VIEW'), purpose: 'Assessment weights, score entry and uploads.' },
      { label: 'Assignments', path: '/assignments', icon: ClipboardList, entitlement: ENTITLEMENTS.ASSIGNMENTS_TRACKING, rule: any('ASSIGNMENT_VIEW', 'ASSIGNMENT_CREATE', 'ASSIGNMENT_TRACK', 'ASSIGNMENT_VIEW_REPORTS'), audience: 'staff', purpose: 'Create assignments, track student completion and record marks and feedback.' },
      { label: 'Report cards', path: '/report-cards', icon: FileText, entitlement: ENTITLEMENTS.REPORT_CARD_GENERATION, rule: any('RESULT_VIEW', 'RESULT_GENERATE') },
      { label: 'Report card designer', path: '/report-card-designer', icon: Settings, entitlement: ENTITLEMENTS.REPORT_CARD_GENERATION, rule: any('REPORT_CARD_TEMPLATE_VIEW', 'REPORT_CARD_TEMPLATE_CREATE', 'REPORT_CARD_TEMPLATE_ASSIGN', 'REPORT_CARD_ASSESSMENT_MANAGE', 'REPORT_CARD_CUSTOM_DATA_ENTRY'), purpose: 'Choose, customise and assign report-card templates.' },
    ],
  },
  {
    label: 'Finance',
    items: [
      { label: 'Fees', path: '/finance/fees', icon: Landmark, entitlement: ENTITLEMENTS.FEE_CATALOGUE, rule: any('FEE_STRUCTURE_VIEW'), purpose: 'The fee catalogue for each session.' },
      { label: 'Bills', path: '/finance/bills', icon: Receipt, entitlement: ENTITLEMENTS.STUDENT_BILLING, rule: any('FEE_VIEW'), purpose: 'Student bills and mass invoicing.' },
      { label: 'Financial reports', path: '/finance/reports', icon: FileBarChart, entitlement: ENTITLEMENTS.FINANCIAL_REPORTS, rule: any('FINANCIAL_REPORT_VIEW'), purpose: 'Income, outstanding fees and collection summaries.' },
      { label: 'Payments & receipts', path: '/finance/payments', icon: Wallet, entitlement: ENTITLEMENTS.PAYMENTS, rule: any('PAYMENT_VIEW'), audience: 'staff', purpose: 'Record payments, search transactions, reverse or refund, print receipts.' },
    ],
  },
  {
    label: 'Communication',
    items: [
      { label: 'News', path: '/communication/news', icon: Newspaper, entitlement: ENTITLEMENTS.NEWS, rule: any('ANNOUNCEMENT_VIEW'), purpose: 'Write, publish and archive news posts (shown as News in the mobile app).' },
      { label: 'Announcements', path: '/communication/broadcasts', icon: Megaphone, entitlement: ENTITLEMENTS.ANNOUNCEMENTS, rule: allAndAny(['NOTIFICATION_VIEW'], ['ANNOUNCEMENT_VIEW', 'ANNOUNCEMENT_PUBLISH']), audience: 'staff', purpose: 'Send a message by email, SMS, WhatsApp or in the app to a chosen audience. Save drafts, schedule, track delivery and retry.' },
      { label: 'Messages', path: '/communication/messages', icon: MessageSquare, entitlement: ENTITLEMENTS.INTERNAL_MESSAGES, rule: any('MESSAGE_VIEW'), purpose: 'Send and read internal messages.' },
      { label: 'Forms', path: '/forms', icon: ClipboardList, entitlement: ENTITLEMENTS.FORMS, rule: any('FORM_VIEW', 'FORM_SUBMIT'), purpose: 'Build forms and surveys, and fill in the ones your school sends you.' },
      { label: 'Notifications', path: '/notifications', icon: Bell, entitlement: ENTITLEMENTS.IN_APP_NOTIFICATIONS, rule: any('NOTIFICATION_VIEW', 'NOTIFICATION_SEND', 'NOTIFICATION_MANAGE'), purpose: 'Your alerts, and alerts you send to a group.' },
    ],
  },
  {
    label: 'Recruitment',
    items: [
      { label: 'Vacancies', path: '/careers/recruitment/vacancies', icon: Briefcase, entitlement: ENTITLEMENTS.RECRUITMENT, rule: any('CAREER_VACANCY_VIEW'), purpose: 'Create, publish and manage job vacancies.' },
      { label: 'Applications', path: '/careers/recruitment/applications', icon: ClipboardList, entitlement: ENTITLEMENTS.RECRUITMENT, rule: any('CAREER_APPLICATION_VIEW'), purpose: 'Review candidate applications and manage hiring workflow.' },
      { label: 'Interviews', path: '/careers/recruitment/interviews', icon: CalendarClock, entitlement: ENTITLEMENTS.RECRUITMENT, rule: any('CAREER_INTERVIEW_VIEW', 'CAREER_INTERVIEW_ASSIGNED_VIEW', 'CAREER_INTERVIEW_MANAGE'), purpose: 'View interview calendar and details across recruitment.' },
      { label: 'Evaluation templates', path: '/careers/recruitment/evaluation-templates', icon: ClipboardCheck, entitlement: ENTITLEMENTS.RECRUITMENT, rule: any('CAREER_EVALUATION_TEMPLATE_MANAGE'), purpose: 'Create evaluation templates and versions for interviews.' },
      { label: 'Onboarding', path: '/careers/recruitment/onboarding', icon: ClipboardList, entitlement: ENTITLEMENTS.RECRUITMENT, rule: any('CAREER_ONBOARDING_VIEW', 'CAREER_ONBOARDING_MANAGE', 'CAREER_ONBOARDING_APPROVE'), purpose: 'Track onboarding handoffs created from accepted offers.' },
      { label: 'Onboarding templates', path: '/careers/recruitment/onboarding-templates', icon: ClipboardCheck, entitlement: ENTITLEMENTS.RECRUITMENT, rule: any('CAREER_ONBOARDING_TEMPLATE_MANAGE', 'CAREER_ONBOARDING_VIEW', 'CAREER_ONBOARDING_MANAGE', 'CAREER_ONBOARDING_APPROVE'), purpose: 'Manage onboarding templates and versions.' },
    ],
  },
  {
    label: 'Hostel & transport',
    items: [
      { label: 'Hostel', path: '/hostel', icon: Building2, entitlement: ENTITLEMENTS.HOSTEL, managedModule: 'HOSTEL', audience: 'staff', rule: any('HOSTEL_FACILITY_VIEW', 'HOSTEL_ALLOCATION_VIEW'), purpose: 'Manage hostel buildings, rooms, beds, capacity, supervisors and boarding allocations.' },
      { label: 'Transportation', path: '/transport', icon: Bus, entitlement: ENTITLEMENTS.TRANSPORTATION, managedModule: 'TRANSPORTATION', audience: 'staff', rule: any('TRANSPORT_VEHICLE_VIEW', 'TRANSPORT_PROVIDER_VIEW', 'TRANSPORT_STAFF_VIEW', 'TRANSPORT_ROUTE_VIEW', 'TRANSPORT_ALLOCATION_VIEW'), purpose: 'Manage transport providers, fleet vehicles, staff accounts, routes, stops, schedules and student allocations.' },
    ],
  },
  {
    label: 'Library & insights',
    items: [
      { label: 'Library', path: '/library', icon: Library, entitlement: ENTITLEMENTS.LIBRARY, rule: any('BOOK_VIEW', 'LIBRARY_REPORT_VIEW') },
      { label: 'Reports', path: '/reports', icon: FileBarChart, entitlement: ENTITLEMENTS.REPORTS, rule: any('REPORT_VIEW') },
      { label: 'Audit history', path: '/audit', icon: History, entitlement: ENTITLEMENTS.AUDIT_HISTORY, rule: any('AUDIT_LOG_VIEW') },
    ],
  },
  {
    label: 'Administration',
    items: [
      { label: 'Users', path: '/admin/users', icon: Users, entitlement: ENTITLEMENTS.USER_MANAGEMENT, rule: any('USER_VIEW') },
      { label: 'Roles & permissions', path: '/admin/roles', icon: KeyRound, entitlement: ENTITLEMENTS.ROLES_PERMISSIONS, rule: any('ROLE_VIEW') },
      { label: 'Branches', path: '/admin/branches', icon: Building2, entitlement: ENTITLEMENTS.BRANCH_MANAGEMENT, rule: any('BRANCH_VIEW') },
      // Intentionally plan-independent: this page also hosts tenant data export and deletion, which are data-owner rights.
      { label: 'Organization settings', path: '/admin/organization', icon: Settings, rule: any('SCHOOL_VIEW', 'SCHOOL_SETTINGS_VIEW') },
      { label: 'Payment settings', path: '/admin/payment-settings', icon: Wallet, entitlement: ENTITLEMENTS.ORGANIZATION_SETTINGS, rule: any('SCHOOL_SETTINGS_UPDATE'), purpose: 'Bank details parents see and the school Paystack keys.' },
      { label: 'Subscription & limits', path: '/subscription', icon: CreditCard, rule: schoolWideAny('SCHOOL_SETTINGS_VIEW', 'SCHOOL_SETTINGS_UPDATE'), purpose: 'View payment history or manage the school plan and resource limits.' },
      { label: 'Custom fields', path: '/admin/custom-fields', icon: ListPlus, entitlement: ENTITLEMENTS.CUSTOM_FIELDS, rule: any('FORM_UPDATE'), purpose: 'Extra information collected when adding people and enrolling students.' },
      { label: 'Files', path: '/files', icon: FolderOpen, entitlement: ENTITLEMENTS.FILE_MANAGEMENT, rule: any('ASSET_VIEW') },
      { label: 'Legal agreements', path: '/legal', icon: ShieldCheck, rule: any('LEGAL_VIEW', 'LEGAL_ACCEPT') },
    ],
  },
  {
    label: 'Help',
    items: [
      { label: 'Support', path: '/support', icon: LifeBuoy, entitlement: ENTITLEMENTS.SUPPORT, rule: any('SUPPORT_TICKET_CREATE', 'SUPPORT_TICKET_VIEW_OWN', 'SUPPORT_TICKET_VIEW') },
    ],
  },
  {
    label: 'Account',
    items: [
      { label: 'My profile', path: '/account/profile', icon: UserRound, purpose: 'Your identity, roles and permissions in this school.' },
      { label: 'Security', path: '/account/security', icon: ShieldCheck, purpose: 'Two-factor authentication and recovery codes.' },
    ],
  },
]

/** Entitlement codes required by a navigation item. Empty means plan-independent. */
export function itemEntitlements(item: NavItem): readonly EntitlementCode[] {
  if (!item.entitlement) return []
  return typeof item.entitlement === 'string' ? [item.entitlement] : item.entitlement
}

export const ALL_ITEMS = NAV.flatMap((g) => g.items.map((i) => ({ ...i, group: g.label })))
export const FORBIDDEN_ICON = ShieldCheck
