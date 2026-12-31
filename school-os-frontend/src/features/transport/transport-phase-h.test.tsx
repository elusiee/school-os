import { describe, expect, it, vi, beforeEach } from 'vitest'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { AllocationsTab } from './transport-routes-tabs'
import { ChildBoardingTransportPage } from '@/features/parent/child-boarding-transport-page'
import { api } from '@/lib/api/client'

vi.mock('@/lib/api/client', () => ({
  api: {
    get: vi.fn(),
    post: vi.fn(),
    patch: vi.fn(),
  },
}))

function wrap(ui: React.ReactElement) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={qc}>{ui}</QueryClientProvider>)
}

describe('Phase H — Round-trip allocation builder & Parent portal', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('submits a single ROUND_TRIP request with independent AM and PM routes, stops, and service days', async () => {
    const user = userEvent.setup()
    vi.mocked(api.get).mockImplementation(async (url: string) => {
      if (url === '/transport/allocations') return { data: [] } as any
      if (url === '/transport/routes') {
        return {
          data: [
            { id: 'r-am', code: 'R-AM', name: 'North AM', directionMode: 'AM_ONLY', seatCapacity: 20, status: 'ACTIVE', currentRevisionId: 'rev-am' },
            { id: 'r-pm', code: 'R-PM', name: 'South PM', directionMode: 'PM_ONLY', seatCapacity: 20, status: 'ACTIVE', currentRevisionId: 'rev-pm' },
          ],
        } as any
      }
      if (url === '/students') {
        return { data: { content: [{ id: 'stu-1', firstName: 'Ada', lastName: 'Obi', admissionNumber: 'ADM-1' }] } } as any
      }
      if (url === '/transport/revisions/rev-am/stops') {
        return { data: [{ id: 'st-am-1', stopName: 'North Gate', pickupEligible: true, dropoffEligible: false, active: true }] } as any
      }
      if (url === '/transport/revisions/rev-pm/stops') {
        return { data: [{ id: 'st-pm-1', stopName: 'South Plaza', pickupEligible: false, dropoffEligible: true, active: true }] } as any
      }
      return { data: [] } as any
    })
    vi.mocked(api.post).mockResolvedValue({ data: [] } as any)

    wrap(<AllocationsTab branchId="b-1" canCreate canApprove={false} canOverride={false} onError={vi.fn()} />)

    await waitFor(() => expect(screen.getByRole('option', { name: /Ada Obi/ })).toBeInTheDocument())
    await user.selectOptions(screen.getByLabelText('Student'), 'stu-1')
    await user.selectOptions(screen.getByLabelText('Pattern'), 'ROUND_TRIP')

    // Independent AM leg
    await waitFor(() => expect(screen.getByRole('option', { name: /North AM/ })).toBeInTheDocument())
    await user.selectOptions(screen.getByLabelText('Route'), 'r-am')
    await waitFor(() => expect(screen.getByRole('option', { name: 'North Gate' })).toBeInTheDocument())
    await user.selectOptions(screen.getByLabelText('Pickup stop'), 'st-am-1')
    const monButtons = screen.getAllByRole('button', { name: 'Mon' })
    await user.click(monButtons[0])

    // Independent PM leg
    await waitFor(() => expect(screen.getByRole('option', { name: /South PM/ })).toBeInTheDocument())
    await user.selectOptions(screen.getByLabelText('PM Route'), 'r-pm')
    await waitFor(() => expect(screen.getByRole('option', { name: 'South Plaza' })).toBeInTheDocument())
    await user.selectOptions(screen.getByLabelText('PM Drop-off stop'), 'st-pm-1')
    const friButtons = screen.getAllByRole('button', { name: 'Fri' })
    await user.click(friButtons[1])

    await user.click(screen.getByRole('button', { name: 'Submit round-trip request' }))

    await waitFor(() => expect(api.post).toHaveBeenCalledTimes(1))
    expect(api.post).toHaveBeenCalledWith(
      '/transport/allocations',
      expect.objectContaining({
        studentProfileId: 'stu-1',
        servicePattern: 'ROUND_TRIP',
        legs: [
          expect.objectContaining({ direction: 'AM', routeId: 'r-am', pickupStopId: 'st-am-1', serviceDays: [1] }),
          expect.objectContaining({ direction: 'PM', routeId: 'r-pm', dropoffStopId: 'st-pm-1', serviceDays: [5] }),
        ],
      }),
    )
  })

  it('renders linked-child Hostel and Transport summaries without sensitive welfare/GPS data', async () => {
    vi.mocked(api.get).mockImplementation(async (url: string) => {
      if (url === '/parents/me/children') return { data: [{ id: 'c-1', firstName: 'Tobi', lastName: 'Ade', branchName: 'Main' }] } as any
      if (url === '/parents/me/hostel/children/c-1/summary') {
        return {
          data: {
            studentProfileId: 'c-1',
            allocations: [{ id: 'ha-1', buildingName: 'North Hall', roomNumber: '101', bedLabel: 'B1', status: 'ACTIVE', effectiveStartDate: '2026-09-01', plannedEndDate: null }],
            leaveRequests: [],
          },
        } as any
      }
      if (url === '/parents/me/transport/children/c-1/allocations') {
        return {
          data: [{ id: 'ta-1', routeName: 'East Express', direction: 'AM', servicePattern: 'AM_ONLY', pickupStopName: 'Park Ave', dropoffStopName: null, effectiveFrom: '2026-09-01', effectiveTo: null, temporary: false, status: 'APPROVED', requestedBySource: 'STAFF' }],
        } as any
      }
      if (url === '/parents/me/transport/children/c-1/routes') {
        return {
          data: [{ id: 'pr-1', code: 'R-E1', name: 'East Express', directionMode: 'ROUND_TRIP' }],
        } as any
      }
      if (url === '/parents/me/transport/children/c-1/routes/pr-1/stops') {
        return {
          data: [{ id: 'ps-1', stopSequence: 1, stopName: 'Park Ave', pickupEligible: true, dropoffEligible: true }],
        } as any
      }
      return { data: [] } as any
    })

    wrap(<ChildBoardingTransportPage />)

    await waitFor(() => expect(screen.getByText(/North Hall/)).toBeInTheDocument())
    expect(screen.getByText(/East Express/)).toBeInTheDocument()
    expect(screen.getByText(/Park Ave/)).toBeInTheDocument()
    expect(screen.getByText(/live GPS bus location \(pending D10\)/i)).toBeInTheDocument()

    // Parent can open and submit a linked-child leave request form
    const user = userEvent.setup()
    vi.mocked(api.post).mockResolvedValue({ data: { id: 'lv-1', status: 'PENDING_REVIEW' } } as any)
    await user.click(screen.getByRole('button', { name: /Request leave/i }))
    await user.type(screen.getByLabelText(/Expected departure/i), '2026-10-02T14:00')
    await user.type(screen.getByLabelText(/Expected return/i), '2026-10-04T17:00')
    await user.type(screen.getByLabelText(/Reason/i), 'Family weekend')
    await user.click(screen.getByRole('button', { name: 'Submit leave request' }))
    await waitFor(() => expect(api.post).toHaveBeenCalledWith(
      '/parents/me/hostel/children/c-1/leave-requests',
      expect.objectContaining({ allocationId: 'ha-1', reason: 'Family weekend' }),
    ))

    // Parent can select route & stop safely via parent-authorized lookup endpoints (no raw UUIDs)
    await user.click(screen.getByRole('button', { name: /Request change/i }))
    await waitFor(() => expect(screen.getByRole('option', { name: /East Express \(R-E1\)/ })).toBeInTheDocument())
    await user.selectOptions(screen.getByLabelText(/^Route/i), 'pr-1')
    await waitFor(() => expect(screen.getAllByRole('option', { name: /Park Ave/ }).length).toBeGreaterThan(0))
    await user.selectOptions(screen.getByLabelText('Pickup stop'), 'ps-1')
    await user.click(screen.getByRole('button', { name: 'Submit transport request' }))
    await waitFor(() => expect(api.post).toHaveBeenCalledWith(
      '/parents/me/transport/children/c-1/requests',
      expect.objectContaining({
        studentProfileId: 'c-1',
        legs: [expect.objectContaining({ direction: 'AM', routeId: 'pr-1', pickupStopId: 'ps-1' })],
      }),
    ))
  })
})
