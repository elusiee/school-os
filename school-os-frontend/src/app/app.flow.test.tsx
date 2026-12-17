import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from '@tanstack/react-router'
import { afterEach, beforeAll, beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '@/lib/api/client'
import { bootstrapClient } from '@/lib/api/query-client'
import { tokens } from '@/lib/auth/tokens'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { scope } from '@/lib/tenant/scope'
import { activeSubscription, entitledResources, inactiveSubscription } from '@/testing/subscription-fixtures'
import type { TenantPlanResource } from '@/lib/api/subscription'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'

const SLUG = 'greenfield-academy'
const orgWide = { assignmentId: 'a1', role: { id: 'r', name: 'Whatever it is called', systemRole: false }, scope: { type: 'ORGANIZATION' }, permissions: ['DASHBOARD_VIEW', 'STUDENT_VIEW', 'USER_VIEW'] }
let seen: { url: string; uri?: string; branch?: string; auth?: string; base?: string; body?: unknown }[] = []
let loginPermissions: string[] | null = null
let automaticNumbering = true
const storedBranding = () => ({ ...STORED_BRANDING, admissionConfig: { ...STORED_BRANDING.admissionConfig, enabled: automaticNumbering } })
const defaultPlanResources: TenantPlanResource[] = [
  { code: 'student_bulk_import', name: 'Bulk student import', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: true },
  { code: 'report_generation', name: 'Report generation', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: true },
  { code: 'report_card_generation', name: 'Report card generation', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: true },
  { code: 'asset_upload', name: 'File uploads', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: true },
  { code: 'max_users', name: 'Maximum users', type: 'LIMIT', limit: 100, used: 2, remaining: 98, allowed: true },
  { code: 'max_students', name: 'Maximum students', type: 'LIMIT', limit: 500, used: 10, remaining: 490, allowed: true },
  { code: 'max_branches', name: 'Maximum branches', type: 'LIMIT', limit: 5, used: 1, remaining: 4, allowed: true },
]
let planResources = defaultPlanResources
let subscription = activeSubscription
const STORED_BRANDING = { theme: { primaryColor: '#1e3a8a', accentColor: '#f59e0b', secondaryColor: '#10b981', sidebarColor: '#0f172a', backgroundColor: '#f1f5f9' }, school: { name: 'Greenfield Academy', shortName: 'GA' }, admissionConfig: { format: '{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}', prefix: 'GA', separator: '/', paddingLength: 4, enabled: true, sequenceReset: 'YEARLY', currentSequenceCounter: 41 }, futureFeature: { keepMe: true } }

function backend() {
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const url = cfg.url ?? ''
    seen.push({ url, uri: api.getUri(cfg), base: cfg.baseURL, branch: cfg.headers.get('X-Active-Branch') as string | undefined, auth: cfg.headers.get('Authorization') as string | undefined, body: cfg.data ? JSON.parse(cfg.data) : undefined })
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    if (url === '/public/schools/resolve') return ok({ id: 'o1', name: 'Greenfield Academy', slug: SLUG })
    if (url === '/public/config') return ok({ recaptchaEnabled: false })
    if (url === '/auth/login') {
      const body = JSON.parse(cfg.data)
      if (body.password !== 'correct-horse') throw new AxiosError('bad', undefined, cfg, null, { data: {}, status: 401, statusText: '', headers: {}, config: cfg })
      return ok({ accessToken: 'A1', refreshToken: 'R1', user: { id: 'u1', email: body.email, firstName: 'Ada', lastName: 'Obi', organizationId: 'o1', assignments: [loginPermissions ? { ...orgWide, permissions: loginPermissions } : orgWide] } })
    }
    if (url === '/auth/register') {
      return ok({ schoolSlug: 'greenwich-academy', organizationName: 'Greenwich Academy' })
    }
    if (url === '/branches') return ok([{ id: 'b1', name: 'Main Campus', isDefault: true }, { id: 'b2', name: 'Annex Campus' }])
    if (url === '/dashboard/summary') return ok(cfg.headers.get('X-Active-Branch') === 'b2' ? { students: 45, users: 6 } : { students: 120, users: 14 })
    if (url === '/organizations/me') return ok({ id: 'o1', name: 'Greenfield Academy', slug: SLUG, brandingConfig: storedBranding() })
    if (url === '/notifications/unread-count') return ok({ count: 0 })
    if (url === '/subscription/current') return ok(subscription)
    if (url === '/subscription/resources') return ok(entitledResources(planResources))
    if (url === '/organizations/settings' && cfg.method === 'patch') return ok({ id: 'o1', name: 'Greenfield Academy', slug: SLUG, brandingConfig: JSON.parse(cfg.data).brandingConfig })
    if (url === '/students' && cfg.method === 'post') return ok({ id: 's9', admissionNumber: 'GA/2026/0042' })
    if (url === '/students') return ok({ content: [{ id: 's1', firstName: 'Ada', lastName: 'Obi', admissionNumber: 'GA/2026/0001', gender: 'FEMALE', enrollmentStatus: 'ACTIVE', admissionDate: '2026-09-01' }], page: { totalElements: 1, totalPages: 1, number: 0, size: 20 } })
    if (url === '/students/s1') return ok({ id: 's1', firstName: 'Ada', lastName: 'Obi', admissionNumber: 'GA/2026/0001', gender: 'FEMALE', enrollmentStatus: 'ACTIVE', dateOfBirth: '2012-03-14', admissionDate: '2026-09-01' })
    if (url === '/students/s1/enrollment-history') return ok([{ id: 'h1', transferredAt: '2026-09-01T09:00:00Z', classSection: { id: 'c1', name: 'JSS 2 A' }, academicSession: { id: 'x', name: '2026/2027' } }])
    if (url === '/academics/class-sections') return ok([{ id: 'c1', name: 'JSS 2 A', isActive: true }])
    if (url === '/academic-sessions') return ok([{ id: 'x', name: '2026/2027', isCurrent: true }])
    if (url.startsWith('/academic-sessions/') && url.endsWith('/terms')) return ok([{ id: 't1', name: 'First Term', status: 'ACTIVE', sequence: 1 }])
    throw new AxiosError('unmocked ' + url, undefined, cfg, null, { data: {}, status: 404, statusText: '', headers: {}, config: cfg })
  }
}

async function boot(path: string) {
  const { router } = await import('./router')
  // The router only settles a navigation while a RouterProvider is mounted, so render first.
  const view = render(<QueryClientProvider client={bootstrapClient}><RouterProvider router={router} /></QueryClientProvider>)
  // Let whatever the previous test left on screen finish redirecting before moving on, or the two navigations race.
  await act(async () => { await new Promise((r) => setTimeout(r, 60)) })
  // Navigating to the page the shared router is already on never settles, so only wait when the page changes.
  if (router.state.location.href !== path) await act(() => router.navigate({ to: path as never, replace: true }))
  return view
}

// Load the whole app once, before the first test starts its clock.
beforeAll(async () => { await import('./router') })

beforeEach(() => {
  seen = []
  planResources = defaultPlanResources
  subscription = activeSubscription
  loginPermissions = null
  automaticNumbering = true
  sessionStorage.clear(); localStorage.clear()
  tokens.clearAccess(); scope.setSlug(null)
  useAuth.setState({ status: 'idle', tenantSlug: null, user: null, assignments: [], organizationId: null, error: null, twoFactor: null })
  useWorkspace.setState({ activeBranchId: null })
  bootstrapClient.clear()
  // The router is a singleton shared by every test, so re-apply what entering the school route does.
  scope.setSlug(SLUG)
  useAuth.getState().switchTenant(SLUG)
  backend()
})

describe('sign in to dashboard', () => {
  it('rejects a bad password with a plain message', async () => {
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'wrong')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(/do not match/i)
    expect(tokens.getAccess()).toBeNull()
  })

  it('shows validation before sending anything', async () => {
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.click(await screen.findByRole('button', { name: 'Sign in' }))
    expect(await screen.findByText('Enter your email address')).toBeInTheDocument()
    expect(seen.filter((r) => r.url === '/auth/login')).toHaveLength(0)
  })

  it('confirms a verified school email on the sign-in screen', async () => {
    await boot(`/${SLUG}/login?verified=1`)
    expect(await screen.findByRole('status')).toHaveTextContent('Your school email is confirmed. You can sign in now.')
  })

  it('warns when a confirmation link has expired', async () => {
    await boot(`/${SLUG}/login?verify=expired`)
    expect(await screen.findByRole('alert')).toHaveTextContent(/invalid or has expired/i)
  })

  it('signs in, filters navigation by permission, and switches branch without stale data', async () => {
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    // dashboard for the default branch
    expect(await screen.findByText(/Ada/)).toBeInTheDocument()
    expect(await screen.findByText('120')).toBeInTheDocument()

    // only areas this person has permissions for appear
    const nav = screen.getByRole('navigation', { name: 'Main' })
    expect(within(nav).getByText('Students')).toBeInTheDocument()
    expect(within(nav).getByText('Users')).toBeInTheDocument()
    expect(within(nav).queryByText('Payments & receipts')).toBeNull()
    expect(within(nav).queryByText('Audit history')).toBeNull()

    // every scoped request carried the token and the default branch
    const summaryCall = seen.find((r) => r.url === '/dashboard/summary')!
    expect(summaryCall.branch).toBe('b1')
    expect(summaryCall.auth).toBe('Bearer A1')

    // switch branch: the old numbers go away and the new branch is requested
    await user.click(screen.getByRole('button', { name: /Active branch: Main Campus/ }))
    await user.click(await screen.findByRole('menuitem', { name: /Annex Campus/ }))
    await waitFor(() => expect(screen.queryByText('120')).toBeNull())
    expect(await screen.findByText('45')).toBeInTheDocument()
    expect(seen.filter((r) => r.url === '/dashboard/summary').map((r) => r.branch)).toEqual(['b1', 'b2'])
  })

  it('blocks a screen the user has no permission for, even by direct address', async () => {
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    await screen.findByText('120')
    const { router } = await import('./router')
    await router.navigate({ to: `/${SLUG}/finance/payments` as never })
    expect(await screen.findByText(/don't have access to this page/i)).toBeInTheDocument()
    await router.navigate({ to: `/${SLUG}/staff` as never })
    expect(await screen.findByText(/don't have access to this page/i)).toBeInTheDocument()
    await router.navigate({ to: `/${SLUG}/students` as never })
    expect(await screen.findByRole('heading', { name: 'Students' })).toBeInTheDocument()
  })
})

describe('subscription-aware navigation', () => {
  const permissions = ['DASHBOARD_VIEW', 'STUDENT_VIEW', 'USER_VIEW', 'SCHOOL_SETTINGS_UPDATE', 'SCHOOL_VIEW', 'REPORT_VIEW']

  async function signIn() {
    loginPermissions = [...permissions]
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    await screen.findByText('120')
    return screen.getByRole('navigation', { name: 'Main' })
  }

  it('keeps nav items visible while the organization subscription is active', async () => {
    planResources = [{ code: ENTITLEMENTS.STUDENT_RECORDS, name: 'Student records', type: 'FLAG', limit: null, used: 0, remaining: null, allowed: false }]
    const nav = await signIn()
    await waitFor(() => expect(within(nav).getByText('Subscription & limits')).toBeInTheDocument())
    expect(within(nav).getByText('Students')).toBeInTheDocument()
    expect(within(nav).getByText('Dashboard')).toBeInTheDocument()
    expect(within(nav).getByText('Users')).toBeInTheDocument()
  })

  it('hides restricted items when the subscription is inactive, but keeps ungated and data-owner routes', async () => {
    subscription = inactiveSubscription
    const nav = await signIn()
    await waitFor(() => expect(within(nav).getByText('Subscription & limits')).toBeInTheDocument())
    expect(within(nav).queryByText('Students')).toBeNull()
    expect(within(nav).queryByText('Reports')).toBeNull()
    expect(within(nav).getByText('Organization settings')).toBeInTheDocument()
    expect(within(nav).getByText('Security')).toBeInTheDocument()
  })

  it('shows a subscription restriction when a restricted route is entered directly', async () => {
    subscription = inactiveSubscription
    await signIn()
    const { router } = await import('./router')
    await router.navigate({ to: `/${SLUG}/reports` as never })
    expect(await screen.findByText(/Reports is locked by your plan/i)).toBeInTheDocument()
  })

  it('still shows an RBAC denial when RBAC is the actual reason', async () => {
    await signIn()
    const { router } = await import('./router')
    await router.navigate({ to: `/${SLUG}/finance/payments` as never })
    expect(await screen.findByText(/don't have access to this page/i)).toBeInTheDocument()
  })
})

describe('session', () => {
  it('sends signed-out visitors to the login landing page', async () => {
    await boot(`/${SLUG}/students`)
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Change school' })).toHaveAttribute('href', '/school-finder')
  })
})

describe('permissions on the dashboard', () => {
  it('does not even request the summary without DASHBOARD_VIEW', async () => {
    loginPermissions = ['STUDENT_VIEW']
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(await screen.findByText(/Ada/)).toBeInTheDocument()
    expect(screen.queryByText('120')).toBeNull()
    expect(seen.some((r) => r.url === '/dashboard/summary')).toBe(false)
  })
})

describe('school registration', () => {
  it('registers without a school in the address, then points to the new school sign-in', async () => {
    const user = userEvent.setup()
    scope.setSlug(null)
    await boot('/register')
    await user.type(await screen.findByLabelText(/^School name/), 'Greenwich Academy')
    await user.type(screen.getByLabelText(/^School email/), 'school@example.com')
    await user.type(screen.getByLabelText(/^First name/), 'John')
    await user.type(screen.getByLabelText(/^Last name/), 'Doe')
    await user.type(screen.getAllByLabelText(/^Email/).at(-1)!, 'owner@example.com')
    await user.type(screen.getByLabelText(/^Password/), 'password123')
    await user.click(screen.getByRole('button', { name: 'Create school' }))
    expect(await screen.findByText(/Greenwich Academy was created/)).toBeInTheDocument()
    expect(screen.getByText(/confirmation link to the administrator email/i)).toBeInTheDocument()
    expect(screen.getByText(/Confirm it before signing in/i)).toBeInTheDocument()
    const call = seen.find((r) => r.url === '/auth/register')!
    expect(call.base).toMatch(/\/api\/v1$/)
    expect(call.base).not.toMatch(/greenfield|greenwich/)
    expect(call.auth).toBeUndefined()
    expect(call.body).toMatchObject({ organizationName: 'Greenwich Academy', schoolSlug: 'greenwich-academy', ownerEmail: 'owner@example.com', ownerFirstName: 'John', ownerLastName: 'Doe', ownerPassword: 'password123', email: 'school@example.com' })
    expect(screen.getByRole('link', { name: /Continue to sign in/ })).toHaveAttribute('href', '/greenwich-academy/login')
  })
})

describe('students', () => {
  async function signIn(perms?: string[]) {
    if (perms) loginPermissions = perms
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    await screen.findByText(/Ada/)
    const { router } = await import('./router')
    await act(() => router.navigate({ to: `/${SLUG}/students` as never }))
    return user
  }

  it('lists students and searches with flat query parameters', async () => {
    const user = await signIn(['STUDENT_VIEW'])
    expect(await screen.findAllByText('Ada Obi')).not.toHaveLength(0)
    await user.type(screen.getByLabelText('Search by name or admission number'), 'ada')
    await waitFor(() => expect(seen.some((r) => r.url === '/students' && r.uri?.includes('nameOrId=ada'))).toBe(true), { timeout: 3000 })
    const call = seen.find((r) => r.uri?.includes('nameOrId=ada'))!
    expect(call.uri).not.toContain('criteria')
    expect(call.uri).toContain('page=0')
  })

  it('hides enrolling from someone who can only view', async () => {
    await signIn(['STUDENT_VIEW'])
    await screen.findAllByText('Ada Obi')
    expect(screen.queryByRole('button', { name: /Enroll student/ })).toBeNull()
    expect(screen.queryByRole('button', { name: /Bulk upload/ })).toBeNull()
  })

  it('offers enrolling to someone who may create students, and checks the form first', async () => {
    const user = await signIn(['STUDENT_VIEW', 'STUDENT_CREATE'])
    await user.click(await screen.findByRole('button', { name: /Enroll student/ }))
    await user.click(await screen.findByRole('button', { name: 'Enroll student', hidden: false }).then(() => screen.getAllByRole('button', { name: 'Enroll student' }).at(-1)!))
    expect(await screen.findByText('Enter a first name')).toBeInTheDocument()
    expect(screen.getByText('Enter a date of birth')).toBeInTheDocument()
    expect(seen.some((r) => r.url === '/students' && r.body)).toBe(false)
  })

  it('opens a profile with dates in the school format', async () => {
    const user = await signIn(['STUDENT_VIEW'])
    await user.click((await screen.findAllByText('Ada Obi'))[0])
    expect(await screen.findByText('14/03/2012')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Transfer/ })).toBeNull()
  })

  it('offers a transfer only with both STUDENT_UPDATE and STUDENT_CREATE (the server asks for both)', async () => {
    const user = await signIn(['STUDENT_VIEW', 'STUDENT_UPDATE'])
    await user.click((await screen.findAllByText('Ada Obi'))[0])
    expect(await screen.findByRole('button', { name: /^Edit$/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Transfer/ })).toBeNull()
  })
  it('shows the transfer button once both are held', async () => {
    const user = await signIn(['STUDENT_VIEW', 'STUDENT_UPDATE', 'STUDENT_CREATE'])
    await user.click((await screen.findAllByText('Ada Obi'))[0])
    expect(await screen.findByRole('button', { name: /Transfer/ })).toBeInTheDocument()
  })
})

describe('organization settings', () => {
  async function openSettings(perms: string[]) {
    loginPermissions = perms
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    await screen.findByText(/Ada/)
    const { router } = await import('./router')
    await act(() => router.navigate({ to: `/${SLUG}/admin/organization` as never }))
    return user
  }

  it('applies the school colours to the whole app', async () => {
    await openSettings(['SCHOOL_SETTINGS_VIEW'])
    await screen.findByRole('heading', { name: 'Organization settings' })
    await waitFor(() => expect(document.documentElement.style.getPropertyValue('--brand')).toBe('#1e3a8a'))
    expect(document.documentElement.style.getPropertyValue('--sidebar-bg')).toBe('#0f172a')
  })

  it('shows settings read-only without the update permission', async () => {
    await openSettings(['SCHOOL_SETTINGS_VIEW'])
    expect(await screen.findByText('View only')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Save/ })).toBeNull()
  })

  it('saves the whole branding config, keeping unknown keys and the admission counter', async () => {
    const user = await openSettings(['SCHOOL_SETTINGS_VIEW', 'SCHOOL_SETTINGS_UPDATE'])
    await user.click(await screen.findByRole('tab', { name: 'Appearance' }))
    const hex = await screen.findByLabelText('Main color')
    await user.clear(hex)
    await user.type(hex, '#7c3aed')
    await user.click(await screen.findByRole('button', { name: 'Save changes' }))
    await waitFor(() => expect(seen.some((r) => r.url === '/organizations/settings')).toBe(true))
    expect((seen.find((r) => r.url === '/organizations/settings')!.body as { name: string }).name).toBe('Greenfield Academy')
    const sent = (seen.find((r) => r.url === '/organizations/settings')!.body as { brandingConfig: Record<string, any> }).brandingConfig
    expect(sent.theme.primaryColor).toBe('#7c3aed')
    expect(sent.theme.sidebarColor).toBe('#0f172a')
    expect(sent.futureFeature).toEqual({ keepMe: true })
    expect(sent.admissionConfig.currentSequenceCounter).toBe(41)
    expect(sent.school.name).toBe('Greenfield Academy')
  })

  it('refuses to save a colour that would make the app unreadable', async () => {
    const user = await openSettings(['SCHOOL_SETTINGS_VIEW', 'SCHOOL_SETTINGS_UPDATE'])
    await user.click(await screen.findByRole('tab', { name: 'Appearance' }))
    const hex = await screen.findByLabelText('Main color')
    await user.clear(hex)
    await user.type(hex, '#f1f5f9')
    await user.click(await screen.findByRole('button', { name: 'Save changes' }))
    expect((await screen.findAllByText(/too close to the page background/i)).length).toBeGreaterThan(0)
    expect(seen.some((r) => r.url === '/organizations/settings')).toBe(false)
  })
})

describe('admission numbers', () => {
  async function openEnroll(auto: boolean) {
    automaticNumbering = auto
    loginPermissions = ['STUDENT_VIEW', 'STUDENT_CREATE']
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    await screen.findByText(/Ada/)
    const { router } = await import('./router')
    await act(() => router.navigate({ to: `/${SLUG}/students` as never }))
    await user.click(await screen.findByRole('button', { name: /Enroll student/ }))
    await screen.findByLabelText(/^First name/)
    return user
  }
  const fillStudent = async (user: ReturnType<typeof userEvent.setup>) => {
    await user.type(screen.getByLabelText(/^First name/), 'Chidi')
    await user.type(screen.getByLabelText(/^Last name/), 'Eze')
    await user.type(screen.getByLabelText(/^Date of birth/), '2013-05-02')
    await user.click(screen.getByRole('radio', { name: 'Male' }))
    await waitFor(() => expect(screen.getByLabelText(/^Term/)).toHaveValue('t1'))
  }

  it('automatic: no number to type, and none is sent', async () => {
    const user = await openEnroll(true)
    expect(screen.getByText('Assigned automatically')).toBeInTheDocument()
    expect(screen.queryByLabelText(/^Admission number/)).toBeNull()
    await fillStudent(user)
    await user.click(screen.getAllByRole('button', { name: 'Enroll student' }).at(-1)!)
    await waitFor(() => expect(seen.some((r) => r.url === '/students' && r.body)).toBe(true))
    const body = seen.find((r) => r.url === '/students' && r.body)!.body as Record<string, unknown>
    expect('admissionNumber' in body).toBe(false)
    expect(body).toMatchObject({ firstName: 'Chidi', lastName: 'Eze', gender: 'MALE', termId: 't1' })
  })

  it('manual: a number is required', async () => {
    const user = await openEnroll(false)
    await fillStudent(user)
    await user.click(screen.getAllByRole('button', { name: 'Enroll student' }).at(-1)!)
    expect(await screen.findByText('Enter an admission number')).toBeInTheDocument()
    expect(seen.some((r) => r.url === '/students' && r.body)).toBe(false)
  })

  it('manual: a number already in use is flagged and blocks enrolling', async () => {
    const user = await openEnroll(false)
    await user.type(screen.getByLabelText(/^Admission number/), 'ga/2026/0001')
    expect(await screen.findByText(/Already used by Ada Obi/, undefined, { timeout: 3000 })).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: 'Enroll student' }).at(-1)).toBeDisabled()
  })

  it('manual: a free number is accepted and sent', async () => {
    const user = await openEnroll(false)
    await fillStudent(user)
    await user.type(screen.getByLabelText(/^Admission number/), 'GA/2026/0099')
    expect(await screen.findByText('This number is available.', undefined, { timeout: 3000 })).toBeInTheDocument()
    await user.click(screen.getAllByRole('button', { name: 'Enroll student' }).at(-1)!)
    await waitFor(() => expect(seen.some((r) => r.url === '/students' && r.body)).toBe(true))
    expect((seen.find((r) => r.url === '/students' && r.body)!.body as Record<string, unknown>).admissionNumber).toBe('GA/2026/0099')
  })

  it('bulk upload only takes Excel files', async () => {
    const user = await openEnroll(true)
    await user.keyboard('{Escape}')
    await user.click(await screen.findByRole('button', { name: /Bulk upload/ }))
    const input = (await screen.findByText(/Excel \(\.xlsx or \.xls\), up to 10 MB/)).closest('div')!.parentElement!.querySelector('input[type=file]') as HTMLInputElement
    fireEvent.change(input, { target: { files: [new File(['a,b'], 'students.csv', { type: 'text/csv' })] } })
    expect(await screen.findByText(/Please choose an Excel file/)).toBeInTheDocument()
  })
})

describe('admission settings', () => {
  it('switching to manual hides the automatic settings and keeps them in the saved config', async () => {
    loginPermissions = ['SCHOOL_SETTINGS_VIEW', 'SCHOOL_SETTINGS_UPDATE']
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    await screen.findByText(/Ada/)
    const { router } = await import('./router')
    await act(() => router.navigate({ to: `/${SLUG}/admin/organization` as never }))
    await user.click(await screen.findByRole('tab', { name: 'Admissions' }))
    expect(await screen.findByText('Automatic numbering')).toBeInTheDocument()
    await user.click(screen.getByRole('radio', { name: 'I type each number' }))
    expect(screen.queryByText('Automatic numbering')).toBeNull()
    await user.click(await screen.findByRole('button', { name: 'Save changes' }))
    await waitFor(() => expect(seen.some((r) => r.url === '/organizations/settings')).toBe(true))
    const sent = (seen.find((r) => r.url === '/organizations/settings')!.body as { brandingConfig: Record<string, any> }).brandingConfig
    expect(sent.admissionConfig.enabled).toBe(false)
    expect(sent.admissionConfig.prefix).toBe('GA')
    expect(sent.admissionConfig.currentSequenceCounter).toBe(41)
  })
})

describe('front door (no school is assumed)', () => {
  /** What the school lookup answers: 200 for a school that exists, 404 for one that does not. */
  const lookup = (status: number) => vi.spyOn(axios, 'get').mockImplementation(async () => {
    if (status === 200) return { data: {}, status: 200 } as never
    throw new AxiosError('no', undefined, undefined, null, { data: {}, status, statusText: '', headers: {}, config: {} as never })
  })
  afterEach(() => vi.restoreAllMocks())

  it('shows the login landing page with a find-your-school link (no discovery code)', async () => {
    scope.setSlug(null)
    await boot('/login')
    expect(await screen.findByRole('heading', { name: 'Sign in' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Find your school/i })).toHaveAttribute('href', '/school-finder')
    expect(screen.queryByLabelText(/verification code/i)).toBeNull()
    expect(seen.some((r) => r.url.includes('/school-discovery/'))).toBe(false)
  })

  it('school finder takes a typed school name to that school\'s sign-in', async () => {
    const get = lookup(200)
    const user = userEvent.setup()
    scope.setSlug(null)
    await boot('/school-finder')
    await user.type(await screen.findByLabelText(/^School Name/), 'Greenwich Academy')
    await user.click(screen.getByRole('button', { name: 'Continue' }))
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
    expect(window.location.pathname).toBe('/greenwich-academy/login')
    expect(String(get.mock.calls[0]?.[0])).toMatch(/\/api\/v1\/public\/schools\/resolve$/)
  })

  it('school finder says so when there is no such school, and stays', async () => {
    lookup(404)
    const user = userEvent.setup()
    scope.setSlug(null)
    await boot('/school-finder')
    await user.type(await screen.findByLabelText(/^School Name/), 'nowhere-school')
    await user.click(screen.getByRole('button', { name: 'Continue' }))
    expect(await screen.findByText(/couldn't find a school at "nowhere-school"/)).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Welcome back' })).toBeNull()
  })

  it('school finder asks for an address before looking anything up', async () => {
    const get = lookup(200)
    const user = userEvent.setup()
    scope.setSlug(null)
    await boot('/school-finder')
    await user.click(await screen.findByRole('button', { name: 'Continue' }))
    expect(await screen.findByText("Enter your school's name.")).toBeInTheDocument()
    expect(get).not.toHaveBeenCalled()
  })

  it('school finder offers schools used on this device, and lets one be forgotten', async () => {
    const get = lookup(200)
    localStorage.setItem('aula:schools', JSON.stringify(['greenwich-academy', 'st-marys-college']))
    const user = userEvent.setup()
    scope.setSlug(null)
    await boot('/school-finder')
    const list = await screen.findByRole('region', { name: 'Schools you have used' })
    expect(within(list).getByText('Greenwich Academy')).toBeInTheDocument()
    await user.click(within(list).getByRole('button', { name: 'Forget greenwich-academy' }))
    expect(within(list).queryByText('Greenwich Academy')).toBeNull()
    expect(JSON.parse(localStorage.getItem('aula:schools') ?? '[]')).toEqual(['st-marys-college'])
    await user.click(within(list).getByRole('button', { name: /St Marys College/ }))
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
    expect(window.location.pathname).toBe('/st-marys-college/login')
    expect(get).not.toHaveBeenCalled()
  })

  it('lets someone on a sign-in page change school to school finder', async () => {
    await boot(`/${SLUG}/login`)
    expect(await screen.findByRole('link', { name: 'Change school' })).toHaveAttribute('href', '/school-finder')
  })

  it('normal school login submits directly and calls no discovery endpoint', async () => {
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    await screen.findByText(/Ada/)
    expect(seen.some((r) => r.url === '/auth/login')).toBe(true)
    expect(seen.some((r) => r.url.includes('/school-discovery/'))).toBe(false)
  })

  it('remembers a school once someone has signed in to it', async () => {
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'ada@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))
    await screen.findByText(/Ada/)
    expect(JSON.parse(localStorage.getItem('aula:schools') ?? '[]')).toEqual([SLUG])
  })
})
