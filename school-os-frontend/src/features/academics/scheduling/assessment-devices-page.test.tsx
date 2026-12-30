import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  getAssessmentCandidateCodePolicy, getAssessmentComputerStatus, listAssessmentCheckIns, listAssessmentComputers,
  updateAssessmentCandidateCodePolicy,
  rotateAssessmentDeviceEnrollmentCode,
  checkInAssessmentCandidate, getAssessmentCandidateIdentityPhoto, manualCheckInAssessmentCandidate,
  previewAssessmentCandidateIdentity, rejectAssessmentCandidateIdentity, releaseAssessmentDeviceAssignment,
  listAssignedInvigilatorCandidates, useMyAssessmentInvigilationSessions,
} from '@/lib/api/assessment-devices'
import {
  listAssessmentSessions, useListAssessments, useListAssessmentCandidates,
} from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { useListVenues } from '@/lib/api/generated/endpoints/venue-controller/venue-controller'
import { AssessmentDevicesPage } from './assessment-devices-page'

const toastPush = vi.hoisted(() => vi.fn())
const permissionSet = vi.hoisted(() => ({ values: ['ASSESSMENT_MANAGE_INVIGILATORS', 'ASSESSMENT_MANAGE_CANDIDATES'] }))
const gateActions = vi.hoisted(() => ({
  arrival: vi.fn(),
  departure: vi.fn(),
  verifyPickup: vi.fn(),
  releasePickup: vi.fn(),
  exceptionalRelease: vi.fn(),
}))

vi.mock('@/stores/toast', () => ({
  useToasts: (selector: (state: { push: typeof toastPush }) => unknown) => selector({ push: toastPush }),
}))
vi.mock('@/lib/api/gate', () => ({
  useRecordGateArrival: () => ({ mutate: gateActions.arrival, mutateAsync: gateActions.arrival, isPending: false }),
  useRecordGateDeparture: () => ({ mutate: gateActions.departure, mutateAsync: gateActions.departure, isPending: false }),
  useVerifyPickupCredential: () => ({ mutateAsync: gateActions.verifyPickup, isPending: false }),
  useReleasePickup: () => ({ mutateAsync: gateActions.releasePickup, isPending: false }),
  useExceptionalReleasePickup: () => ({ mutateAsync: gateActions.exceptionalRelease, isPending: false }),
}))
vi.mock('@/features/shared/actions', () => ({
  useRun: () => async (action: () => Promise<void>) => action(),
}))
vi.mock('@/features/academics/options', () => ({
  useSessionTerm: () => ({
    sessionId: 'session-current',
    termId: 'term-current',
    loading: false,
    error: null,
  }),
}))
vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({
    has: (permission: string) => permissionSet.values.includes(permission),
    hasSchoolWide: (permission: string) => permissionSet.values.includes(permission),
  }),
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
  getAssessmentCandidateIdentityPhoto: vi.fn(),
  previewAssessmentCandidateIdentity: vi.fn(),
  rejectAssessmentCandidateIdentity: vi.fn(),
  getAssessmentCandidateCodePolicy: vi.fn(),
  updateAssessmentCandidateCodePolicy: vi.fn(),
  issueAssessmentCandidateCredential: vi.fn(),
  listAssessmentCheckIns: vi.fn(),
  listAssessmentComputers: vi.fn(),
  rotateAssessmentDeviceEnrollmentCode: vi.fn(),
  recoverAssessmentAssignment: vi.fn(),
  releaseAssessmentDeviceAssignment: vi.fn(),
  updateAssessmentComputerStatus: vi.fn(),
  checkInAssessmentCandidate: vi.fn(),
  manualCheckInAssessmentCandidate: vi.fn(),
  listAssignedInvigilatorCandidates: vi.fn(),
  useMyAssessmentInvigilationSessions: vi.fn(),
}))

const listAssessments = vi.mocked(useListAssessments)
const listCandidates = vi.mocked(useListAssessmentCandidates)
const listSessions = vi.mocked(listAssessmentSessions)
const listVenues = vi.mocked(useListVenues)
const getDeviceStatus = vi.mocked(getAssessmentComputerStatus)
const getCodePolicy = vi.mocked(getAssessmentCandidateCodePolicy)
const updateCodePolicy = vi.mocked(updateAssessmentCandidateCodePolicy)
const listComputers = vi.mocked(listAssessmentComputers)
const rotateEnrollmentCode = vi.mocked(rotateAssessmentDeviceEnrollmentCode)
const getCheckIns = vi.mocked(listAssessmentCheckIns)
const cardCheckIn = vi.mocked(checkInAssessmentCandidate)
const getIdentityPhoto = vi.mocked(getAssessmentCandidateIdentityPhoto)
const previewIdentity = vi.mocked(previewAssessmentCandidateIdentity)
const rejectIdentity = vi.mocked(rejectAssessmentCandidateIdentity)
const releaseDeviceAssignment = vi.mocked(releaseAssessmentDeviceAssignment)
const manualCheckIn = vi.mocked(manualCheckInAssessmentCandidate)
const assignedCandidates = vi.mocked(listAssignedInvigilatorCandidates)
const myInvigilationSessions = vi.mocked(useMyAssessmentInvigilationSessions)

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><AssessmentDevicesPage /></QueryClientProvider>)
}

function successfulQueryResult(
  data: NonNullable<ReturnType<typeof useMyAssessmentInvigilationSessions>['data']>,
): ReturnType<typeof useMyAssessmentInvigilationSessions> {
  return {
    data,
    dataUpdatedAt: 0,
    error: null,
    errorUpdatedAt: 0,
    errorUpdateCount: 0,
    failureCount: 0,
    failureReason: null,
    isError: false,
    isFetched: true,
    isFetchedAfterMount: true,
    isFetching: false,
    isLoading: false,
    isInitialLoading: false,
    isPending: false,
    isLoadingError: false,
    isPaused: false,
    isPlaceholderData: false,
    isRefetchError: false,
    isRefetching: false,
    isStale: false,
    isSuccess: true,
    isEnabled: true,
    refetch: () => new Promise<never>(() => {}),
    status: 'success',
    fetchStatus: 'idle',
  }
}

describe('AssessmentDevicesPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    permissionSet.values = ['ASSESSMENT_MANAGE_INVIGILATORS', 'ASSESSMENT_MANAGE_CANDIDATES']
    myInvigilationSessions.mockReturnValue(successfulQueryResult([]))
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
    getCodePolicy.mockResolvedValue({ format: 'ALPHANUMERIC', length: 6 })
    updateCodePolicy.mockResolvedValue({ format: 'ALPHANUMERIC', length: 6 })
    cardCheckIn.mockResolvedValue({})
    getIdentityPhoto.mockResolvedValue(new Blob())
    previewIdentity.mockResolvedValue({
      candidateId: 'candidate-1',
      studentProfileId: 'student-1',
      studentName: 'Ada Learner',
      admissionNumber: 'ADM-1',
      className: 'Year 7',
      armName: 'Blue',
      branchName: 'Central Campus',
      studentStatus: 'ACTIVE',
      profilePhotoAvailable: false,
      assessmentName: 'Final examination',
      examinationType: 'EXAMINATION',
      academicSessionName: '2026/2027',
      termName: 'First term',
      sittingDate: '2026-12-22',
      startTime: '09:00:00',
      endTime: '10:00:00',
      venueName: 'Exam hall',
      deviceName: 'Lab computer 1',
      deviceCode: 'LAB-01',
      seatLabel: 'A-01',
      idCard: {
        cardVersion: 2,
        studentName: 'Ada Learner',
        admissionNumber: 'ADM-1',
        branchName: 'Central Campus',
        classSectionName: 'Blue',
        schoolName: 'School OS Academy',
        config: {
          layout: 'CLASSIC',
          primaryColor: '#164E63',
          accentColor: '#38BDF8',
          showBranch: true,
          showClass: true,
          returnInstructions: 'Return to the school office.',
        },
      },
    })
    rejectIdentity.mockResolvedValue()
    releaseDeviceAssignment.mockResolvedValue({
      id: 'lease-1',
      computerId: 'computer-1',
      computerCode: 'LAB-01',
      sessionId: 'session-1',
      candidateId: 'candidate-1',
      candidateName: 'Ada Student',
      admissionNumber: 'STU-001',
      status: 'RELEASED',
      assignedAt: '2026-12-22T08:30:00Z',
    })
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

  it('limits managed assessment choices to the current academic session and active term', () => {
    renderPage()

    expect(listAssessments).toHaveBeenCalledWith(
      { academicSessionId: 'session-current', termId: 'term-current' },
      { query: { enabled: true } },
    )
  })

  it('requires an explicit identity-modal confirmation before card check-in', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Sitting' }), 'session-1')
    await user.type(await screen.findByRole('textbox', { name: /Student card QR token/ }), 'A'.repeat(44))

    await user.click(screen.getByRole('button', { name: 'Identify student' }))
    expect(await screen.findByRole('heading', { name: 'Student Identity Verification' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Ada Learner' })).toBeInTheDocument()
    expect(cardCheckIn).not.toHaveBeenCalled()
    const confirm = screen.getByRole('button', { name: 'Confirm check-in' })
    await user.click(confirm)

    expect(previewIdentity).toHaveBeenCalledWith(
      'assessment-1', 'session-1', 'A'.repeat(44),
    )
    await vi.waitFor(() => expect(cardCheckIn).toHaveBeenCalledWith(
      'assessment-1', 'session-1', 'A'.repeat(44), true,
    ))
  })

  it('routes HID scans through the same sitting-scoped identity preview and confirmation flow', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Sitting' }), 'session-1')
    await user.type(await screen.findByRole('textbox', { name: 'Scanner input' }), `SCHOOL-OS-ID:${'B'.repeat(44)}`)
    await user.keyboard('{Enter}')

    expect(await screen.findByRole('heading', { name: 'Student Identity Verification' })).toBeInTheDocument()
    expect(previewIdentity).toHaveBeenCalledWith('assessment-1', 'session-1', 'B'.repeat(44))
    expect(cardCheckIn).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Confirm check-in' }))
    await vi.waitFor(() => expect(cardCheckIn).toHaveBeenCalledWith(
      'assessment-1', 'session-1', 'B'.repeat(44), true,
    ))
  })

  it('keeps examination identity confirmation isolated from Gate movement and pickup actions', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Sitting' }), 'session-1')
    await user.type(await screen.findByRole('textbox', { name: /Student card QR token/ }), 'C'.repeat(44))
    await user.click(screen.getByRole('button', { name: 'Identify student' }))
    await screen.findByRole('heading', { name: 'Student Identity Verification' })
    await user.click(screen.getByRole('button', { name: 'Confirm check-in' }))

    await vi.waitFor(() => expect(cardCheckIn).toHaveBeenCalledWith(
      'assessment-1', 'session-1', 'C'.repeat(44), true,
    ))
    expect(gateActions.arrival).not.toHaveBeenCalled()
    expect(gateActions.departure).not.toHaveBeenCalled()
    expect(gateActions.verifyPickup).not.toHaveBeenCalled()
    expect(gateActions.releasePickup).not.toHaveBeenCalled()
    expect(gateActions.exceptionalRelease).not.toHaveBeenCalled()
  })

  it('rejects a mismatched identity without checking in or issuing candidate credentials', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Sitting' }), 'session-1')
    await user.type(await screen.findByRole('textbox', { name: /Student card QR token/ }), 'A'.repeat(44))
    await user.click(screen.getByRole('button', { name: 'Identify student' }))
    await screen.findByRole('heading', { name: 'Student Identity Verification' })
    await user.click(screen.getByRole('button', { name: 'Reject' }))

    await vi.waitFor(() => expect(rejectIdentity).toHaveBeenCalledWith(
      'assessment-1', 'session-1', 'candidate-1',
    ))
    expect(cardCheckIn).not.toHaveBeenCalled()
    expect(screen.queryByRole('heading', { name: 'Student Identity Verification' })).not.toBeInTheDocument()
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

  it('shows assigned sittings to an invigilator without exposing computer administration', async () => {
    permissionSet.values = []
    myInvigilationSessions.mockReturnValue(successfulQueryResult([{
        assessmentId: 'assessment-1',
        assessmentName: 'Final examination',
        sessionId: 'session-1',
        subjectName: 'Mathematics',
        assessmentDate: '2026-12-22',
        startTime: '09:00:00',
        endTime: '10:00:00',
        venueName: 'Exam hall',
        classSectionNames: ['JSS 1A'],
      }]))
    assignedCandidates.mockResolvedValue([{
      id: 'candidate-1',
      included: true,
      admissionNumber: 'STU-001',
      firstName: 'Ada',
      lastName: 'Student',
    }])
    getDeviceStatus.mockResolvedValue([{
      computerId: 'computer-1',
      code: 'LAB-01',
      displayName: 'Lab computer 1',
      venueId: 'venue-1',
      venueName: 'Exam hall',
      operationalStatus: 'ACTIVE',
      liveStatus: 'AVAILABLE',
      available: true,
    }])

    renderPage()

    expect(await screen.findByRole('combobox', { name: 'Assessment' })).toHaveValue('assessment-1')
    expect(screen.getByRole('combobox', { name: 'Sitting' })).toHaveValue('session-1')
    expect(screen.getByRole('heading', { name: 'Candidate identity check-in' })).toBeInTheDocument()
    expect(await screen.findByRole('heading', { name: /Lab computer 1.*LAB-01/ })).toBeInTheDocument()
    expect(await screen.findByRole('option', { name: /STU-001.*Ada Student/ })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Register a kiosk computer' })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Registered computers' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Change status' })).not.toBeInTheDocument()
    expect(assignedCandidates).toHaveBeenCalledWith('assessment-1', 'session-1')
  })

  it('moves scheduled candidates into checked-in and submitted sections using live statuses', async () => {
    listCandidates.mockReturnValue({
      data: [
        { id: 'candidate-checked', included: true, admissionNumber: 'ADM-1', firstName: 'Ada', lastName: 'Checked' },
        { id: 'candidate-submitted', included: true, admissionNumber: 'ADM-2', firstName: 'Ben', lastName: 'Submitted' },
        { id: 'candidate-available', included: true, admissionNumber: 'ADM-3', firstName: 'Cy', lastName: 'Available' },
      ],
    } as ReturnType<typeof useListAssessmentCandidates>)
    getCheckIns.mockResolvedValue([
      {
        candidateId: 'candidate-checked',
        studentProfileId: 'student-1',
        admissionNumber: 'ADM-1',
        candidateName: 'Ada Checked',
        verificationStatus: 'CHECKED_IN',
        verificationMethod: 'ID_CARD',
        checkedInAt: '2026-12-26T11:00:00Z',
        checkedInBy: 'invigilator-1',
        assessmentTaken: false,
      },
      {
        candidateId: 'candidate-submitted',
        studentProfileId: 'student-2',
        admissionNumber: 'ADM-2',
        candidateName: 'Ben Submitted',
        verificationStatus: 'CHECKED_IN',
        verificationMethod: 'ID_CARD',
        checkedInAt: '2026-12-26T11:01:00Z',
        checkedInBy: 'invigilator-1',
        assessmentTaken: true,
      },
      {
        candidateId: 'candidate-available',
        studentProfileId: 'student-3',
        admissionNumber: 'ADM-3',
        candidateName: 'Cy Available',
        verificationStatus: 'NOT_CHECKED_IN',
        verificationMethod: null,
        checkedInAt: null,
        checkedInBy: null,
        assessmentTaken: false,
      },
    ])
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Sitting' }), 'session-1')

    expect(await screen.findByRole('list', { name: 'Available candidates list' }))
      .toHaveTextContent('ADM-3')
    expect(screen.getByRole('list', { name: 'Available candidates list' }))
      .not.toHaveTextContent('ADM-1')
    expect(screen.getByRole('list', { name: 'Checked in candidates list' }))
      .toHaveTextContent('ADM-1')
    expect(screen.getByRole('list', { name: 'Checked in candidates list' }))
      .not.toHaveTextContent('ADM-2')
    expect(screen.getByRole('list', { name: 'Assessment Taken By list' }))
      .toHaveTextContent('ADM-2')

    const assignmentCandidate = screen.getByRole('combobox', { name: 'Checked-in candidate' })
    expect(within(assignmentCandidate).getByRole('option', { name: /ADM-1/ })).toBeInTheDocument()
    expect(within(assignmentCandidate).queryByRole('option', { name: /ADM-2|ADM-3/ })).not.toBeInTheDocument()
  })

  it('confirms when a one-time kiosk enrollment code is copied', async () => {
    permissionSet.values = ['ASSESSMENT_MANAGE_VENUES']
    listVenues.mockReturnValue({
      data: [{ id: 'venue-1', name: 'Exam hall', isExamVenue: true, isActive: true }],
    } as ReturnType<typeof useListVenues>)
    listComputers.mockResolvedValue([{
      id: 'computer-1',
      code: 'LAB-01',
      displayName: 'Lab computer 1',
      enrolled: false,
      operationalStatus: 'ACTIVE',
      liveStatus: 'AVAILABLE',
    }] as Awaited<ReturnType<typeof listAssessmentComputers>>)
    rotateEnrollmentCode.mockResolvedValue({
      computerId: 'computer-1',
      oneTimeEnrollmentCode: 'enroll-once',
      expiresAt: '2026-12-24T12:00:00Z',
    })
    const user = userEvent.setup()
    const writeText = vi.fn().mockResolvedValue(undefined)
    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText },
    })

    renderPage()

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Venue' }), 'venue-1')
    await user.click(await screen.findByRole('button', { name: 'Re-enroll' }))
    await user.click(await screen.findByRole('button', { name: 'Copy code' }))

    expect(writeText).toHaveBeenCalledWith('enroll-once')
    expect(toastPush).toHaveBeenCalledWith('One-time code copied to clipboard.', 'ok')
  })

  it('lets a school-wide assessment administrator configure numeric-only access codes', async () => {
    permissionSet.values = [
      'ASSESSMENT_MANAGE_VENUES',
      'ASSESSMENT_MANAGE_INVIGILATORS',
      'ASSESSMENT_MANAGE_CANDIDATES',
    ]
    const user = userEvent.setup()
    renderPage()

    const format = await screen.findByRole('combobox', { name: 'Code format' })
    const length = await screen.findByRole('combobox', { name: 'Candidate sign-in code length' })
    await vi.waitFor(() => expect(format).toBeEnabled())
    await user.selectOptions(format, 'NUMERIC')
    await user.selectOptions(length, '8')
    const save = screen.getByRole('button', { name: 'Save code policy' })
    await vi.waitFor(() => expect(save).toBeEnabled())
    await user.click(save)

    await vi.waitFor(() => expect(updateCodePolicy.mock.calls[0]?.[0])
      .toEqual({ format: 'NUMERIC', length: 8 }))
  })

  it('defaults the examination candidate sign-in code length to six characters', async () => {
    permissionSet.values = [
      'ASSESSMENT_MANAGE_VENUES',
      'ASSESSMENT_MANAGE_INVIGILATORS',
    ]
    renderPage()

    expect(await screen.findByRole('combobox', { name: 'Candidate sign-in code length' })).toHaveValue('6')
  })

  it('requires an administrator reason and confirmation before releasing an eligible assignment', async () => {
    permissionSet.values = [
      'ASSESSMENT_MANAGE_VENUES',
      'ASSESSMENT_MANAGE_INVIGILATORS',
      'ASSESSMENT_MANAGE_CANDIDATES',
    ]
    getDeviceStatus.mockResolvedValue([{
      computerId: 'computer-1',
      code: 'LAB-01',
      displayName: 'Lab computer 1',
      venueId: 'venue-1',
      venueName: 'Exam hall',
      operationalStatus: 'ACTIVE',
      liveStatus: 'IN_USE',
      leaseId: 'lease-1',
      sessionId: 'session-1',
      assessmentName: 'Final examination',
      candidateId: 'candidate-1',
      candidateName: 'Ada Student',
      admissionNumber: 'STU-001',
      leaseStatus: 'CREDENTIAL_REDEEMED',
      attemptStatus: null,
      lastHeartbeatAt: '2026-12-22T09:30:00Z',
      available: false,
    }])
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(await screen.findByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Sitting' }), 'session-1')
    await user.click(await screen.findByRole('button', { name: 'Release assignment' }))

    expect(screen.getAllByText('Ada Student · STU-001')).toHaveLength(2)
    const confirm = screen.getByRole('button', { name: 'Confirm release' })
    expect(confirm).toBeDisabled()
    await user.type(screen.getByRole('textbox', { name: /Reason for release/ }), 'Candidate assigned to wrong seat')
    expect(confirm).toBeEnabled()
    await user.click(confirm)

    await vi.waitFor(() => expect(releaseDeviceAssignment).toHaveBeenCalledWith(
      'assessment-1', 'session-1', 'lease-1', 'Candidate assigned to wrong seat',
    ))
  })
})
