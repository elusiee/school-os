import {
  LayoutDashboard,
  Building2,
  GitBranch,
  Users,
  CreditCard,
  Repeat,
  Receipt,
  Wallet,
  Headset,
  Bell,
  Megaphone,
  Cpu,
  History,
  ShieldCheck,
  KeyRound,
  Flag,
  Settings,
  Scale,
  BookOpen,
  Archive,
  CalendarClock,
  FileText,
  Image,
  Layout,
  Sliders,
  ClipboardList,
  type LucideIcon,
} from 'lucide-react'
import type { AdminRule } from '@/lib/permissions/use-admin-permissions'
import type { AdminPermissionCode } from '@/lib/permissions/codes'

const any = (...codes: AdminPermissionCode[]): AdminRule => ({ any: codes })

export interface AdminNavItem {
  label: string
  path: string
  icon: LucideIcon
  rule?: AdminRule
  purpose?: string
}

export interface AdminNavGroup {
  label: string
  items: AdminNavItem[]
}

export const ADMIN_NAV: AdminNavGroup[] = [
  {
    label: 'Overview',
    items: [
      {
        label: 'Dashboard',
        path: '/',
        icon: LayoutDashboard,
        rule: any('DASHBOARD_VIEW'),
        purpose: 'Key platform SaaS metrics and growth overview.',
      },
    ],
  },
  {
    label: 'Tenants & Accounts',
    items: [
      {
        label: 'Organizations',
        path: '/organizations',
        icon: Building2,
        rule: any('ORGANIZATION_VIEW'),
        purpose: 'School tenants directory, status management, and impersonation.',
      },
      {
        label: 'Branches',
        path: '/branches',
        icon: GitBranch,
        rule: any('ORGANIZATION_VIEW'),
        purpose: 'Cross-organization school campuses and branches.',
      },
      {
        label: 'Archives',
        path: '/archives',
        icon: Archive,
        rule: any('ORGANIZATION_RESTORE'),
        purpose: 'Deleted school tenants eligible for restore or permanent purge.',
      },
      {
        label: 'School Users',
        path: '/users',
        icon: Users,
        rule: any('USER_VIEW'),
        purpose: 'Global registry of tenant teachers, staff, and school admins.',
      },
    ],
  },
  {
    label: 'SaaS Commercials',
    items: [
      {
        label: 'Plans & Pricing',
        path: '/plans',
        icon: CreditCard,
        rule: any('PLAN_VIEW'),
        purpose: 'Tier limits, pricing, and feature package configuration.',
      },
      {
        label: 'Subscription Checkout',
        path: '/billing/checkout',
        icon: CreditCard,
        rule: any('SUBSCRIPTION_MANAGE'),
        purpose: 'Start a provider-neutral subscription payment for a school.',
      },
      {
        label: 'Subscriptions',
        path: '/subscriptions',
        icon: Repeat,
        rule: any('SUBSCRIPTION_VIEW'),
        purpose: 'Active tenant subscription lifecycles and provisioning.',
      },
      {
        label: 'Subscription instalments',
        path: '/subscription-instalments',
        icon: CalendarClock,
        rule: any('SUBSCRIPTION_VIEW'),
        purpose: 'Academic-session instalment schedule, due dates and overdue monitoring.',
      },
      {
        label: 'Entitlement overrides',
        path: '/subscription-overrides',
        icon: ShieldCheck,
        rule: any('SUBSCRIPTION_VIEW'),
        purpose: 'Temporary, auditable and expiring exceptions to a school’s entitlements.',
      },
      {
        label: 'Payments & Revenue',
        path: '/payments',
        icon: Receipt,
        rule: any('PAYMENT_VIEW'),
        purpose: 'Financial transaction ledger, verification, and revenue charts.',
      },
      {
        label: 'Credit Wallets',
        path: '/credits',
        icon: Wallet,
        rule: any('PAYMENT_VIEW'),
        purpose: 'Tenant notification and compute credit balances.',
      },
    ],
  },
  {
    label: 'Operations & Support',
    items: [
      {
        label: 'Support Desk',
        path: '/support',
        icon: Headset,
        rule: any('PLATFORM_SUPPORT_VIEW'),
        purpose: 'Multi-tenant help desk, ticket reassignment, and conversation threads.',
      },
      {
        label: 'Notifications',
        path: '/notifications',
        icon: Bell,
        purpose: 'In-app copy of every platform broadcast and its read state.',
      },
      {
        label: 'Broadcasts',
        path: '/broadcasts',
        icon: Megaphone,
        rule: any('NOTIFICATION_MANAGE'),
        purpose: 'Dispatch urgent notices and alerts across tenants.',
      },
      {
        label: 'Background Jobs',
        path: '/jobs',
        icon: Cpu,
        rule: any('JOB_VIEW'),
        purpose: 'Worker task queues, retry failed executions, and DLQ inspection.',
      },
      {
        label: 'Audit Logs',
        path: '/audit-logs',
        icon: History,
        rule: any('AUDIT_LOG_VIEW'),
        purpose: 'System-wide operational tracking and security trails.',
      },
    ],
  },
  {
    label: 'System Governance',
    items: [
      {
        label: 'Platform Admins',
        path: '/admin/admins',
        icon: ShieldCheck,
        rule: any('ADMIN_VIEW'),
        purpose: 'Administrator accounts and access management.',
      },
      {
        label: 'Roles & Permissions',
        path: '/admin/roles',
        icon: KeyRound,
        rule: any('ADMIN_VIEW'),
        purpose: 'Platform-level RBAC definitions and privilege assignments.',
      },
      {
        label: 'Feature Flags',
        path: '/features',
        icon: Flag,
        rule: any('FEATURE_FLAG_VIEW'),
        purpose: 'Gradual feature rollouts and tenant capability gates.',
      },
      {
        label: 'System Settings',
        path: '/settings',
        icon: Settings,
        rule: any('SYSTEM_VIEW'),
        purpose: 'Global platform settings, health checks, and reCAPTCHA controls.',
      },
      {
        label: 'Legal & Privacy',
        path: '/legal',
        icon: Scale,
        rule: any('PLATFORM_LEGAL_VIEW', 'PLATFORM_PRIVACY_MANAGE'),
        purpose: 'Terms of service versions, school acceptance records, and DSRs.',
      },
      {
        label: 'Documentation',
        path: '/docs',
        icon: BookOpen,
        rule: any('PLATFORM_DOCS_VIEW'),
        purpose: 'Edit handbook article JSON files saved directly for every school.',
      },
    ],
  },
  {
    label: 'Website & Content',
    items: [
      {
        label: 'Pages',
        path: '/website/pages',
        icon: FileText,
        rule: any('CMS_PAGE_VIEW'),
        purpose: 'Create, draft, publish, archive, and version website CMS pages.',
      },
      {
        label: 'Articles',
        path: '/website/articles',
        icon: FileText,
        rule: any('CMS_ARTICLE_VIEW'),
        purpose: 'Create, edit, publish, schedule, and manage Blog/News articles.',
      },
      {
        label: 'Article Taxonomy',
        path: '/website/article-taxonomy',
        icon: ClipboardList,
        rule: any('CMS_ARTICLE_VIEW', 'CMS_ARTICLE_CATEGORY_MANAGE', 'CMS_ARTICLE_TAG_MANAGE'),
        purpose: 'Manage article categories and tags.',
      },
      {
        label: 'Media Library',
        path: '/website/media',
        icon: Image,
        rule: any('CMS_MEDIA_VIEW'),
        purpose: 'Upload, preview, replace, and publish website media assets.',
      },
      {
        label: 'Navigation',
        path: '/website/nav',
        icon: Layout,
        rule: any('CMS_NAV_EDIT'),
        purpose: 'Edit header and footer navigation items for the public site.',
      },
      {
        label: 'Settings',
        path: '/website/settings',
        icon: Sliders,
        rule: any('CMS_SETTINGS_EDIT'),
        purpose: 'Global website settings: contact recipient, social links, SEO defaults.',
      },
      {
        label: 'Audit Log',
        path: '/website/audit-log',
        icon: ClipboardList,
        rule: any('CMS_PAGE_VIEW'),
        purpose: 'Who changed what in the website CMS and when.',
      },
    ],
  },
]

export const ALL_ADMIN_ITEMS = ADMIN_NAV.flatMap((g) =>
  g.items.map((i) => ({ ...i, group: g.label }))
)

