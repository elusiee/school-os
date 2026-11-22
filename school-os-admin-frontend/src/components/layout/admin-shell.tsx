import { useState } from 'react'
import { Link, Outlet, useNavigate, useRouterState } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import {
  LogOut,
  Bell,
  Moon,
  PanelLeftClose,
  PanelLeftOpen,
  Sun,
  Monitor,
  KeyRound,
  ShieldCheck,
  ShieldAlert,
  Menu as MenuIcon,
  X,
  Coins,
} from 'lucide-react'
import { ADMIN_NAV, type AdminNavItem } from '@/app/navigation'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { useAdminAuth } from '@/stores/auth'
import { useTheme, type ThemeChoice } from '@/stores/theme'
import { useCurrency, SUPPORTED_CURRENCIES } from '@/stores/currency'
import { getAdminTwoFactorStatus, twoFactorAdminStatusKey } from '@/lib/api/two-factor'
import { useAdminUnreadNotificationCount } from '@/lib/api/admin-notifications'
import { useChangePassword } from '@/lib/api/generated/endpoints/admin-auth-controller/admin-auth-controller'
import { Modal } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import { Field, PasswordInput } from '@/components/ui/primitives'
import { useToasts } from '@/stores/toast'
import { cn, initials } from '@/lib/utils'
import {
  Menu,
  MenuContent,
  MenuItem,
  MenuLabel,
  MenuRadioGroup,
  MenuRadioItem,
  MenuSeparator,
  MenuTrigger,
} from '@/components/ui/dropdown'
import { Toaster } from '@/components/ui/toaster'

function useVisibleNav() {
  const { allows } = useAdminPermissions()
  return ADMIN_NAV.map((g) => ({
    ...g,
    items: g.items.filter((i) => allows(i.rule)),
  })).filter((g) => g.items.length > 0)
}

function NavList({
  onNavigate,
  collapsed = false,
}: {
  onNavigate?: () => void
  collapsed?: boolean
}) {
  const pathname = useRouterState({ select: (s) => s.location.pathname })
  const groups = useVisibleNav()

  const isActive = (item: AdminNavItem) => {
    if (item.path === '/') return pathname === '/'
    return pathname === item.path || pathname.startsWith(`${item.path}/`)
  }

  return (
    <nav aria-label="Administration" className="space-y-6">
      {groups.map((g) => (
        <div key={g.label}>
          <p
            className={cn(
              'px-3 pb-1.5 text-[11px] font-semibold uppercase tracking-wider text-[color:var(--sidebar-ink-2)] opacity-80',
              collapsed && 'sr-only'
            )}
          >
            {g.label}
          </p>
          <ul className="space-y-0.5">
            {g.items.map((i) => {
              const active = isActive(i)
              return (
                <li key={i.path}>
                  <Link
                    to={i.path}
                    onClick={onNavigate}
                    aria-current={active ? 'page' : undefined}
                    title={collapsed ? i.label : undefined}
                    className={cn(
                      'relative flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors',
                      collapsed && 'justify-center',
                      active
                        ? 'bg-[color:var(--sidebar-active-bg)] text-[color:var(--sidebar-active-ink)]'
                        : 'text-[color:var(--sidebar-ink-2)] hover:bg-[color:var(--sidebar-hover)] hover:text-[color:var(--sidebar-ink)]'
                    )}
                  >
                    {active && (
                      <span
                        className="absolute inset-y-1.5 left-0 w-[3px] rounded-full bg-[color:var(--accent)]"
                        aria-hidden
                      />
                    )}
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

export function AdminShell() {
  const [collapsed, setCollapsed] = useState(false)
  const [mobileOpen, setMobileOpen] = useState(false)
  const [changePasswordOpen, setChangePasswordOpen] = useState(false)
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [passwordError, setPasswordError] = useState<string | null>(null)

  const user = useAdminAuth((s) => s.user)
  const logout = useAdminAuth((s) => s.logout)
  const { theme, setTheme } = useTheme()
  const { push: toast } = useToasts()
  const navigate = useNavigate()
  const { currency, setCurrency, symbol } = useCurrency()
  const changePasswordMutation = useChangePassword()
  const unreadCount = useAdminUnreadNotificationCount().data?.count ?? 0

  const twoFactorQuery = useQuery({
    queryKey: twoFactorAdminStatusKey,
    queryFn: getAdminTwoFactorStatus,
    staleTime: 60_000,
  })
  const twoFactorStatus = twoFactorQuery.data
  const showTwoFactorAdvisory = Boolean(twoFactorStatus?.enrollmentRequired && !twoFactorStatus?.enabled)

  const handleChangePassword = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!currentPassword || !newPassword) {
      setPasswordError('Please fill in both current and new password.')
      return
    }
    if (newPassword.length < 8) {
      setPasswordError('New password must be at least 8 characters long.')
      return
    }
    if (newPassword !== confirmPassword) {
      setPasswordError('New passwords do not match.')
      return
    }
    setPasswordError(null)
    try {
      await changePasswordMutation.mutateAsync({
        data: { currentPassword, newPassword },
      })
      toast('Password changed successfully.', 'ok')
      setChangePasswordOpen(false)
      setCurrentPassword('')
      setNewPassword('')
      setConfirmPassword('')
    } catch (err: any) {
      setPasswordError(err?.message ?? 'Failed to change password.')
    }
  }

  return (
    <div className="flex h-screen w-screen overflow-hidden bg-bg text-ink">
      {/* Desktop Sidebar */}
      <aside
        className={cn(
          'hidden flex-col border-r border-line bg-surface transition-[width] duration-200 md:flex',
          collapsed ? 'w-16' : 'w-64'
        )}
      >
        <div className="flex h-16 shrink-0 items-center justify-between border-b border-line px-3">
          <Link
            to="/"
            aria-label="School OS Admin home"
            className={cn('flex min-w-0 items-center gap-2.5', collapsed && 'w-full justify-center')}
          >
            {collapsed ? (
              <>
                <img src="/brand/school-os-mark.svg" alt="School OS" width={120} height={120} className="h-9 w-9 dark:hidden" />
                <img src="/brand/school-os-mark-reversed.svg" alt="School OS" width={120} height={120} className="hidden h-9 w-9 dark:block" />
              </>
            ) : (
              <>
                <img src="/brand/school-os-logo-primary.svg" alt="School OS" width={400} height={280} className="h-11 w-auto dark:hidden" />
                <img src="/brand/school-os-logo-on-dark.svg" alt="School OS" width={400} height={280} className="hidden h-11 w-auto dark:block" />
                <span className="rounded bg-brand-soft px-1.5 py-0.5 text-[10px] font-bold uppercase tracking-wider text-brand">Admin</span>
              </>
            )}
          </Link>
        </div>

        <div className="flex-1 overflow-y-auto px-3 py-4">
          <NavList collapsed={collapsed} />
        </div>

        <div className="border-t border-line p-3">
          <button
            type="button"
            onClick={() => setCollapsed(!collapsed)}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            className="flex h-9 w-full items-center justify-center gap-2 rounded-lg text-xs font-medium text-ink-3 hover:bg-surface-2 hover:text-ink"
          >
            {collapsed ? <PanelLeftOpen className="h-4 w-4" /> : <><PanelLeftClose className="h-4 w-4" /><span>Collapse Sidebar</span></>}
          </button>
        </div>
      </aside>

      {/* Mobile Drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-50 flex md:hidden">
          <div className="fixed inset-0 bg-black/40" onClick={() => setMobileOpen(false)} />
          <div className="relative flex w-72 flex-col bg-surface border-r border-line shadow-xl">
            <div className="flex h-16 items-center justify-between border-b border-line px-4">
              <Link to="/" aria-label="School OS Admin home" className="flex items-center gap-2.5">
                <img src="/brand/school-os-logo-primary.svg" alt="School OS" width={400} height={280} className="h-11 w-auto dark:hidden" />
                <img src="/brand/school-os-logo-on-dark.svg" alt="School OS" width={400} height={280} className="hidden h-11 w-auto dark:block" />
                <span className="rounded bg-brand-soft px-1.5 py-0.5 text-[10px] font-bold uppercase tracking-wider text-brand">Admin</span>
              </Link>
              <button
                type="button"
                onClick={() => setMobileOpen(false)}
                className="rounded-lg p-1.5 text-ink-3 hover:bg-surface-2"
                aria-label="Close navigation"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <div className="flex-1 overflow-y-auto p-4">
              <NavList onNavigate={() => setMobileOpen(false)} />
            </div>
          </div>
        </div>
      )}

      {/* Main Content Area */}
      <div className="flex flex-1 flex-col overflow-hidden">
        {/* Top Header */}
        <header className="flex h-16 shrink-0 items-center justify-between border-b border-line bg-surface px-4 md:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              className="rounded-lg p-2 text-ink-2 hover:bg-surface-2 md:hidden"
              aria-label="Open menu"
            >
              <MenuIcon className="h-5 w-5" />
            </button>
            <Link to="/" aria-label="School OS Admin home" className="flex items-center gap-2">
              <img src="/brand/school-os-mark.svg" alt="School OS" width={120} height={120} className="h-7 w-7 dark:hidden" />
              <img src="/brand/school-os-mark-reversed.svg" alt="School OS" width={120} height={120} className="hidden h-7 w-7 dark:block" />
              <span className="rounded bg-brand-soft px-1.5 py-0.5 text-[10px] font-bold uppercase tracking-wider text-brand">Admin</span>
            </Link>
          </div>

          <div className="flex items-center gap-2">
            <Link
              to={'/notifications' as any}
              aria-label={unreadCount > 0 ? `Notifications, ${unreadCount} unread` : 'Notifications'}
              className="relative flex h-9 w-9 items-center justify-center rounded-lg border border-line bg-surface text-ink-2 hover:bg-surface-2"
            >
              <Bell className="h-[18px] w-[18px]" aria-hidden />
              {unreadCount > 0 && (
                <span
                  aria-hidden
                  className="absolute -right-1 -top-1 flex min-w-[16px] items-center justify-center rounded-full bg-brand px-1 text-[10px] font-bold leading-[16px] text-brand-ink shadow-sm"
                >
                  {unreadCount > 99 ? '99+' : unreadCount}
                </span>
              )}
            </Link>

            {/* Currency Selector */}
            <Menu>
              <MenuTrigger
                className="flex h-9 items-center gap-1.5 rounded-lg border border-line bg-surface px-2.5 text-xs font-semibold text-ink hover:bg-surface-2 transition-colors"
                aria-label="Platform display currency selector"
                title={`Active platform display currency: ${currency}`}
              >
                <span className="font-bold text-brand">{symbol}</span>
                <span>{currency}</span>
              </MenuTrigger>
              <MenuContent>
                <MenuLabel>Display Currency</MenuLabel>
                <MenuRadioGroup
                  value={currency}
                  onValueChange={(v) => {
                    setCurrency(v)
                    toast(`Display currency switched to ${v}.`, 'ok')
                  }}
                >
                  {SUPPORTED_CURRENCIES.map((c) => (
                    <MenuRadioItem key={c.code} value={c.code}>
                      <span className="font-semibold text-brand mr-1">{c.symbol}</span> {c.code} - {c.label}
                    </MenuRadioItem>
                  ))}
                </MenuRadioGroup>
              </MenuContent>
            </Menu>

            {/* Theme Selector */}
            <Menu>
              <MenuTrigger
                className="flex h-9 w-9 items-center justify-center rounded-lg border border-line bg-surface text-ink-2 hover:bg-surface-2"
                aria-label="Theme selector"
              >
                {theme === 'dark' ? <Moon className="h-4 w-4" /> : theme === 'light' ? <Sun className="h-4 w-4" /> : <Monitor className="h-4 w-4" />}
              </MenuTrigger>
              <MenuContent>
                <MenuLabel>Theme</MenuLabel>
                <MenuRadioGroup value={theme} onValueChange={(v) => setTheme(v as ThemeChoice)}>
                  <MenuRadioItem value="light">Light</MenuRadioItem>
                  <MenuRadioItem value="dark">Dark</MenuRadioItem>
                  <MenuRadioItem value="system">System</MenuRadioItem>
                </MenuRadioGroup>
              </MenuContent>
            </Menu>

            {/* Profile Dropdown */}
            <Menu>
              <MenuTrigger
                className="flex items-center gap-2.5 rounded-lg border border-line bg-surface p-1.5 hover:bg-surface-2"
                aria-label="User account menu"
              >
                <div className="flex h-7 w-7 items-center justify-center rounded-md bg-brand text-xs font-semibold text-brand-ink">
                  {initials(user?.firstName, user?.lastName, 'AD')}
                </div>
                <div className="hidden text-left text-xs leading-tight sm:block pr-1">
                  <p className="font-medium text-ink">{user?.firstName ? `${user.firstName} ${user.lastName}` : 'Administrator'}</p>
                  <p className="text-ink-3 max-w-32 truncate">{user?.email}</p>
                </div>
              </MenuTrigger>
              <MenuContent>
                <MenuLabel>Account</MenuLabel>
                <div className="px-2.5 py-1 text-xs text-ink-3">{user?.email}</div>
                <MenuSeparator />
                <MenuItem onClick={() => navigate({ to: '/settings' as any, search: { tab: 'security' } as any })}>
                  <ShieldCheck className="h-4 w-4 text-ink-2" />
                  <span>Security & 2FA</span>
                </MenuItem>
                <MenuItem onClick={() => setChangePasswordOpen(true)}>
                  <KeyRound className="h-4 w-4 text-ink-2" />
                  <span>Change Password</span>
                </MenuItem>
                <MenuItem onClick={() => logout()}>
                  <LogOut className="h-4 w-4 text-danger" />
                  <span className="text-danger">Sign Out</span>
                </MenuItem>
              </MenuContent>
            </Menu>
          </div>
        </header>

        {/* 2FA Mandatory Policy Advisory Banner */}
        {showTwoFactorAdvisory && (
          <div className="flex shrink-0 items-center justify-between gap-3 border-b border-amber-600/30 bg-amber-500/15 px-4 py-2.5 text-xs font-medium text-amber-900 dark:text-amber-200">
            <div className="flex items-center gap-2">
              <ShieldAlert className="h-4 w-4 shrink-0 text-amber-700 dark:text-amber-300" />
              <span>
                <strong>Action Required:</strong> Two-factor authentication (2FA) is required for platform administrators by policy.
              </span>
            </div>
            <Link
              to={'/settings' as any}
              search={{ tab: 'security' } as any}
              className="shrink-0 rounded bg-amber-600 px-2.5 py-1 text-xs font-semibold text-white hover:bg-amber-700 transition-colors"
            >
              Set Up 2FA Now
            </Link>
          </div>
        )}

        {/* Page View Container */}
        <main className="flex-1 overflow-y-auto p-4 md:p-6 lg:p-8">
          <Outlet />
        </main>
      </div>

      {/* Change Password Modal */}
      <Modal
        open={changePasswordOpen}
        onOpenChange={(open) => {
          setChangePasswordOpen(open)
          if (!open) {
            setCurrentPassword('')
            setNewPassword('')
            setConfirmPassword('')
            setPasswordError(null)
          }
        }}
        title="Change Platform Admin Password"
        description="Update your central administrative authentication credentials."
        footer={
          <>
            <Button
              variant="secondary"
              onClick={() => setChangePasswordOpen(false)}
              disabled={changePasswordMutation.isPending}
            >
              Cancel
            </Button>
            <Button
              onClick={handleChangePassword}
              loading={changePasswordMutation.isPending}
            >
              Update Password
            </Button>
          </>
        }
      >
        <form onSubmit={handleChangePassword} className="space-y-4">
          {passwordError && (
            <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
              {passwordError}
            </div>
          )}
          <Field id="currentPassword" label="Current Password" required>
            {(a) => (
              <PasswordInput
                {...a}
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                placeholder="••••••••••••"
                disabled={changePasswordMutation.isPending}
                autoFocus
              />
            )}
          </Field>
          <Field id="newPassword" label="New Password" required hint="Minimum 8 characters">
            {(a) => (
              <PasswordInput
                {...a}
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                placeholder="••••••••••••"
                disabled={changePasswordMutation.isPending}
              />
            )}
          </Field>
          <Field id="confirmPassword" label="Confirm New Password" required>
            {(a) => (
              <PasswordInput
                {...a}
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="••••••••••••"
                disabled={changePasswordMutation.isPending}
              />
            )}
          </Field>
        </form>
      </Modal>

      <Toaster />
    </div>
  )
}

