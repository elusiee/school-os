import { useState, useEffect, type ReactNode } from 'react'
import { Link, Outlet, useNavigate, useRouterState } from '@tanstack/react-router'
import * as Dialog from '@radix-ui/react-dialog'
import { useQuery } from '@tanstack/react-query'
import { Bell, Building2, Check, ChevronDown, ChevronRight, KeyRound, LogOut, Menu as MenuIcon, Monitor, Moon, PanelLeftClose, PanelLeftOpen, ShieldCheck, Sun, UserRound, Users, X, AlertTriangle, Download } from 'lucide-react'
import { NAV, ALL_ITEMS, itemEntitlements, navItemApplies, navItemModuleAllowed, navItemPermissionAllowed, type NavItem } from '@/app/navigation'
import { useBranches } from '@/app/workspace'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useIsParentPortal } from '@/lib/permissions/use-parent-portal'
import { useAuth } from '@/stores/auth'
import { tokens } from '@/lib/auth/tokens'
import { useTheme, type ThemeChoice } from '@/stores/theme'
import { cn, initials } from '@/lib/utils'
import { useBrand } from '@/features/settings/brand-context'
import { GuideBanner, GuideHost, GuideMenuItem } from '@/features/onboarding/guide-host'
import { Menu, MenuContent, MenuItem, MenuLabel, MenuRadioGroup, MenuRadioItem, MenuSeparator, MenuTrigger } from '@/components/ui/dropdown'
import { Button } from '@/components/ui/button'
import { listTenantExports, cancelTenantDeletion, downloadTenantExport, tenantLifecycleExportsKey } from '@/lib/api/tenant-lifecycle'
import { useToasts } from '@/stores/toast'
import { normalizeError } from '@/lib/api/errors'
import { useUnreadNotificationCount } from '@/lib/api/notifications'
import { useSchoolEntitlements } from '@/lib/api/subscription'
import { useMyAssessmentInvigilationSessions } from '@/lib/api/assessment-devices'
import { useBranchModuleSettings } from '@/lib/api/module-settings'

const to = (slug: string, path: string) => `/${slug}${path}` as never

/** Only a real URL/path is a usable logo source; stray text in the config is not. */
const LOGO_SOURCE = /^(https?:\/\/|\/|\.\/|\.\.\/|data:image\/)|\.(png|jpe?g|gif|svg|webp|avif)(\?.*)?$/i
const schoolLogo = (logo: string | null | undefined) => {
  if (!logo) return null
  const value = logo.trim()
  return LOGO_SOURCE.test(value) ? value : null
}

function useVisibleNav() {
  const { allows } = usePermissions()
  const isParentPortal = useIsParentPortal()
  const entitlements = useSchoolEntitlements()
  const { active } = useBranches()
  const branchModules = useBranchModuleSettings(active?.id, !isParentPortal && !!active?.id)
  const effectiveModules = new Set(
    (branchModules.data ?? []).filter((m) => m.effectiveEnabled).map((m) => m.moduleCode),
  )
  const devicesItem = ALL_ITEMS.find((item) => item.path === '/academics/assessment-devices')
  const hasDeviceManagementPermission = devicesItem ? allows(devicesItem.rule) : false
  const assignedSessions = useMyAssessmentInvigilationSessions(
    !isParentPortal && !hasDeviceManagementPermission,
  )
  const planAllowed = (item: NavItem) => {
    const codes = itemEntitlements(item)
    if (codes.length === 0) return true
    // One organization subscription covers every user of that organization,
    // parents included. Do not gate the UI on individual resource flags while
    // the subscription is active; the backend still enforces its own rules.
    if (entitlements.subscription.isActive) return true
    // Loading or failed entitlement data never reveals a restricted item.
    return entitlements.ready && codes.every((code) => entitlements.allows(code))
  }
  return NAV.map((g) => ({
    ...g,
    items: g.items.filter((i) =>
      navItemPermissionAllowed(
        i,
        isParentPortal,
        allows,
        i.assignedInvigilatorAccess === true && (assignedSessions.data?.length ?? 0) > 0,
      )
      && planAllowed(i)
      && navItemModuleAllowed(i, effectiveModules)),
  })).filter((g) => g.items.length > 0)
}

function NavList({ onNavigate, collapsed = false }: { onNavigate?: () => void; collapsed?: boolean }) {
  const slug = useAuth((s) => s.tenantSlug)!
  const pathname = useRouterState({ select: (s) => s.location.pathname })
  const groups = useVisibleNav()
  const isActive = (i: NavItem) => {
    const full = `/${slug}${i.path}`
    return i.path === '' ? pathname === full || pathname === `${full}/` : pathname === full || pathname.startsWith(`${full}/`)
  }
  return (
    <nav aria-label="Main" className="space-y-6">
      {groups.map((g) => (
        <div key={g.label}>
          <p className={cn('px-3 pb-1.5 text-[11px] font-semibold uppercase tracking-wider text-[color:var(--sidebar-ink-2)] opacity-80', collapsed && 'sr-only')}>{g.label}</p>
          <ul className="space-y-0.5">
            {g.items.map((i) => {
              const active = isActive(i)
              return (
                <li key={i.path}>
                  <Link
                    to={to(slug, i.path)}
                    onClick={onNavigate}
                    aria-current={active ? 'page' : undefined}
                    title={collapsed ? i.label : undefined}
                    className={cn(
                      'relative flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors',
                      collapsed && 'justify-center',
                      active ? 'bg-[color:var(--sidebar-active-bg)] text-[color:var(--sidebar-active-ink)]' : 'text-[color:var(--sidebar-ink-2)] hover:bg-[color:var(--sidebar-hover)] hover:text-[color:var(--sidebar-ink)]',
                    )}
                  >
                    {active && <span className="absolute inset-y-1.5 left-0 w-[3px] rounded-full bg-[color:var(--accent)]" aria-hidden />}
                    <i.icon className="h-[18px] w-[18px] shrink-0" aria-hidden />
                    <span className={cn('truncate', collapsed && 'sr-only')}>{i.label}</span>
                  </Link>
                </li>
              )
            })}
          </ul>
        </div>
      ))}
    </nav>
  )
}

function Brand({ orgName, collapsed = false }: { orgName: string; collapsed?: boolean }) {
  const { brand } = useBrand()
  const showSchool = brand.portal.showSchoolBranding
  const slug = useAuth((s) => s.tenantSlug)
  const subtitle = showSchool ? brand.school.name || orgName : orgName
  const logo = showSchool ? schoolLogo(brand.assets.logo) : null
  const href = slug ? `/${slug}` : '/'
  return (
    <div className={cn('px-3', collapsed && 'flex justify-center px-0')}>
      <Link
        to={href as never}
        aria-label={subtitle ? `School OS — ${subtitle}` : 'School OS'}
        title={collapsed ? subtitle : undefined}
        className={cn('inline-flex shrink-0 items-center', collapsed && 'justify-center')}
      >
        {logo ? (
          <img
            src={logo}
            alt={subtitle ? `${subtitle} logo` : 'School logo'}
            className={collapsed ? 'h-9 w-9 rounded object-contain' : 'h-14 max-w-[180px] object-contain'}
          />
        ) : collapsed ? (
          <>
            <img src="/brand/school-os-mark.svg" alt="School OS" width={120} height={120} className="h-9 w-9 dark:hidden" />
            <img src="/brand/school-os-mark-reversed.svg" alt="School OS" width={120} height={120} className="hidden h-9 w-9 dark:block" />
          </>
        ) : (
          <>
            <img src="/brand/school-os-logo-primary.svg" alt="School OS" width={400} height={280} className="h-14 w-auto dark:hidden" />
            <img src="/brand/school-os-logo-on-dark.svg" alt="School OS" width={400} height={280} className="hidden h-14 w-auto dark:block" />
          </>
        )}
      </Link>
      {!collapsed && <p className="mt-1.5 truncate text-xs text-[color:var(--sidebar-ink-2)]">{subtitle}</p>}
    </div>
  )
}

function BranchSwitcher({ isParentPortal }: { isParentPortal: boolean }) {
  const { branches, active, switchBranch, orgWide } = useBranches()
  if (isParentPortal) {
    return (
      <div className="flex h-9 items-center rounded-lg border border-line bg-surface px-3" title="Your children can attend any campus of this school">
        <span className="flex items-center gap-2">
          <Building2 className="h-4 w-4 text-ink-3" aria-hidden />
          <span className="text-sm font-medium">All campuses</span>
        </span>
      </div>
    )
  }
  if (!active) return null
  const label = (
    <span className="flex items-center gap-2">
      <Building2 className="h-4 w-4 text-ink-3" aria-hidden />
      <span className="max-w-40 truncate text-sm font-medium">{active.name}</span>
    </span>
  )
  if (branches.length < 2) {
    return <div className="flex h-9 items-center rounded-lg border border-line bg-surface px-3" title="Your active branch">{label}</div>
  }
  return (
    <Menu>
      <MenuTrigger className="flex h-9 items-center gap-2 rounded-lg border border-line bg-surface px-3 hover:bg-surface-2" aria-label={`Active branch: ${active.name}. Change branch`}>
        {label}<ChevronDown className="h-4 w-4 text-ink-3" aria-hidden />
      </MenuTrigger>
      <MenuContent>
        <MenuLabel>{orgWide ? 'Switch branch' : 'Your branches'}</MenuLabel>
        {branches.map((b) => (
          <MenuItem key={b.id} onSelect={() => b.id !== active.id && switchBranch(b.id)}>
            <span className="flex-1 truncate">{b.name}</span>
            {b.id === active.id && <Check className="h-4 w-4 text-brand" aria-hidden />}
          </MenuItem>
        ))}
      </MenuContent>
    </Menu>
  )
}

function RoleSwitcher({ isParentPortal }: { isParentPortal: boolean }) {
  const { roles, activeRole, switchRole } = useBranches()
  if (roles.length < 2) return null
  const label = activeRole?.roleName ?? 'All roles'
  return (
    <Menu>
      <MenuTrigger
        className="hidden h-9 items-center gap-2 rounded-lg border border-line bg-surface px-3 hover:bg-surface-2 lg:flex"
        aria-label={`Active role: ${label}. Change role focus`}
      >
        <span className="flex items-center gap-2">
          <KeyRound className="h-4 w-4 text-ink-3" aria-hidden />
          <span className="max-w-32 truncate text-sm font-medium">{label}</span>
        </span>
        <ChevronDown className="h-4 w-4 text-ink-3" aria-hidden />
      </MenuTrigger>
      <MenuContent>
        <MenuLabel>Role focus (this screen only)</MenuLabel>
        <MenuItem onSelect={() => switchRole(null)}>
          <span className="flex-1">All roles</span>
          {!activeRole && <Check className="h-4 w-4 text-brand" aria-hidden />}
        </MenuItem>
        {roles.map((role) => (
          <MenuItem key={role.id} onSelect={() => switchRole(role.id)}>
            <span className="flex flex-1 flex-col">
              <span className="truncate">{role.roleName}</span>
              <span className="text-xs text-ink-3">{role.scopeLabel}</span>
            </span>
            {activeRole?.id === role.id && <Check className="h-4 w-4 text-brand" aria-hidden />}
          </MenuItem>
        ))}
      </MenuContent>
    </Menu>
  )
}

function UserMenu() {
  const user = useAuth((s) => s.user)!
  const logout = useAuth((s) => s.logout)
  const slug = useAuth((s) => s.tenantSlug)!
  const navigate = useNavigate()
  const { choice, set } = useTheme()
  return (
    <Menu>
      <MenuTrigger className="flex h-9 items-center gap-2 rounded-full pl-1 pr-2 hover:bg-surface-2" aria-label="Account menu">
        <span className="flex h-8 w-8 items-center justify-center rounded-full bg-brand text-xs font-semibold text-brand-ink">{initials(user.firstName, user.lastName)}</span>
        <ChevronDown className="h-4 w-4 text-ink-3" aria-hidden />
      </MenuTrigger>
      <MenuContent>
        <div className="px-2.5 py-2">
          <p className="text-sm font-medium text-ink">{user.firstName} {user.lastName}</p>
          <p className="truncate text-xs text-ink-3">{user.email}</p>
        </div>
        <MenuSeparator />
        <MenuLabel>Appearance</MenuLabel>
        <MenuRadioGroup value={choice} onValueChange={(v) => set(v as ThemeChoice)}>
          <MenuRadioItem value="light"><span className="flex items-center gap-2"><Sun className="h-4 w-4" aria-hidden />Light</span></MenuRadioItem>
          <MenuRadioItem value="dark"><span className="flex items-center gap-2"><Moon className="h-4 w-4" aria-hidden />Dark</span></MenuRadioItem>
          <MenuRadioItem value="system"><span className="flex items-center gap-2"><Monitor className="h-4 w-4" aria-hidden />System</span></MenuRadioItem>
        </MenuRadioGroup>
        <MenuSeparator />
        <GuideMenuItem />
        <MenuItem onSelect={() => navigate({ to: to(slug, '/account/profile') })}>
          <UserRound className="h-4 w-4" aria-hidden />My profile
        </MenuItem>
        <MenuItem onSelect={() => navigate({ to: to(slug, '/account/security') })}>
          <ShieldCheck className="h-4 w-4" aria-hidden />Security
        </MenuItem>
        <MenuItem onSelect={async () => { await logout(); navigate({ to: '/login' as never, replace: true }) }}>
          <LogOut className="h-4 w-4" aria-hidden />Sign out
        </MenuItem>
      </MenuContent>
    </Menu>
  )
}

function Breadcrumbs({ orgName }: { orgName: string }) {
  const slug = useAuth((s) => s.tenantSlug)!
  const pathname = useRouterState({ select: (s) => s.location.pathname })
  const isParentPortal = useIsParentPortal()
  const rest = pathname.replace(`/${slug}`, '').replace(/\/$/, '')
  const item = ALL_ITEMS.find((i) => i.path === rest && navItemApplies(i, isParentPortal))
  const crumbs = item && item.path !== '' ? [orgName, item.group, item.label] : [orgName, 'Dashboard']
  return (
    <nav aria-label="Breadcrumb" className="hidden min-w-0 md:block">
      <ol className="flex items-center gap-1.5 text-sm text-ink-3">
        {crumbs.map((c, i) => (
          <li key={`${c}-${i}`} className="flex min-w-0 items-center gap-1.5">
            {i > 0 && <ChevronRight className="h-3.5 w-3.5 shrink-0" aria-hidden />}
            <span className={cn('truncate', i === crumbs.length - 1 && 'font-medium text-ink')} aria-current={i === crumbs.length - 1 ? 'page' : undefined}>{c}</span>
          </li>
        ))}
      </ol>
    </nav>
  )
}

const COLLAPSE_KEY = 'aula:sidebar-collapsed'

function PendingDeletionBanner({ organization, onDownload, onCancel }: { organization: { name?: string | null; deletionScheduledFor?: string | null; deletionReason?: string | null }; onDownload: () => void; onCancel: () => void }) {
  const scheduledFor = organization.deletionScheduledFor ? new Date(organization.deletionScheduledFor).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' }) : '—'
  return (
    <div className="flex shrink-0 items-center justify-between gap-3 border-b border-amber-300/50 bg-amber-50 px-4 py-2.5 text-xs font-medium text-amber-900">
      <div className="flex items-center gap-2 truncate">
        <AlertTriangle className="h-4 w-4 shrink-0 text-amber-600" aria-hidden />
        <span className="font-semibold">Scheduled for deletion on {scheduledFor}</span>
        <span className="ml-1.5 text-amber-700">{organization.deletionReason ?? 'No reason given.'}</span>
      </div>
      <div className="flex items-center gap-1.5">
        <Button variant="secondary" size="sm" onClick={onDownload}><Download className="h-3.5 w-3.5" aria-hidden />Download data</Button>
        <Button variant="secondary" size="sm" onClick={onCancel}>Cancel deletion</Button>
      </div>
    </div>
  )
}

function ImpersonationBanner() {
  const slug = useAuth((s) => s.tenantSlug)
  if (!slug) return null
  const imp = tokens.getImpersonation(slug)
  const [timeLeft, setTimeLeft] = useState<string>('')

  useEffect(() => {
    if (!imp?.exp) return
    const updateCountdown = () => {
      const remainingSec = Math.max(0, Math.floor(imp.exp! - Date.now() / 1000))
      if (remainingSec <= 0) {
        setTimeLeft('Expired')
      } else {
        const m = Math.floor(remainingSec / 60)
        const s = remainingSec % 60
        setTimeLeft(`${m}:${s.toString().padStart(2, '0')}`)
      }
    }
    updateCountdown()
    const timer = setInterval(updateCountdown, 1000)
    return () => clearInterval(timer)
  }, [imp?.exp])

  if (!imp) return null

  const handleExit = () => {
    useAuth.getState().endImpersonation()
    try {
      window.close()
    } catch {
      /* ignore */
    }
    window.location.href = '/'
  }

  return (
    <div className="flex shrink-0 items-center justify-between gap-3 border-b border-amber-600/30 bg-amber-500/15 px-4 py-2 text-xs font-medium text-amber-900 dark:text-amber-200">
      <div className="flex items-center gap-2 truncate">
        <span className="rounded bg-amber-500/25 px-1.5 py-0.5 text-[10px] font-bold uppercase tracking-wider text-amber-800 dark:text-amber-300">
          Impersonation Session
        </span>
        <span className="truncate">
          Logged in as {imp.profile?.email ? <strong className="font-semibold">{imp.profile.email}</strong> : 'tenant user'} on <strong>{slug}</strong>
          {timeLeft && (
            <span className="ml-1.5 font-normal text-amber-800/80 dark:text-amber-300/80">
              (Expires in {timeLeft})
            </span>
          )}.
        </span>
      </div>
      <button
        type="button"
        onClick={handleExit}
        className="shrink-0 rounded bg-amber-600 px-2.5 py-1 text-xs font-semibold text-white hover:bg-amber-700 transition-colors"
      >
        Exit Impersonation
      </button>
    </div>
  )
}

export function AppShell({ children }: { children?: ReactNode }) {
  const slug = useAuth((s) => s.tenantSlug)!
  const [open, setOpen] = useState(false)
  const { brand, organization } = useBrand()
  const [collapsed, setCollapsed] = useState(() => { try { return localStorage.getItem(COLLAPSE_KEY) === '1' } catch { return false } })
  const orgName = organization?.name ?? slug.split('-').map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(' ')
  const { has, hasSchoolWide } = usePermissions()
  const isParentPortal = useIsParentPortal()
  const canViewNotifications = has('NOTIFICATION_VIEW')
  const unreadCount = useUnreadNotificationCount(canViewNotifications).data?.count ?? 0
  const right = brand.layout.sidebar.position === 'right'
  const canCollapse = brand.layout.sidebar.collapsible
  const isCollapsed = canCollapse && collapsed
  const toggle = () => setCollapsed((c) => { try { localStorage.setItem(COLLAPSE_KEY, c ? '0' : '1') } catch { /* ignore */ } return !c })
  const [bannerLoading, setBannerLoading] = useState(false)
  const { data: bannerExports, isPending: bannerExportLoading } = useQuery({
    queryKey: tenantLifecycleExportsKey,
    queryFn: listTenantExports,
    enabled: organization?.lifecycleStatus === 'PENDING_DELETION' && hasSchoolWide('SCHOOL_EXPORT'),
  })
  const readyExport = bannerExports?.find((e) => e.status === 'READY')
  const toast = useToasts((s) => s.push)

  return (
    <div className={cn('flex h-full', right && 'flex-row-reverse')}>
      <a href="#main" className="sr-only focus:not-sr-only focus:absolute focus:left-3 focus:top-3 focus:z-[70] focus:rounded-lg focus:bg-surface focus:px-3 focus:py-2">Skip to content</a>

      <aside
        className={cn('hidden shrink-0 flex-col gap-6 overflow-y-auto bg-[color:var(--sidebar-bg)] py-5 transition-[width] lg:flex', right ? 'border-l' : 'border-r', 'border-[color:var(--sidebar-line)]', isCollapsed ? 'w-[72px]' : 'w-64')}
      >
        <Brand orgName={orgName} collapsed={isCollapsed} />
        <div className="flex-1 px-3"><NavList collapsed={isCollapsed} /></div>
        <div className="space-y-2 px-3">
          {!isCollapsed && brand.school.motto && <p className="px-3 text-xs italic text-[color:var(--sidebar-ink-2)]">{brand.school.motto}</p>}
          {canCollapse && (
            <button
              onClick={toggle} aria-label={isCollapsed ? 'Expand sidebar' : 'Collapse sidebar'} aria-pressed={isCollapsed}
              className="flex w-full items-center justify-center gap-2 rounded-lg px-3 py-2 text-xs font-medium text-[color:var(--sidebar-ink-2)] hover:bg-[color:var(--sidebar-hover)]"
            >
              {isCollapsed ? <PanelLeftOpen className="h-4 w-4" aria-hidden /> : <><PanelLeftClose className="h-4 w-4" aria-hidden />Collapse</>}
            </button>
          )}
        </div>
      </aside>

      <Dialog.Root open={open} onOpenChange={setOpen}>
        <Dialog.Portal>
          <Dialog.Overlay className="fixed inset-0 z-40 bg-black/40 lg:hidden" />
          <Dialog.Content aria-describedby={undefined} className={cn('fixed inset-y-0 z-50 flex w-72 max-w-[85vw] flex-col gap-6 overflow-y-auto bg-[color:var(--sidebar-bg)] py-5 shadow-xl lg:hidden', right ? 'right-0' : 'left-0')}>
            <div className="flex items-center justify-between pr-3">
              <Dialog.Title className="sr-only">Navigation</Dialog.Title>
              <Brand orgName={orgName} />
              <Dialog.Close className="rounded-lg p-2 text-[color:var(--sidebar-ink-2)] hover:bg-[color:var(--sidebar-hover)]" aria-label="Close menu"><X className="h-5 w-5" /></Dialog.Close>
            </div>
            <div className="px-3">
              <RoleSwitcher isParentPortal={isParentPortal} />
            </div>
            <div className="px-3"><NavList onNavigate={() => setOpen(false)} /></div>
          </Dialog.Content>
        </Dialog.Portal>
      </Dialog.Root>

        <div className="flex min-w-0 flex-1 flex-col">
          {organization?.lifecycleStatus === 'PENDING_DELETION' && (
            <PendingDeletionBanner
              organization={organization}
              onDownload={() => { if (readyExport?.id) { setBannerLoading(true); downloadTenantExport(readyExport.id).then(() => { toast('Download started.', 'ok') }).catch((e) => { toast(normalizeError(e).message, 'danger') }).finally(() => setBannerLoading(false)) } else { toast('No ready export yet. Request one in Settings → Danger zone.', 'neutral') } }}
              onCancel={async () => { setBannerLoading(true); try { await cancelTenantDeletion(); toast('Deletion cancelled.', 'ok') } catch (e) { toast(normalizeError(e).message, 'danger') } finally { setBannerLoading(false) } }}
            />
          )}
          <ImpersonationBanner />
        <header className="flex h-14 shrink-0 items-center gap-3 border-b border-line bg-surface px-4">
          <button className="rounded-lg p-2 text-ink-2 hover:bg-surface-2 lg:hidden" aria-label="Open menu" onClick={() => setOpen(true)}><MenuIcon className="h-5 w-5" /></button>
          <Link to={to(slug, '')} aria-label="School OS home" className="shrink-0 lg:hidden">
            <img src="/brand/school-os-mark.svg" alt="School OS" width={120} height={120} className="h-7 w-7 dark:hidden" />
            <img src="/brand/school-os-mark-reversed.svg" alt="School OS" width={120} height={120} className="hidden h-7 w-7 dark:block" />
          </Link>
          <Breadcrumbs orgName={orgName} />
          <div className="ml-auto flex items-center gap-2">
            <BranchSwitcher isParentPortal={isParentPortal} />
            <RoleSwitcher isParentPortal={isParentPortal} />
            {canViewNotifications && (
              <Link
                to={to(slug, '/notifications')}
                aria-label={unreadCount > 0 ? `Notifications, ${unreadCount} unread` : 'Notifications'}
                className="relative flex h-9 w-9 items-center justify-center rounded-lg text-ink-2 hover:bg-surface-2"
              >
                <Bell className="h-[18px] w-[18px]" aria-hidden />
                {unreadCount > 0 && (
                  <span
                    aria-hidden
                    className="absolute -right-0.5 -top-0.5 flex min-w-[16px] items-center justify-center rounded-full bg-brand px-1 text-[10px] font-bold leading-[16px] text-brand-ink shadow-sm"
                  >
                    {unreadCount > 99 ? '99+' : unreadCount}
                  </span>
                )}
              </Link>
            )}
            <UserMenu />
          </div>
        </header>
        <main id="main" tabIndex={-1} className="flex-1 overflow-y-auto p-4 sm:p-6 lg:p-8">
          <div className="mx-auto max-w-6xl"><GuideBanner />{children ?? <Outlet />}</div>
        </main>
        <GuideHost />
      </div>
    </div>
  )
}
