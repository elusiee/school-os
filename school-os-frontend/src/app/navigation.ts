import {
  BookOpen, Building2, CalendarDays, ClipboardCheck, FileBarChart, FileText, GraduationCap, History, KeyRound,
  LayoutDashboard, Library, Megaphone, Newspaper, MessageSquare, Bell, Receipt, Settings, ShieldCheck, Users, UserCog, Wallet,
  Landmark, School, Layers, LifeBuoy, FolderOpen, type LucideIcon,
} from 'lucide-react'
import type { Rule } from '@/lib/permissions/use-permissions'
import type { PermissionCode } from '@/lib/permissions/codes'

/** Visible when the user holds at least one of these exact permission codes. */
const any = (...codes: PermissionCode[]): Rule => ({ any: codes })
/** Visible only when the user holds every one of these codes (the screen's main list call asks for all of them). */
const all = (...codes: PermissionCode[]): Rule => ({ all: codes })
/** All of `must`, plus at least one of `one`. */
const allAndAny = (must: PermissionCode[], one: PermissionCode[]): Rule => ({ all: must, any: one })

export interface NavItem {
  label: string
  /** path under /{schoolSlug}, "" is the dashboard */
  path: string
  icon: LucideIcon
  /** visible only if the user holds one of these permission codes (checked against the active branch) */
  rule?: Rule
  /** build phase, shown on screens that are not built yet */
  phase?: 2 | 3 | 4
  purpose?: string
}
export interface NavGroup { label: string; items: NavItem[] }

export const NAV: NavGroup[] = [
  { label: 'Overview', items: [{ label: 'Dashboard', path: '', icon: LayoutDashboard }] },
  {
    label: 'People',
    items: [
      { label: 'Students', path: '/students', icon: GraduationCap, rule: any('STUDENT_VIEW') },
      { label: 'Parents & guardians', path: '/parents', icon: Users, rule: all('USER_VIEW', 'PARENT_VIEW') },
      { label: 'Staff', path: '/staff', icon: UserCog, rule: any('STAFF_VIEW') },
    ],
  },
  {
    label: 'Academics',
    items: [
      { label: 'Sessions & terms', path: '/academics/sessions', icon: CalendarDays, rule: any('ACADEMIC_SESSION_VIEW') },
      { label: 'Classes & sections', path: '/academics/classes', icon: School, rule: any('CLASS_VIEW') },
      { label: 'Subjects', path: '/academics/subjects', icon: BookOpen, rule: all('CLASS_VIEW', 'SUBJECT_VIEW') },
      { label: 'Calendar', path: '/calendar', icon: CalendarDays, rule: any('CALENDAR_VIEW') },
    ],
  },
  {
    label: 'Teaching',
    items: [
      { label: 'Attendance', path: '/attendance', icon: ClipboardCheck, rule: any('ATTENDANCE_VIEW'), purpose: 'Record daily and subject attendance, review reports.' },
      { label: 'Scores & grading', path: '/grading', icon: Layers, rule: any('ASSESSMENT_VIEW', 'SCORE_VIEW', 'GRADE_SCALE_VIEW'), purpose: 'Assessment weights, score entry and uploads.' },
      { label: 'Report cards', path: '/report-cards', icon: FileText, rule: any('RESULT_VIEW', 'RESULT_GENERATE') },
    ],
  },
  {
    label: 'Finance',
    items: [
      { label: 'Fees', path: '/finance/fees', icon: Landmark, rule: any('FEE_STRUCTURE_VIEW'), purpose: 'The fee catalogue for each session.' },
      { label: 'Bills', path: '/finance/bills', icon: Receipt, rule: any('FEE_VIEW'), purpose: 'Student bills and mass invoicing.' },
      { label: 'Financial reports', path: '/finance/reports', icon: FileBarChart, rule: any('FINANCIAL_REPORT_VIEW'), purpose: 'Income, outstanding fees and collection summaries.' },
      { label: 'Payments & receipts', path: '/finance/payments', icon: Wallet, rule: any('PAYMENT_VIEW'), purpose: 'Record payments, search transactions, reverse or refund, print receipts.' },
    ],
  },
  {
    label: 'Communication',
    items: [
      { label: 'News', path: '/communication/news', icon: Newspaper, rule: any('ANNOUNCEMENT_VIEW'), purpose: 'Write, publish and archive news posts (shown as News in the mobile app).' },
      { label: 'Announcements', path: '/communication/broadcasts', icon: Megaphone, rule: allAndAny(['NOTIFICATION_VIEW'], ['ANNOUNCEMENT_VIEW', 'ANNOUNCEMENT_PUBLISH']), purpose: 'Send a message by email, SMS, WhatsApp or in the app to a chosen audience. Save drafts, schedule, track delivery and retry.' },
      { label: 'Messages', path: '/communication/messages', icon: MessageSquare, rule: any('MESSAGE_VIEW'), purpose: 'Send and read internal messages.' },
      { label: 'Notifications', path: '/notifications', icon: Bell, rule: any('NOTIFICATION_VIEW', 'NOTIFICATION_SEND', 'NOTIFICATION_MANAGE'), purpose: 'Your alerts, and alerts you send to a group.' },
    ],
  },
  {
    label: 'Library & insights',
    items: [
      { label: 'Library', path: '/library', icon: Library, rule: any('BOOK_VIEW', 'LIBRARY_REPORT_VIEW') },
      { label: 'Reports', path: '/reports', icon: FileBarChart, rule: any('REPORT_VIEW') },
      { label: 'Audit history', path: '/audit', icon: History, rule: any('AUDIT_LOG_VIEW') },
    ],
  },
  {
    label: 'Administration',
    items: [
      { label: 'Users', path: '/admin/users', icon: Users, rule: any('USER_VIEW') },
      { label: 'Roles & permissions', path: '/admin/roles', icon: KeyRound, rule: any('ROLE_VIEW') },
      { label: 'Branches', path: '/admin/branches', icon: Building2, rule: any('BRANCH_VIEW') },
      { label: 'Organization settings', path: '/admin/organization', icon: Settings, rule: any('SCHOOL_VIEW', 'SCHOOL_SETTINGS_VIEW') },
      { label: 'Files', path: '/files', icon: FolderOpen, rule: any('ASSET_VIEW') },
      { label: 'Legal agreements', path: '/legal', icon: ShieldCheck, rule: any('LEGAL_VIEW', 'LEGAL_ACCEPT') },
    ],
  },
  {
    label: 'Help',
    items: [
      { label: 'Support', path: '/support', icon: LifeBuoy, rule: any('SUPPORT_TICKET_CREATE', 'SUPPORT_TICKET_VIEW_OWN', 'SUPPORT_TICKET_VIEW') },
    ],
  },
]

export const ALL_ITEMS = NAV.flatMap((g) => g.items.map((i) => ({ ...i, group: g.label })))
export const FORBIDDEN_ICON = ShieldCheck
