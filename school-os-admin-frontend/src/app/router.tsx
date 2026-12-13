import {
  createRootRoute,
  createRoute,
  createRouter,
  Outlet,
} from '@tanstack/react-router'
import { ALL_ADMIN_ITEMS } from './navigation'
import { AdminAuthGate } from './admin-auth-gate'
import { AdminShell } from '@/components/layout/admin-shell'
import { NotFoundPage } from '@/components/layout/not-found'
import { LoginPage } from '@/features/auth/login-page'
import { ForgotPasswordPage, ResetPasswordPage } from '@/features/auth/recovery-pages'
import { PlaceholderPage, AdminRouteGuard } from '@/features/placeholder-page'

// Feature Pages
import { DashboardPage } from '@/features/dashboard/dashboard-page'
import { OrganizationsPage } from '@/features/organizations/organizations-page'
import { ArchivesPage } from '@/features/archives/archives-page'
import { BranchesPage } from '@/features/branches/branches-page'
import { UsersPage } from '@/features/users/users-page'
import { PlansPage } from '@/features/plans/plans-page'
import { SubscriptionsPage } from '@/features/subscriptions/subscriptions-page'
import { PaymentsPage } from '@/features/payments/payments-page'
import { CreditsPage } from '@/features/credits/credits-page'
import { SupportPage } from '@/features/support/support-page'
import { BroadcastsPage } from '@/features/broadcasts/broadcasts-page'
import { NotificationsPage } from '@/features/notifications/notifications-page'
import { JobsPage } from '@/features/jobs/jobs-page'
import { AuditLogsPage } from '@/features/audit-logs/audit-logs-page'
import { AdminsPage } from '@/features/admin-management/admins-page'
import { RolesPage } from '@/features/admin-management/roles-page'
import { FeaturesPage } from '@/features/features/features-page'
import { SettingsPage } from '@/features/settings/settings-page'
import { LegalPage } from '@/features/legal/legal-page'
import { DocsPage } from '@/features/docs/docs-page'
import { BillingCheckoutPage } from '@/features/billing/billing-checkout-page'
import { BillingCallbackPage } from '@/features/billing/billing-callback-page'
import { OverridesPage } from '@/features/overrides/overrides-page'
import { InstalmentsPage } from '@/features/instalments/instalments-page'
import { CmsPagesPage } from '@/features/cms/cms-pages-page'
import { CmsMediaPage } from '@/features/cms/cms-media-page'
import { CmsNavPage } from '@/features/cms/cms-nav-page'
import { CmsSettingsPage } from '@/features/cms/cms-settings-page'
import { CmsAuditLogPage } from '@/features/cms/cms-audit-log-page'
import { CmsArticlesPage } from '@/features/cms/cms-articles-page'
import { CmsArticleTaxonomyPage } from '@/features/cms/cms-article-taxonomy-page'

const PAGE_COMPONENTS: Record<string, React.ComponentType> = {
  '/': DashboardPage,
  '/organizations': OrganizationsPage,
  '/archives': ArchivesPage,
  '/branches': BranchesPage,
  '/users': UsersPage,
  '/plans': PlansPage,
  '/billing/checkout': BillingCheckoutPage,
  '/subscriptions': SubscriptionsPage,
  '/subscription-instalments': InstalmentsPage,
  '/subscription-overrides': OverridesPage,
  '/payments': PaymentsPage,
  '/credits': CreditsPage,
  '/support': SupportPage,
  '/broadcasts': BroadcastsPage,
  '/notifications': NotificationsPage,
  '/jobs': JobsPage,
  '/audit-logs': AuditLogsPage,
  '/admin/admins': AdminsPage,
  '/admin/roles': RolesPage,
  '/features': FeaturesPage,
  '/settings': SettingsPage,
  '/legal': LegalPage,
  '/docs': DocsPage,
  '/website/pages': CmsPagesPage,
  '/website/articles': CmsArticlesPage,
  '/website/article-taxonomy': CmsArticleTaxonomyPage,
  '/website/media': CmsMediaPage,
  '/website/nav': CmsNavPage,
  '/website/settings': CmsSettingsPage,
  '/website/audit-log': CmsAuditLogPage,
}

const root = createRootRoute({
  component: () => <Outlet />,
  notFoundComponent: NotFoundPage,
})

const loginRoute = createRoute({
  getParentRoute: () => root,
  path: 'login',
  validateSearch: (s: Record<string, unknown>): { redirect?: string } => ({
    redirect: typeof s.redirect === 'string' ? s.redirect : undefined,
  }),
  component: function Login() {
    const search = loginRoute.useSearch()
    return <LoginPage redirectUrl={search.redirect} />
  },
})

const forgotRoute = createRoute({
  getParentRoute: () => root,
  path: 'forgot-password',
  component: ForgotPasswordPage,
})

const resetRoute = createRoute({
  getParentRoute: () => root,
  path: 'reset-password',
  validateSearch: (s: Record<string, unknown>): { token?: string } => ({
    token: typeof s.token === 'string' ? s.token : undefined,
  }),
  component: function Reset() {
    const search = resetRoute.useSearch()
    return <ResetPasswordPage token={search.token} />
  },
})

const appRoute = createRoute({
  getParentRoute: () => root,
  id: 'admin-app',
  component: () => (
    <AdminAuthGate>
      <AdminShell />
    </AdminAuthGate>
  ),
})

const dashboardItem = ALL_ADMIN_ITEMS.find((i) => i.path === '/')!
const dashboardRoute = createRoute({
  getParentRoute: () => appRoute,
  path: '/',
  component: () => {
    const Component = PAGE_COMPONENTS['/'] ?? (() => <PlaceholderPage item={dashboardItem} />)
    return (
      <AdminRouteGuard item={dashboardItem}>
        <Component />
      </AdminRouteGuard>
    )
  },
})

const itemRoutes = ALL_ADMIN_ITEMS.filter((i) => i.path !== '/' && !i.path.startsWith('/website/')).map((item) => {
  const Component = PAGE_COMPONENTS[item.path] ?? (() => <PlaceholderPage item={item} />)
  return createRoute({
    getParentRoute: () => appRoute,
    path: item.path.replace(/^\//, ''),
    component: () => (
      <AdminRouteGuard item={item}>
        <Component />
      </AdminRouteGuard>
    ),
  })
})

const billingCallbackRoute = createRoute({
  getParentRoute: () => appRoute,
  path: 'billing/callback',
  component: BillingCallbackPage,
})

// Intermediate /website parent route so multi-segment CMS routes match correctly
const websiteRoute = createRoute({
  getParentRoute: () => appRoute,
  path: 'website',
  component: () => <Outlet />,
})

const websitePagesRoute = createRoute({
  getParentRoute: () => websiteRoute,
  path: 'pages',
  component: () => (
    <AdminRouteGuard item={ALL_ADMIN_ITEMS.find((i) => i.path === '/website/pages')!}>
      <CmsPagesPage />
    </AdminRouteGuard>
  ),
})

const websiteMediaRoute = createRoute({
  getParentRoute: () => websiteRoute,
  path: 'media',
  component: () => (
    <AdminRouteGuard item={ALL_ADMIN_ITEMS.find((i) => i.path === '/website/media')!}>
      <CmsMediaPage />
    </AdminRouteGuard>
  ),
})

const websiteNavRoute = createRoute({
  getParentRoute: () => websiteRoute,
  path: 'nav',
  component: () => (
    <AdminRouteGuard item={ALL_ADMIN_ITEMS.find((i) => i.path === '/website/nav')!}>
      <CmsNavPage />
    </AdminRouteGuard>
  ),
})

const websiteSettingsRoute = createRoute({
  getParentRoute: () => websiteRoute,
  path: 'settings',
  component: () => (
    <AdminRouteGuard item={ALL_ADMIN_ITEMS.find((i) => i.path === '/website/settings')!}>
      <CmsSettingsPage />
    </AdminRouteGuard>
  ),
})

const websiteAuditLogRoute = createRoute({
  getParentRoute: () => websiteRoute,
  path: 'audit-log',
  component: () => (
    <AdminRouteGuard item={ALL_ADMIN_ITEMS.find((i) => i.path === '/website/audit-log')!}>
      <CmsAuditLogPage />
    </AdminRouteGuard>
  ),
})

const websiteArticlesRoute = createRoute({
  getParentRoute: () => websiteRoute,
  path: 'articles',
  component: () => (
    <AdminRouteGuard item={ALL_ADMIN_ITEMS.find((i) => i.path === '/website/articles')!}>
      <CmsArticlesPage />
    </AdminRouteGuard>
  ),
})

const websiteArticleTaxonomyRoute = createRoute({
  getParentRoute: () => websiteRoute,
  path: 'article-taxonomy',
  component: () => (
    <AdminRouteGuard item={ALL_ADMIN_ITEMS.find((i) => i.path === '/website/article-taxonomy')!}>
      <CmsArticleTaxonomyPage />
    </AdminRouteGuard>
  ),
})

const websiteRouteTree = websiteRoute.addChildren([
  websitePagesRoute,
  websiteArticlesRoute,
  websiteArticleTaxonomyRoute,
  websiteMediaRoute,
  websiteNavRoute,
  websiteSettingsRoute,
  websiteAuditLogRoute,
])

const routeTree = root.addChildren([
  loginRoute,
  forgotRoute,
  resetRoute,
  appRoute.addChildren([dashboardRoute, billingCallbackRoute, websiteRouteTree, ...itemRoutes]),
])

export const router = createRouter({
  routeTree,
  defaultPreload: 'intent',
  scrollRestoration: true,
})

declare module '@tanstack/react-router' {
  interface Register {
    router: typeof router
  }
}
