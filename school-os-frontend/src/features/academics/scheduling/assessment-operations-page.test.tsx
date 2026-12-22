import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  getAssessmentAttendance, getAssessmentIncidents, getAssessmentOperationsSummary, getAssessmentQuestionAnalytics,
  recordAssessmentAttendance, recordAssessmentIncident,
} from '@/lib/api/assessment-operations'
import {
  listAssessmentSessions, useListAssessments,
} from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { AssessmentOperationsPage } from './assessment-operations-page'

vi.mock('@/features/shared/actions', () => ({
  useRun: () => async (action: () => Promise<void>) => action(),
}))
vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({ has: () => true }),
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
  recordAssessmentAttendance: vi.fn(),
  recordAssessmentIncident: vi.fn(),
  resolveAssessmentIncident: vi.fn(),
}))

const listAssessments = vi.mocked(useListAssessments)
const listSessions = vi.mocked(listAssessmentSessions)
const getAttendance = vi.mocked(getAssessmentAttendance)
const getSummary = vi.mocked(getAssessmentOperationsSummary)
const getAnalytics = vi.mocked(getAssessmentQuestionAnalytics)
const getIncidents = vi.mocked(getAssessmentIncidents)
const saveAttendance = vi.mocked(recordAssessmentAttendance)
const createIncident = vi.mocked(recordAssessmentIncident)

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><AssessmentOperationsPage /></QueryClientProvider>)
}

describe('AssessmentOperationsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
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

  it('submits the incident form to the assessment incident register', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(screen.getByRole('combobox', { name: 'Assessment' }), 'assessment-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Sitting' }), 'session-1')
    await user.selectOptions(screen.getByRole('combobox', { name: /Incident type/ }), 'CONNECTIVITY')
    await user.type(screen.getByRole('textbox', { name: /Observed facts/ }), 'Network dropped for two minutes.')
    await user.click(screen.getByRole('button', { name: 'Record incident' }))

    await waitFor(() => expect(createIncident).toHaveBeenCalledWith(
      'assessment-1',
      'session-1',
      expect.objectContaining({
        incidentType: 'CONNECTIVITY',
        observedFacts: 'Network dropped for two minutes.',
      }),
    ))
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
})
