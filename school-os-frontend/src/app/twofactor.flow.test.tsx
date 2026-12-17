import axios, { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { act, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from '@tanstack/react-router'
import { beforeAll, beforeEach, describe, expect, it } from 'vitest'
import { api } from '@/lib/api/client'
import { bootstrapClient } from '@/lib/api/query-client'
import { tokens } from '@/lib/auth/tokens'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { scope } from '@/lib/tenant/scope'
import { activeSubscription, entitledResources } from '@/testing/subscription-fixtures'

const SLUG = 'twofactor-academy'
const assignment = {
  assignmentId: 'a1', role: { id: 'r', name: 'Administrator', systemRole: false },
  scope: { type: 'ORGANIZATION' }, permissions: ['DASHBOARD_VIEW'],
}
const BRANDING = {
  theme: { primaryColor: '#1e3a8a', accentColor: '#f59e0b', secondaryColor: '#10b981', sidebarColor: '#0f172a', backgroundColor: '#f1f5f9' },
  school: { name: 'Twofactor Academy', shortName: 'TA' },
  admissionConfig: { format: '{PREFIX}{SEPARATOR}{YEAR}{SEPARATOR}{SEQ}', prefix: 'TA', separator: '/', paddingLength: 4, enabled: false, sequenceReset: 'YEARLY', currentSequenceCounter: 1 },
}

let seen: { url: string; auth?: string; branch?: string; body?: { email?: string; password?: string; challengeToken?: string; code?: string } }[] = []

const signedIn = (email: string) => ({
  accessToken: 'A2', refreshToken: 'R2',
  user: { id: 'u2', email, firstName: 'Tess', lastName: 'Okafor', organizationId: 'o2', assignments: [assignment] },
})

function backend() {
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const url = cfg.url ?? ''
    seen.push({ url, auth: cfg.headers.get('Authorization') as string | undefined, branch: cfg.headers.get('X-Active-Branch') as string | undefined, body: cfg.data ? JSON.parse(cfg.data) : undefined })
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    if (url === '/public/schools/resolve') return ok({ id: 'o2', name: 'Twofactor Academy', slug: SLUG })
    if (url === '/public/config') return ok({ recaptchaEnabled: false })
    if (url === '/notifications/unread-count') return ok({ count: 0 })
    if (url === '/subscription/current') return ok(activeSubscription)
    if (url === '/subscription/resources') return ok(entitledResources())
    if (url === '/auth/login') {
      const body = JSON.parse(cfg.data)
      if (body.password !== 'correct-horse') {
        throw new AxiosError('bad', undefined, cfg, null, { data: {}, status: 401, statusText: '', headers: {}, config: cfg })
      }
      // Only this account has 2FA. Everyone else keeps the original single-step sign-in.
      return ok(body.email === 'two@school.edu'
        ? { requiresTwoFactor: true, challengeToken: 'CH-1', expiresIn: 300 }
        : signedIn(body.email))
    }
    if (url === '/auth/2fa/login') {
      const body = JSON.parse(cfg.data)
      // A TOTP code or a recovery code, as the backend accepts both.
      if (body.challengeToken === 'CH-1' && (body.code === '123456' || body.code === 'RECOVERY-1')) return ok(signedIn('two@school.edu'))
      throw new AxiosError('bad', undefined, cfg, null, { data: { message: 'The two-factor challenge is invalid or has expired.' }, status: 401, statusText: '', headers: {}, config: cfg })
    }
    if (url === '/branches') return ok([{ id: 'b1', name: 'Main Campus', isDefault: true }])
    if (url === '/dashboard/summary') return ok({ students: 120, users: 14 })
    if (url === '/organizations/me') return ok({ id: 'o2', name: 'Twofactor Academy', slug: SLUG, brandingConfig: BRANDING })
    throw new AxiosError('unmocked ' + url, undefined, cfg, null, { data: {}, status: 404, statusText: '', headers: {}, config: cfg })
  }
}

async function boot(path: string) {
  const { router } = await import('./router')
  const view = render(<QueryClientProvider client={bootstrapClient}><RouterProvider router={router} /></QueryClientProvider>)
  await act(async () => { await new Promise((r) => setTimeout(r, 60)) })
  if (router.state.location.pathname !== path.split('?')[0]) await act(() => router.navigate({ to: path as never, replace: true }))
  return view
}

async function signIn(user: ReturnType<typeof userEvent.setup>) {
  await user.type(await screen.findByLabelText(/email/i), 'two@school.edu')
  await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
  await user.click(screen.getByRole('button', { name: 'Sign in' }))
}

beforeAll(async () => { await import('./router') })

beforeEach(() => {
  seen = []
  sessionStorage.clear(); localStorage.clear()
  tokens.clearAccess(); scope.setSlug(null)
  useAuth.setState({ status: 'idle', tenantSlug: null, user: null, assignments: [], organizationId: null, error: null, twoFactor: null })
  useWorkspace.setState({ activeBranchId: null })
  bootstrapClient.clear()
  scope.setSlug(SLUG)
  useAuth.getState().switchTenant(SLUG)
  backend()
})

describe('two-factor sign-in', () => {
  it('asks for a code and stores no session before the second step', async () => {
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await signIn(user)

    expect(await screen.findByRole('heading', { name: /two-step verification/i })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Verify and sign in' })).toBeInTheDocument()
    expect(tokens.getAccess()).toBeNull()
    expect(sessionStorage.length).toBe(0)
    expect(seen.some((r) => r.url === '/auth/2fa/login')).toBe(false)
  })

  it('treats a wrong code as a dead challenge and returns to the password step', async () => {
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await signIn(user)

    await user.type(await screen.findByLabelText(/verification code/i), '000000')
    await user.click(screen.getByRole('button', { name: 'Verify and sign in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(/did not work|sign in again/i)
    expect(await screen.findByRole('button', { name: 'Sign in' })).toBeInTheDocument()
    expect(tokens.getAccess()).toBeNull()
    expect(useAuth.getState().twoFactor).toBeNull()
  })

  it('accepts a recovery code, completes the session and never sends the challenge as a token', async () => {
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await signIn(user)

    await user.type(await screen.findByLabelText(/verification code/i), 'RECOVERY-1')
    await user.click(screen.getByRole('button', { name: 'Verify and sign in' }))

    await waitFor(() => expect(useAuth.getState().status).toBe('authenticated'))
    expect(tokens.getAccess()).toBe('A2')
    expect(localStorage.getItem(`aula:${SLUG}:session`)).toContain('R2')
    expect(useAuth.getState().twoFactor).toBeNull()

    const challengeCall = seen.find((r) => r.url === '/auth/2fa/login')!
    expect(challengeCall.auth).toBeUndefined()
    expect(challengeCall.branch).toBeUndefined()
    expect(challengeCall.body).toEqual({ challengeToken: 'CH-1', code: 'RECOVERY-1' })
  })

  it('keeps the original single-step sign-in for accounts without 2FA', async () => {
    const user = userEvent.setup()
    await boot(`/${SLUG}/login`)
    await user.type(await screen.findByLabelText(/email/i), 'plain@school.edu')
    await user.type(screen.getByLabelText(/^password/i), 'correct-horse')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    await waitFor(() => expect(useAuth.getState().status).toBe('authenticated'))
    expect(tokens.getAccess()).toBe('A2')
    expect(seen.some((r) => r.url === '/auth/2fa/login')).toBe(false)
  })
})
