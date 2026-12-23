import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  getAssessmentComputerStatus, listAssessmentCheckIns, listAssessmentComputers,
  checkInAssessmentCandidate, manualCheckInAssessmentCandidate,
} from '@/lib/api/assessment-devices'
import {
  listAssessmentSessions, useListAssessments, useListAssessmentCandidates,
} from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { useListVenues } from '@/lib/api/generated/endpoints/venue-controller/venue-controller'
import { AssessmentDevicesPage } from './assessment-devices-page'

vi.mock('@/features/shared/actions', () => ({
  useRun: () => async (action: () => Promise<void>) => action(),
}))
vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({ has: (permission: string) => permission === 'ASSESSMENT_MANAGE_INVIGILATORS' }),
}))
vi.mock('@/lib/api/generated/endpoints/assessment-controller/assessment-controller', () => ({
  listAssessmentSessions: vi.fn(),
  useListAssessments: vi.fn(),
  useListAssessmentCandidates: vi.fn(),
}))
vi.mock('@/lib/api/generated/endpoints/venue-controller/venue-controller', () => ({
  useListVenues: vi.fn(),
}))
vi.mock('@/lib/api/assessment-devices', () => ({
  assignAssessmentCandidate: vi.fn(),
  createAssessmentComputer: vi.fn(),
  getAssessmentComputerStatus: vi.fn(),
  issueAssessmentCandidateCredential: vi.fn(),
  listAssessmentCheckIns: vi.fn(),
  listAssessmentComputers: vi.fn(),
  recoverAssessmentAssignment: vi.fn(),
  updateAssessmentComputerStatus: vi.fn(),
  rotateAssessmentDeviceEnrollmentCode: vi.fn(),
  checkInAssessmentCandidate: vi.fn(),
  manualCheckInAssessmentCandidate: vi.fn(),
}))

const listAssessments = vi.mocked(useListAssessments)
const listCandidates = vi.mocked(useListAssessmentCandidates)
const listSessions = vi.mocked(listAssessmentSessions)
const listVenues = vi.mocked(useListVenues)
const getDeviceStatus = vi.mocked(getAssessmentComputerStatus)
const getCheckIns = vi.mocked(listAssessmentCheckIns)
const cardCheckIn = vi.mocked(checkInAssessmentCandidate)
const manualCheckIn = vi.mocked(manualCheckInAssessmentCandidate)

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><AssessmentDevicesPage /></QueryClientProvider>)
}

describe('AssessmentDevicesPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    listAssessments.mockReturnValue({
      data: [{ id: 'assessment-1', name: 'Final examination' }],
    } as ReturnType<typeof useListAssessments>)
    listCandidates.mockReturnValue({
      data: [],
    } as ReturnType<typeof useListAssessmentCandidates>)
    listVenues.mockReturnValue({
      data: [],
    } as ReturnType<typeof useListVenues>)
    listSessions.mockResolvedValue([{
      id: 'session-1',
      assessmentDate: '2026-12-22',
      startTime: '09:00:00',
      subjectName: 'Mathematics',
      venueName: 'Exam hall',
    }] as Awaited<ReturnType<typeof listAssessmentSessions>>)
    getCheckIns.mockResolvedValue([])
    cardCheckIn.mockResolvedValue({})
    manualCheckIn.mockResolvedValue({})
    getDeviceStatus.mockResolvedValue([{
      computerId: 'computer-1',
      code: 'LAB-01',
      displayName: 'Lab computer 1',
      venueId: 'venue-1',
      venueName: 'Exam hall',
      operationalStatus: 'ACTIVE',
      liveStatus: 'SUBMITTED_PENDING_RELEASE',
      leaseId: 'lease-1',
      sessionId: 'session-1',
      assessmentName: 'Final examination',
      candidateId: 'candidate-1',
      candidateName: 'Ada Student',
      admissionNumber: 'STU-001',
      leaseStatus: 'SUBMITTED_PENDING_RELEASE',
      attemptStatus: 'SUBMITTED',
      lastHeartbeatAt: '2026-12-22T09:30:00Z',
      available: false,
    }])
  })

  it('requires visual confirmation before card check-in', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Sitting' }), 'session-1')
    await user.type(await screen.findByRole('textbox', { name: /Student card QR token/ }), 'A'.repeat(44))

    const confirm = screen.getByRole('button', { name: 'Confirm card check-in' })
    expect(confirm).toBeDisabled()
    await user.click(screen.getByRole('checkbox', { name: /visually confirmed/ }))
    expect(confirm).toBeEnabled()
    await user.click(confirm)

    await vi.waitFor(() => expect(cardCheckIn).toHaveBeenCalledWith(
      'assessment-1', 'session-1', 'A'.repeat(44), true,
    ))
  })

  it('shows the submitted attempt while keeping its computer unavailable pending secure release', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Sitting' }), 'session-1')

    await vi.waitFor(() => expect(getDeviceStatus).toHaveBeenCalled())
    expect(await screen.findByRole('heading', { name: /Lab computer 1.*LAB-01/ })).toBeInTheDocument()
    expect(screen.getByText('Ada Student · STU-001')).toBeInTheDocument()
    expect(screen.getByText('Attempt: submitted')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Assign candidate' })).not.toBeInTheDocument()
    expect(getDeviceStatus).toHaveBeenCalledWith('assessment-1', 'session-1')
  })
})
