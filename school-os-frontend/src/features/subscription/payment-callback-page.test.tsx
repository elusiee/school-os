import type { ReactNode } from 'react'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '@/lib/api/client'
import type { AuthorizationAssignment } from '@/lib/api/generated/model'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { scope } from '@/lib/tenant/scope'
import { PaymentCallbackPage } from './payment-callback-page'

vi.mock('@tanstack/react-router', () => ({
  Link: ({ to, children }: { to: string; children: ReactNode }) => <a href={to}>{children}</a>,
}))

let paymentRequests = 0
let verificationRequests = 0
let paymentStatus: 'PENDING' | 'SUCCESS' = 'PENDING'
let client: QueryClient

function setOrganizationPermissions(permissions: string[]) {
  const assignment: AuthorizationAssignment = {
    assignmentId: 'org',
    role: { name: 'SCHOOL_OWNER' },
    scope: { type: 'ORGANIZATION' },
    permissions,
  }
  useAuth.setState({ assignments: [assignment], tenantSlug: 'test-school' })
}

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}

beforeEach(() => {
  useWorkspace.setState({ activeBranchId: 'b1', activeAssignmentId: null })
  setOrganizationPermissions([])
  scope.setSlug('test-school')
  window.history.replaceState({}, '', '/?reference=pay-ref')
  paymentRequests = 0
  verificationRequests = 0
  paymentStatus = 'PENDING'
  client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0, refetchOnWindowFocus: false } } })
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    if (cfg.url === '/subscription/payments') {
      paymentRequests++
      return ok([{ id: 'payment-1', reference: 'pay-ref', status: paymentStatus }])
    }
    if (cfg.url === '/subscription/payments/pay-ref/verify') {
      verificationRequests++
      paymentStatus = 'SUCCESS'
      return ok(null)
    }
    throw new AxiosError(`unmocked ${cfg.url}`, undefined, cfg, null, { data: {}, status: 500, statusText: '', headers: {}, config: cfg })
  }
})

describe('payment callback authorization', () => {
  it('lets update-only organization users request verification without listing payment history', async () => {
    setOrganizationPermissions(['SCHOOL_SETTINGS_UPDATE'])
    render(<PaymentCallbackPage />, { wrapper })

    expect(await screen.findByText(/Verification was requested/)).toBeInTheDocument()
    expect(paymentRequests).toBe(0)
    expect(verificationRequests).toBe(1)
  })

  it('checks pending payments and refreshes the result for an organization viewer and updater', async () => {
    setOrganizationPermissions(['SCHOOL_SETTINGS_VIEW', 'SCHOOL_SETTINGS_UPDATE'])
    render(<PaymentCallbackPage />, { wrapper })

    expect(await screen.findByText('Payment successful')).toBeInTheDocument()
    await waitFor(() => expect(verificationRequests).toBe(1))
    expect(paymentRequests).toBeGreaterThan(1)
  })

  it('shows payment history to an organization viewer without attempting an update', async () => {
    setOrganizationPermissions(['SCHOOL_SETTINGS_VIEW'])
    render(<PaymentCallbackPage />, { wrapper })

    expect(await screen.findByText('Payment is still being confirmed')).toBeInTheDocument()
    expect(paymentRequests).toBe(1)
    expect(verificationRequests).toBe(0)
  })
})
