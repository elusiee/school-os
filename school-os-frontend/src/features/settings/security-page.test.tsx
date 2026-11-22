import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import { api } from '@/lib/api/client'
import { tokens } from '@/lib/auth/tokens'
import { scope } from '@/lib/tenant/scope'
import { SecurityPage } from './security-page'

let enabled = false
let disabled: { password: string; code: string }[] = []

function backend() {
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const url = cfg.url ?? ''
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    if (url === '/notifications/unread-count') return ok({ count: 0 })
    if (url === '/auth/2fa/status') {
      return ok({
        enabled, pendingEnrollment: false,
        enabledAt: enabled ? '2026-11-18T10:15:30Z' : undefined,
        recoveryCodesRemaining: enabled ? 10 : 0,
        enrollmentRequired: false,
      })
    }
    if (url === '/auth/2fa/setup') {
      return ok({
        secret: 'JBSWY3DPEHPK3PXP',
        otpauthUri: 'otpauth://totp/School%20OS:two%40school.edu?secret=JBSWY3DPEHPK3PXP&issuer=School%20OS',
        issuer: 'School OS', account: 'two@school.edu', expiresIn: 600,
      })
    }
    if (url === '/auth/2fa/confirm') {
      enabled = true
      return ok({ recoveryCodes: ['AAAAA-11111', 'BBBBB-22222'] })
    }
    if (url === '/auth/2fa/disable') {
      disabled.push(JSON.parse(cfg.data))
      enabled = false
      return { data: undefined, status: 204, statusText: 'No Content', headers: {}, config: cfg }
    }
    throw new AxiosError('unmocked ' + url, undefined, cfg, null, { data: {}, status: 404, statusText: '', headers: {}, config: cfg })
  }
}

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><SecurityPage /></QueryClientProvider>)
}

beforeEach(() => {
  enabled = false
  disabled = []
  tokens.clearAccess()
  scope.setSlug('greenfield-academy')
  tokens.setAccess('A1', 'greenfield-academy')
  backend()
})

describe('account security', () => {
  it('sets up 2FA, shows recovery codes once, and will not leave before they are acknowledged', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: /Set up two-factor authentication/ }))

    expect(await screen.findByText(/Can't scan it\?/i)).toBeInTheDocument()
    expect(screen.getByText(/JBSW Y3DP EHPK 3PXP/)).toBeInTheDocument()

    await user.type(screen.getByLabelText(/verification code/i), '123456')
    await user.click(screen.getByRole('button', { name: 'Turn on' }))

    expect(await screen.findByText('AAAAA-11111')).toBeInTheDocument()
    expect(screen.getByText('BBBBB-22222')).toBeInTheDocument()

    const done = screen.getByRole('button', { name: 'Done' })
    expect(done).toBeDisabled()
    await user.click(screen.getByRole('checkbox', { name: /I have saved these codes/ }))
    expect(done).toBeEnabled()
    await user.click(done)

    await waitFor(() => expect(screen.getByText('On')).toBeInTheDocument())
  })

  it('starts a second setup from the QR step, never with the previous recovery codes', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: /Set up two-factor authentication/ }))
    await user.type(await screen.findByLabelText(/verification code/i), '123456')
    await user.click(screen.getByRole('button', { name: 'Turn on' }))
    await user.click(await screen.findByRole('checkbox', { name: /I have saved these codes/ }))
    await user.click(screen.getByRole('button', { name: 'Done' }))

    // Off again, then a fresh setup: the codes from the first run must not reappear.
    await user.click(await screen.findByRole('button', { name: 'Turn off' }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^password/i), 'correct-horse')
    await user.type(within(dialog).getByLabelText(/verification code/i), '654321')
    await user.click(within(dialog).getByRole('button', { name: 'Turn off 2FA' }))
    await waitFor(() => expect(screen.getByText('Off')).toBeInTheDocument())

    await user.click(await screen.findByRole('button', { name: /Set up two-factor authentication/ }))
    expect(await screen.findByText(/Can't scan it\?/i)).toBeInTheDocument()
    expect(screen.queryByText('AAAAA-11111')).not.toBeInTheDocument()
  })

  it('turns 2FA off only after the password and a current code are supplied', async () => {
    enabled = true
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Turn off' }))
    const dialog = await screen.findByRole('dialog')
    await user.type(within(dialog).getByLabelText(/^password/i), 'correct-horse')
    await user.type(within(dialog).getByLabelText(/verification code/i), '654321')
    await user.click(within(dialog).getByRole('button', { name: 'Turn off 2FA' }))

    await waitFor(() => expect(disabled).toEqual([{ password: 'correct-horse', code: '654321' }]))
    await waitFor(() => expect(screen.getByText('Off')).toBeInTheDocument())
  })
})
