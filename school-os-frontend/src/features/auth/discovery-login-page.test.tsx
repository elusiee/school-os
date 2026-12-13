import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { RouterProvider, createMemoryHistory, createRootRoute, createRoute, createRouter } from '@tanstack/react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '@/lib/api/client'
import { scope } from '@/lib/tenant/scope'
import { useAuth } from '@/stores/auth'
import { tokens } from '@/lib/auth/tokens'
import { DiscoveryLoginPage } from './discovery-login-page'

vi.mock('@/lib/recaptcha', () => ({
  getRecaptchaToken: vi.fn(async () => 'captcha-token'),
  isCaptchaFailure: (e: { message: string; status: number | null }) => e.status === 400 && /captcha/i.test(e.message),
}))

type Req = { method?: string; url?: string; baseURL?: string; data?: any; headers: Record<string, string> }

let requests: Req[]
let client: QueryClient

function ok(cfg: InternalAxiosRequestConfig, data: unknown, status = 200) {
  return { data, status, statusText: 'OK', headers: {}, config: cfg }
}
function fail(cfg: InternalAxiosRequestConfig, status: number, data: unknown = { message: 'err' }) {
  return Promise.reject(new AxiosError(String((data as any)?.message ?? 'err'), String(status), cfg, null, { data, status, statusText: String(status), headers: {}, config: cfg }))
}

async function renderPage() {
  const rootRoute = createRootRoute({ component: () => <DiscoveryLoginPage /> })
  const indexRoute = createRoute({ getParentRoute: () => rootRoute, path: '/', component: () => null })
  const registerRoute = createRoute({ getParentRoute: () => rootRoute, path: 'register', component: () => null })
  const schoolRoute = createRoute({ getParentRoute: () => rootRoute, path: '$schoolSlug', component: () => null })
  const forgotRoute = createRoute({ getParentRoute: () => schoolRoute, path: 'forgot-password', component: () => null })
  const router = createRouter({
    routeTree: rootRoute.addChildren([indexRoute, registerRoute, schoolRoute.addChildren([forgotRoute])]),
    history: createMemoryHistory({ initialEntries: ['/'] }),
  })
  await router.load()
  return render(<QueryClientProvider client={client}><RouterProvider router={router} /></QueryClientProvider>)
}

const schoolA = { schoolId: 's1', schoolName: 'Greenfield Academy', schoolSlug: 'greenfield', logoUrl: '/greenfield/api/v1/auth/branding/logo', selectionToken: 'select-a' }
const schoolB = { schoolId: 's2', schoolName: 'Northside High', schoolSlug: 'northside', logoUrl: '/northside/api/v1/auth/branding/logo', selectionToken: 'select-b' }

function installAdapter(handlers: (cfg: InternalAxiosRequestConfig, req: Req) => any) {
  api.defaults.adapter = async (cfg) => {
    const raw = typeof cfg.data === 'string' ? JSON.parse(cfg.data) : cfg.data
    const headers = Object.fromEntries(Object.entries(cfg.headers ?? {}).map(([k, v]) => [k.toLowerCase(), String(v)]))
    const req: Req = { method: cfg.method, url: cfg.url, baseURL: cfg.baseURL, data: raw, headers }
    requests.push(req)
    return handlers(cfg, req)
  }
}

async function startAndVerifyCode(user: ReturnType<typeof userEvent.setup>, email = 'person@example.com') {
  await user.type(screen.getByLabelText(/email/i), email)
  await user.click(screen.getByRole('button', { name: 'Continue' }))
  await screen.findByLabelText(/verification code/i)
  await user.type(screen.getByLabelText(/verification code/i), '123456')
  await user.click(screen.getByRole('button', { name: 'Verify email' }))
}

beforeEach(() => {
  requests = []
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  scope.setSlug(null)
  scope.setBranchId(null)
  tokens.clearAccess()
  sessionStorage.clear()
  localStorage.clear()
  useAuth.setState({ status: 'anonymous', tenantSlug: null, user: null, organizationId: null, assignments: [], error: null, twoFactor: null })
})

describe('DiscoveryLoginPage', () => {
  it('single-school discovery skips selector and goes to password for that school', async () => {
    installAdapter((cfg, req) => {
      if (req.url === '/auth/school-discovery/start') return ok(cfg, { message: 'Code sent.', expiresIn: 600 }, 202)
      if (req.url === '/auth/school-discovery/verify') return ok(cfg, { discoveryToken: 'disc-1', expiresIn: 600 })
      if (req.url === '/auth/school-discovery/schools') return ok(cfg, { schools: [schoolA] })
      if (req.url === '/auth/school-discovery/select') return ok(cfg, { schoolSlug: 'greenfield', schoolName: 'Greenfield Academy' })
      throw new Error(`unmocked ${req.method} ${req.baseURL}${req.url}`)
    })
    const user = userEvent.setup()
    await renderPage()

    await startAndVerifyCode(user)

    expect(await screen.findByText('Sign in to Greenfield Academy')).toBeInTheDocument()
    expect(screen.getByLabelText(/^password/i)).toBeInTheDocument()
    expect(screen.queryByText('Choose the school you want to sign in to.')).not.toBeInTheDocument()
  })

  it('multiple-school discovery displays school selector', async () => {
    installAdapter((cfg, req) => {
      if (req.url === '/auth/school-discovery/start') return ok(cfg, { message: 'Code sent.', expiresIn: 600 }, 202)
      if (req.url === '/auth/school-discovery/verify') return ok(cfg, { discoveryToken: 'disc-2', expiresIn: 600 })
      if (req.url === '/auth/school-discovery/schools') return ok(cfg, { schools: [schoolA, schoolB] })
      throw new Error(`unmocked ${req.method} ${req.baseURL}${req.url}`)
    })
    const user = userEvent.setup()
    await renderPage()

    await startAndVerifyCode(user)

    expect(await screen.findByText('Choose the school you want to sign in to.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Greenfield Academy/i })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Northside High/i })).toBeInTheDocument()
  })

  it('sends discovery token via X-Discovery-Token and never Authorization', async () => {
    installAdapter((cfg, req) => {
      if (req.url === '/auth/school-discovery/start') return ok(cfg, { message: 'Code sent.', expiresIn: 600 }, 202)
      if (req.url === '/auth/school-discovery/verify') return ok(cfg, { discoveryToken: 'disc-secret', expiresIn: 600 })
      if (req.url === '/auth/school-discovery/schools') return ok(cfg, { schools: [schoolA, schoolB] })
      throw new Error(`unmocked ${req.method} ${req.baseURL}${req.url}`)
    })
    const user = userEvent.setup()
    await renderPage()
    await startAndVerifyCode(user)
    await screen.findByText('Choose the school you want to sign in to.')

    const schoolsReq = requests.find((r) => r.url === '/auth/school-discovery/schools')
    expect(schoolsReq?.headers['x-discovery-token']).toBe('disc-secret')
    expect(schoolsReq?.headers['authorization']).toBeUndefined()
  })

  it('restarts safely when discovery token is expired/consumed', async () => {
    installAdapter((cfg, req) => {
      if (req.url === '/auth/school-discovery/start') return ok(cfg, { message: 'Code sent.', expiresIn: 600 }, 202)
      if (req.url === '/auth/school-discovery/verify') return ok(cfg, { discoveryToken: 'disc-expired', expiresIn: 600 })
      if (req.url === '/auth/school-discovery/schools') return fail(cfg, 401, { message: 'Invalid or expired verification details.' })
      throw new Error(`unmocked ${req.method} ${req.baseURL}${req.url}`)
    })
    const user = userEvent.setup()
    await renderPage()
    await startAndVerifyCode(user)

    expect(await screen.findByText('Your sign-in verification expired. Start again to continue.')).toBeInTheDocument()
    expect(screen.getByLabelText(/email/i)).toBeInTheDocument()
    expect(screen.queryByLabelText(/verification code/i)).not.toBeInTheDocument()
  })

  it('authenticates against the selected school exact slug', async () => {
    installAdapter((cfg, req) => {
      if (req.url === '/auth/school-discovery/start') return ok(cfg, { message: 'Code sent.', expiresIn: 600 }, 202)
      if (req.url === '/auth/school-discovery/verify') return ok(cfg, { discoveryToken: 'disc-3', expiresIn: 600 })
      if (req.url === '/auth/school-discovery/schools') return ok(cfg, { schools: [schoolA, schoolB] })
      if (req.url === '/auth/school-discovery/select' && req.data?.schoolId === 's2') return ok(cfg, { schoolSlug: 'northside', schoolName: 'Northside High' })
      if (req.url === '/auth/login') return ok(cfg, { accessToken: 'a1', refreshToken: 'r1', user: { id: 'u1', email: 'person@example.com', organizationId: 'o1', firstName: 'A', lastName: 'B' } })
      throw new Error(`unmocked ${req.method} ${req.baseURL}${req.url} ${JSON.stringify(req.data)}`)
    })
    const user = userEvent.setup()
    await renderPage()
    await startAndVerifyCode(user)
    await screen.findByText('Choose the school you want to sign in to.')
    await user.click(screen.getByRole('button', { name: /Northside High/i }))
    expect(await screen.findByText('Sign in to Northside High')).toBeInTheDocument()

    await user.type(screen.getByLabelText(/^password/i), 'P@ssword123')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    await waitFor(() => expect(requests.some((r) => r.url === '/auth/login')).toBe(true))
    const loginReq = requests.find((r) => r.url === '/auth/login')
    expect(loginReq?.baseURL).toContain('/northside/api/v1')
    expect(loginReq?.baseURL).not.toContain('/greenfield/api/v1')
    expect(scope.getSlug()).toBe('northside')
  })

  it('supports existing 2FA flow after discovery-based selection', async () => {
    installAdapter((cfg, req) => {
      if (req.url === '/auth/school-discovery/start') return ok(cfg, { message: 'Code sent.', expiresIn: 600 }, 202)
      if (req.url === '/auth/school-discovery/verify') return ok(cfg, { discoveryToken: 'disc-4', expiresIn: 600 })
      if (req.url === '/auth/school-discovery/schools') return ok(cfg, { schools: [schoolA] })
      if (req.url === '/auth/school-discovery/select') return ok(cfg, { schoolSlug: 'greenfield', schoolName: 'Greenfield Academy' })
      if (req.url === '/auth/login') return ok(cfg, { requiresTwoFactor: true, challengeToken: 'chal-1', expiresIn: 300 })
      if (req.url === '/auth/2fa/login') return ok(cfg, { accessToken: 'a2', refreshToken: 'r2', user: { id: 'u1', email: 'person@example.com', organizationId: 'o1', firstName: 'A', lastName: 'B' } })
      throw new Error(`unmocked ${req.method} ${req.baseURL}${req.url}`)
    })
    const user = userEvent.setup()
    await renderPage()
    await startAndVerifyCode(user)
    expect(await screen.findByText('Sign in to Greenfield Academy')).toBeInTheDocument()

    await user.type(screen.getByLabelText(/^password/i), 'P@ssword123')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText('Two-step verification')).toBeInTheDocument()
    await user.type(screen.getByLabelText(/verification code/i), '654321')
    await user.click(screen.getByRole('button', { name: 'Verify and sign in' }))

    await waitFor(() => expect(requests.some((r) => r.url === '/auth/2fa/login')).toBe(true))
    const twoFaReq = requests.find((r) => r.url === '/auth/2fa/login')
    expect(twoFaReq?.baseURL).toContain('/greenfield/api/v1')
    expect(twoFaReq?.data).toMatchObject({ challengeToken: 'chal-1', code: '654321' })
  })

  it('preserves existing resend-verification flow on EMAIL_NOT_VERIFIED', async () => {
    installAdapter((cfg, req) => {
      if (req.url === '/auth/school-discovery/start') return ok(cfg, { message: 'Code sent.', expiresIn: 600 }, 202)
      if (req.url === '/auth/school-discovery/verify') return ok(cfg, { discoveryToken: 'disc-5', expiresIn: 600 })
      if (req.url === '/auth/school-discovery/schools') return ok(cfg, { schools: [schoolA] })
      if (req.url === '/auth/school-discovery/select') return ok(cfg, { schoolSlug: 'greenfield', schoolName: 'Greenfield Academy' })
      if (req.url === '/auth/login') return fail(cfg, 403, { message: 'Email not verified', code: 'EMAIL_NOT_VERIFIED' })
      if (req.url === '/auth/resend-verification') return ok(cfg, {})
      throw new Error(`unmocked ${req.method} ${req.baseURL}${req.url}`)
    })
    const user = userEvent.setup()
    await renderPage()
    await startAndVerifyCode(user)
    expect(await screen.findByText('Sign in to Greenfield Academy')).toBeInTheDocument()

    await user.type(screen.getByLabelText(/^password/i), 'P@ssword123')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText(/confirm your school email before signing in/i)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Resend verification email' }))

    await waitFor(() => expect(requests.some((r) => r.url === '/auth/resend-verification')).toBe(true))
    const resend = requests.find((r) => r.url === '/auth/resend-verification')
    expect(resend?.baseURL).toContain('/greenfield/api/v1')
    expect(resend?.data).toMatchObject({ email: 'person@example.com', password: 'P@ssword123' })
  })

  it('skips discovery code on same device when schools were already discovered for the email', async () => {
    localStorage.setItem('aula:discovery', JSON.stringify({
      email: 'person@example.com',
      schools: [{ schoolId: 's1', schoolSlug: 'greenfield', schoolName: 'Greenfield Academy', logoUrl: '' }],
      verifiedAt: new Date().toISOString(),
    }))
    installAdapter((cfg, req) => {
      if (req.url === '/auth/login') return ok(cfg, { accessToken: 'a3', refreshToken: 'r3', user: { id: 'u1', email: 'person@example.com', organizationId: 'o1', firstName: 'A', lastName: 'B' } })
      throw new Error(`unmocked ${req.method} ${req.baseURL}${req.url}`)
    })
    const user = userEvent.setup()
    await renderPage()
    await user.type(await screen.findByLabelText(/^email/i), 'person@example.com')
    await user.click(screen.getByRole('button', { name: 'Continue' }))

    expect(await screen.findByText('Sign in to Greenfield Academy')).toBeInTheDocument()
    expect(requests.some((r) => String(r.url).includes('/school-discovery/'))).toBe(false)

    await user.type(screen.getByLabelText(/^password/i), 'P@ssword123')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    await waitFor(() => expect(requests.some((r) => r.url === '/auth/login')).toBe(true))
    expect((requests.find((r) => r.url === '/auth/login')?.baseURL ?? '')).toContain('/greenfield/api/v1')
  })
})
