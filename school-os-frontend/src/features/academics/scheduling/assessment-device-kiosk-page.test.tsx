import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/lib/api/errors'
import {
  assessmentKioskHeartbeat, enrollAssessmentKiosk, redeemKioskCandidateCredential,
} from '@/lib/api/assessment-devices'
import { AssessmentDeviceKioskPage } from './assessment-device-kiosk-page'

vi.mock('@/lib/api/assessment-devices', () => ({
  assessmentKioskHeartbeat: vi.fn(),
  enrollAssessmentKiosk: vi.fn(),
  redeemKioskCandidateCredential: vi.fn(),
  confirmAssessmentKioskRelease: vi.fn(),
}))

const heartbeat = vi.mocked(assessmentKioskHeartbeat)
const enroll = vi.mocked(enrollAssessmentKiosk)
const redeem = vi.mocked(redeemKioskCandidateCredential)

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><AssessmentDeviceKioskPage /></QueryClientProvider>)
}

describe('AssessmentDeviceKioskPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('enrolls a kiosk after an unauthenticated heartbeat and then shows its ready state', async () => {
    heartbeat
      .mockRejectedValueOnce(new ApiError({ message: 'Not enrolled', status: 401, kind: 'unauthorized' }))
      .mockResolvedValue({
        computerId: 'computer-1',
        computerCode: 'LAB-01',
        displayName: 'Lab computer 1',
        status: 'AVAILABLE',
        serverTime: '2026-12-19T10:00:00Z',
      })
    enroll.mockResolvedValue({
      id: 'computer-1',
      venueId: 'venue-1',
      venueName: 'Exam hall',
      code: 'LAB-01',
      displayName: 'Lab computer 1',
      operationalStatus: 'ACTIVE',
      liveStatus: 'AVAILABLE',
      enrolled: true,
    })

    const user = userEvent.setup()
    renderPage()

    await screen.findByRole('heading', { name: 'Enroll this computer' })
    await user.type(screen.getByRole('textbox', { name: /Enrollment code/ }), 'short-lived-code')
    await user.click(screen.getByRole('button', { name: 'Enroll kiosk' }))

    expect(await screen.findByText('Candidate sign-in')).toBeInTheDocument()
    expect(enroll).toHaveBeenCalledWith('short-lived-code')
    expect(heartbeat).toHaveBeenCalledTimes(2)
    expect(screen.getByText('Lab computer 1 · LAB-01')).toBeInTheDocument()
  })

  it('shows candidate session details only after the one-time code is redeemed', async () => {
    heartbeat.mockResolvedValue({
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      displayName: 'Lab computer 1',
      status: 'AVAILABLE',
      serverTime: '2026-12-19T10:00:00Z',
    })
    redeem.mockResolvedValue({
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      expiresAt: '2026-12-19T12:00:00Z',
    })

    const user = userEvent.setup()
    renderPage()
    await user.type(await screen.findByRole('textbox', { name: /Candidate access code/ }), 'candidate-one-time-code')
    await user.click(screen.getByRole('button', { name: 'Start candidate sign-in' }))

    expect(await screen.findByText('Candidate access verified')).toBeInTheDocument()
    expect(screen.getByText('Session session-1 · candidate candidate-1')).toBeInTheDocument()
    expect(redeem).toHaveBeenCalledWith('candidate-one-time-code')
  })
})
