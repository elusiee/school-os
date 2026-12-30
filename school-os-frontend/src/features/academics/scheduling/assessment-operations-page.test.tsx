import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  getAssessmentAttendance, getAssessmentAttemptOperations, getAssessmentIncidents,
  getAssessmentOperationsSummary, getAssessmentQuestionAnalytics, recordAssessmentAttendance,
  recordAssessmentIncident, resetAssessmentAttempt,
} from '@/lib/api/assessment-operations'
import {
  listAssessmentSessions, useListAssessments,
} from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { AssessmentOperationsPage } from './assessment-operations-page'

const permissionState = vi.hoisted(() => ({ granted: new Set<string>() }))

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
  usePermissions: () => ({ has: (permission: string) => permissionState.granted.has(permission) }),
}))
vi.mock('@/lib/api/generated/endpoints/assessment-controller/assessment-controller', () => ({
  listAssessmentSessions: vi.fn(),
  useListAssessments: vi.fn(),
}))
vi.mock('@/lib/api/assessment-operations', () => ({
  downloadAssessmentCsv: vi.fn(),
  getAssessmentAttendance: vi.fn(),
  getAssessmentIncidents: vi.fn(),
  getAssessmentOperationsSummary: vi.fn(),
  getAssessmentQuestionAnalytics: vi.fn(),
  getAssessmentAttemptOperations: vi.fn(),
  getAssessmentAttemptEvents: vi.fn(),
  recordAssessmentAttendance: vi.fn(),
  recordAssessmentIncident: vi.fn(),
  resetAssessmentAttempt: vi.fn(),
  resolveAssessmentIncident: vi.fn(),
}))

const listAssessments = vi.mocked(useListAssessments)
const listSessions = vi.mocked(listAssessmentSessions)
const getAttendance = vi.mocked(getAssessmentAttendance)
const getSummary = vi.mocked(getAssessmentOperationsSummary)
const getAnalytics = vi.mocked(getAssessmentQuestionAnalytics)
const getIncidents = vi.mocked(getAssessmentIncidents)
const getAttempts = vi.mocked(getAssessmentAttemptOperations)
const saveAttendance = vi.mocked(recordAssessmentAttendance)
const createIncident = vi.mocked(recordAssessmentIncident)
const resetAttempt = vi.mocked(resetAssessmentAttempt)

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><AssessmentOperationsPage /></QueryClientProvider>)
}

describe('AssessmentOperationsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    permissionState.granted = new Set([
      'ASSESSMENT_MANAGE_INVIGILATORS', 'ASSESSMENT_CONFIG_MANAGE',
      'ASSESSMENT_ATTEMPT_RESET', 'ASSESSMENT_VIEW',
    ])
    listAssessments.mockReturnValue({
      data: [{ id: 'assessment-1', name: 'Final examination' }],
    } as ReturnType<typeof useListAssessments>)
    listSessions.mockResolvedValue([{
      id: 'session-1',
      assessmentDate: '2026-12-22',
      startTime: '09:00:00',
      subjectName: 'Mathematics',
    }] as Awaited<ReturnType<typeof listAssessmentSessions>>)
    getSummary.mockResolvedValue({
      sessionId: 'session-1',
      candidateCount: 1,
      checkedInCount: 1,
      inProgressCount: 0,
      submittedCount: 0,
      absentCount: 0,
      incidentCount: 0,
      openIncidentCount: 0,
      serverTime: '2026-12-22T09:00:00Z',
    })
    getAnalytics.mockResolvedValue([])
    getAttendance.mockResolvedValue([{
      candidateId: 'candidate-1',
      studentProfileId: 'student-1',
      admissionNumber: 'STU-001',
      candidateName: 'Ada Student',
      checkedIn: true,
    }])
    getIncidents.mockResolvedValue([])
    getAttempts.mockResolvedValue([])
    saveAttendance.mockResolvedValue()
    createIncident.mockResolvedValue({
      id: 'incident-1',
      incidentType: 'CONNECTIVITY',
      status: 'OPEN',
      observedFacts: 'Network dropped for two minutes.',
      reportedBy: 'invigilator-1',
      occurredAt: '2026-12-22T09:10:00Z',
    })
  })

  it('limits assessment choices to the current academic session and active term', () => {
    renderPage()

    expect(listAssessments).toHaveBeenCalledWith(
      { academicSessionId: 'session-current', termId: 'term-current' },
      { query: { enabled: true } },
    )
  })

  it('submits the incident form to the assessment incident register', async () => {
    getAttempts.mockResolvedValue([{
      attemptId: 'attempt-1',
      candidateId: 'candidate-1',
      candidateName: 'Ada Student',
      admissionNumber: 'STU-001',
      assessmentName: 'Final examination',
      sittingLabel: '2026-12-22 · 09:00 · Mathematics',
      paperName: 'Mathematics paper',
      attemptNumber: 1,
      attemptsUsed: 1,
      attemptLimit: 3,
      nextAttemptNumber: 2,
      attemptStatus: 'SUBMITTED',
      resultStatus: 'DRAFT',
      deviceLeaseStatus: 'RELEASED',
      secureReleaseConfirmed: true,
      canReset: false,
      deadlineAt: '2026-12-22T10:00:00Z',
    }])
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(screen.getByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Sitting' }), 'session-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Candidate (optional)' }), 'candidate-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Official attempt (optional)' }), 'attempt-1')
    await user.selectOptions(screen.getByRole('combobox', { name: /Incident type/ }), 'CONNECTIVITY')
    await user.type(screen.getByRole('textbox', { name: /Observed facts/ }), 'Network dropped for two minutes.')
    await user.click(screen.getByRole('button', { name: 'Record incident' }))

    await waitFor(() => expect(createIncident).toHaveBeenCalledWith(
      'assessment-1',
      'session-1',
      expect.objectContaining({
        candidateId: 'candidate-1',
        attemptId: 'attempt-1',
        incidentType: 'CONNECTIVITY',
        observedFacts: 'Network dropped for two minutes.',
      }),
    ))
    expect(screen.getByText(/Saving opens an auditable incident and notifies CBT operations/)).toBeInTheDocument()
    expect(screen.getByText(/Practice attempts are excluded from the official incident selector/)).toBeInTheDocument()
  })

  it('records a candidate attendance exception', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(screen.getByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Sitting' }), 'session-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Candidate' }), 'candidate-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Attendance status' }), 'ABSENT')
    await user.type(screen.getByRole('textbox', { name: 'Explanation' }), 'No show')
    await user.click(screen.getByRole('button', { name: 'Save attendance' }))

    await waitFor(() => expect(saveAttendance).toHaveBeenCalledWith(
      'assessment-1',
      'session-1',
      { candidateId: 'candidate-1', status: 'ABSENT', explanation: 'No show' },
    ))
  })

  it('requires permission and a reason before confirming an eligible reset', async () => {
    getAttempts.mockResolvedValue([{
      attemptId: 'attempt-1',
      candidateId: 'candidate-1',
      candidateName: 'Ada Student',
      admissionNumber: 'STU-001',
      assessmentName: 'Final examination',
      sittingLabel: '2026-12-22 · 09:00 · Mathematics',
      paperName: 'Mathematics paper',
      attemptNumber: 1,
      attemptsUsed: 1,
      attemptLimit: 3,
      nextAttemptNumber: 2,
      attemptStatus: 'SUBMITTED',
      resultStatus: 'DRAFT',
      deviceLeaseStatus: 'RELEASED',
      secureReleaseConfirmed: true,
      canReset: true,
      deadlineAt: '2026-12-22T10:00:00Z',
    }])
    resetAttempt.mockResolvedValue()
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(screen.getByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Sitting' }), 'session-1')
    await user.click(await screen.findByRole('button', { name: 'Reset for next attempt' }))
    expect(screen.getByText(/next attempt 2 of 3/)).toBeInTheDocument()

    const confirm = screen.getByRole('button', { name: 'Confirm reset' })
    expect(confirm).toBeDisabled()
    await user.type(screen.getByRole('textbox', { name: /Reason for reset/ }), 'Approved retake after illness')
    expect(confirm).toBeEnabled()
    await user.click(confirm)

    await waitFor(() => expect(resetAttempt).toHaveBeenCalledWith(
      'attempt-1', 'Approved retake after illness',
    ))
  })

  it('lets a marker review official attempts without granting reset operations', async () => {
    permissionState.granted = new Set(['ASSESSMENT_MARK_SUBMIT'])
    getAttempts.mockResolvedValue([{
      attemptId: 'attempt-1',
      candidateId: 'candidate-1',
      candidateName: 'Ada Student',
      admissionNumber: 'STU-001',
      assessmentName: 'Final examination',
      sittingLabel: '2026-12-22 · 09:00 · Mathematics',
      paperName: 'Mathematics paper',
      attemptNumber: 1,
      attemptsUsed: 1,
      attemptLimit: 3,
      nextAttemptNumber: 2,
      attemptStatus: 'SUBMITTED',
      resultStatus: 'DRAFT',
      deviceLeaseStatus: 'RELEASED',
      secureReleaseConfirmed: true,
      canReset: false,
      deadlineAt: '2026-12-22T10:00:00Z',
    }])
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(screen.getByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Sitting' }), 'session-1')

    expect(await screen.findByText(/Attempt 1 · SUBMITTED · result DRAFT/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Open marking workspace' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Reset for next attempt' })).not.toBeInTheDocument()
    expect(getAttempts).toHaveBeenCalledWith('assessment-1', 'session-1')
  })

  it('explains that practice attempts are excluded from the official empty states', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(screen.getByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Sitting' }), 'session-1')

    expect(await screen.findByText(/Practice-mode attempts are intentionally excluded here/)).toBeInTheDocument()
    expect(screen.getByText(/Practice-mode attempts are excluded from these statistics/)).toBeInTheDocument()
  })

  it('does not expose reset operations without the dedicated permission', async () => {
    permissionState.granted.delete('ASSESSMENT_ATTEMPT_RESET')
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(screen.getByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Sitting' }), 'session-1')

    expect(await screen.findByText(/No official candidate attempts have been recorded for this sitting/))
      .toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Reset for next attempt' })).not.toBeInTheDocument()
    expect(getAttempts).toHaveBeenCalledWith('assessment-1', 'session-1')
    expect(resetAttempt).not.toHaveBeenCalled()
  })
})
