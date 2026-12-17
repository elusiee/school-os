import type { InternalAxiosRequestConfig } from 'axios'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createMemoryHistory, createRootRoute, createRouter, RouterProvider } from '@tanstack/react-router'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import { api } from '@/lib/api/client'
import { tokens } from '@/lib/auth/tokens'
import { scope } from '@/lib/tenant/scope'
import { useAuth } from '@/stores/auth'
import { BrandProvider } from '@/features/settings/brand-context'
import { ReportCardFeePolicySettings } from '@/features/settings/report-card-fee-policy-settings'
import { ReportCardFeeRestriction } from './report-card-fee-restriction'

let savedPolicies: Array<Record<string, boolean>> = []
let currentPolicy = {
  organizationId: 'org1',
  allowPartPaymentAccess: true,
  allowOwingSchoolFees: true,
  allowOwingOtherFees: true,
  configured: false,
}

function setupBackend(roleName: string, systemRole = roleName === 'SCHOOL_OWNER') {
  api.defaults.adapter = async (cfg: InternalAxiosRequestConfig) => {
    const url = cfg.url ?? ''
    const method = (cfg.method ?? 'get').toLowerCase()
    const ok = (data: unknown) => ({ data, status: 200, statusText: 'OK', headers: {}, config: cfg })
    if (url === '/organizations/me') return ok({ id: 'org1', name: 'Greenfield Academy', slug: 'greenfield' })
    if (url === '/report-card/access-policy' && method === 'get') return ok(currentPolicy)
    if (url === '/report-card/access-policy' && method === 'put') {
      const payload = JSON.parse(cfg.data)
      savedPolicies.push(payload)
      currentPolicy = { ...currentPolicy, ...payload, configured: true }
      return ok(currentPolicy)
    }
    return ok({})
  }
  useAuth.setState({
    status: 'authenticated',
    tenantSlug: 'greenfield',
    organizationId: 'org1',
    assignments: [
      {
        assignmentId: 'assign-1',
        role: { id: 'role-1', name: roleName, systemRole },
        scope: { type: 'ORGANIZATION', resources: [] },
        permissions: ['SCHOOL_SETTINGS_VIEW', 'SCHOOL_SETTINGS_UPDATE'],
      },
    ],
  })
}

function renderWithRouter(ui: React.ReactNode) {
  const root = createRootRoute({ component: () => <BrandProvider>{ui}</BrandProvider> })
  const router = createRouter({ routeTree: root, history: createMemoryHistory({ initialEntries: ['/'] }) })
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={qc}><RouterProvider router={router} /></QueryClientProvider>)
}

beforeEach(() => {
  savedPolicies = []
  currentPolicy = {
    organizationId: 'org1',
    allowPartPaymentAccess: true,
    allowOwingSchoolFees: true,
    allowOwingOtherFees: true,
    configured: false,
  }
  scope.setSlug('greenfield')
  tokens.setAccess('tok', 'greenfield')
  useAuth.getState().switchTenant('greenfield')
})

describe('fee-based report card access UI', () => {
  it('lets School Owner configure all three independent switches and save', async () => {
    setupBackend('SCHOOL_OWNER')
    const user = userEvent.setup()
    renderWithRouter(<ReportCardFeePolicySettings />)

    const partSwitch = await screen.findByRole('switch', { name: /part payment of school fees/i })
    const schoolSwitch = screen.getByRole('switch', { name: /owing school fees/i })
    const otherSwitch = screen.getByRole('switch', { name: /owing other fees/i })

    expect(partSwitch).toBeChecked()
    expect(schoolSwitch).toBeChecked()
    expect(otherSwitch).toBeChecked()

    await user.click(schoolSwitch)
    await user.click(screen.getByRole('button', { name: 'Save access policy' }))

    await waitFor(() => expect(savedPolicies).toHaveLength(1))
    expect(savedPolicies[0]).toEqual({
      allowPartPaymentAccess: true,
      allowOwingSchoolFees: false,
      allowOwingOtherFees: true,
    })
  })

  it('locks policy toggles for non-owner users', async () => {
    setupBackend('SCHOOL_ADMINISTRATOR')
    renderWithRouter(<ReportCardFeePolicySettings />)

    expect(await screen.findByText(/Only the School Owner can modify/i)).toBeInTheDocument()
    expect(await screen.findByRole('switch', { name: /owing school fees/i })).toBeDisabled()
    expect(screen.queryByRole('button', { name: 'Save access policy' })).toBeNull()
  })

  it('does not infer School Owner access from a custom role label', async () => {
    setupBackend('SCHOOL_OWNER', false)
    renderWithRouter(<ReportCardFeePolicySettings />)

    expect(await screen.findByText(/Only the School Owner can modify/i)).toBeInTheDocument()
    expect(await screen.findByRole('switch', { name: /owing school fees/i })).toBeDisabled()
  })

  it('displays student details, blocking fee breakdown, and Pay Outstanding Fees link when restricted', async () => {
    setupBackend('PARENT')
    renderWithRouter(
      <ReportCardFeeRestriction
        decision={{
          canViewReportCard: false,
          accessStatus: 'RESTRICTED',
          restrictionReason: "Your child's academic report is ready, but access is currently restricted because there are unpaid school fees associated with this student.",
          studentProfileId: 'stu-1',
          studentName: 'Ada Obi',
          admissionNumber: 'GFA/2026/001',
          academicSessionId: 'ses-1',
          academicSessionName: '2026/2027',
          termId: 'term-1',
          termName: 'First Term',
          paymentStatus: 'PARTIALLY_PAID',
          totalApplicableFee: 100000,
          amountPaid: 40000,
          outstandingBalance: 60000,
          applicableFeeCategories: ['SCHOOL_FEES'],
          categoryBreakdowns: [
            { feeCategory: 'SCHOOL_FEES', totalAmount: 100000, amountPaid: 40000, balanceDue: 60000, paymentStatus: 'PARTIALLY_PAID', restricting: true },
          ],
          blockingObligations: [
            {
              billId: 'bill-9',
              feeStructureId: 'fee-1',
              feeName: 'Tuition Fee',
              feeCategory: 'SCHOOL_FEES',
              academicSessionName: '2026/2027',
              termName: 'First Term',
              totalAmount: 100000,
              amountPaid: 40000,
              balanceDue: 60000,
              status: 'PARTIALLY_PAID',
            },
          ],
          paymentActionAvailable: true,
        }}
      />,
    )

    expect(await screen.findByText('Report Card Temporarily Unavailable')).toBeInTheDocument()
    expect(screen.getByText('Ada Obi')).toBeInTheDocument()
    expect(screen.getByText('Tuition Fee')).toBeInTheDocument()
    const payLink = screen.getByRole('link', { name: /Pay Outstanding Fees/i })
    expect(payLink.getAttribute('href')).toContain('/greenfield/finance/bills')
    expect(payLink.getAttribute('href')).toContain('studentId=stu-1')
    expect(payLink.getAttribute('href')).toContain('billIds=bill-9')
    expect(payLink.getAttribute('href')).toContain('returnTo=report-cards')
    expect(payLink.getAttribute('href')).toContain('termId=term-1')
  })
})
