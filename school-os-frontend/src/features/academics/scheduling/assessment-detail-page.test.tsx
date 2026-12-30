import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AssessmentDetailPage, ScheduleConflictPanel } from './assessment-detail-page'
import { ApiError } from '@/lib/api/errors'

const mocks = vi.hoisted(() => ({
  createVersion: vi.fn(),
  validateVersion: vi.fn(),
  publishVersion: vi.fn(),
  versionStatus: 'DRAFT',
}))

vi.mock('@tanstack/react-router', () => ({
  Link: ({ children }: { children: React.ReactNode }) => <a>{children}</a>,
  useParams: () => ({ assessmentId: 'assessment-1' }),
}))
vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({ has: () => true }),
}))
vi.mock('@/stores/auth', () => ({
  useAuth: (selector: (state: { tenantSlug: string }) => unknown) => selector({ tenantSlug: 'greenfield' }),
}))
vi.mock('@/features/shared/actions', () => ({
  RowMenu: () => null,
  useRefresh: () => async () => undefined,
  useRun: () => async (action: () => Promise<unknown>) => {
    await action()
    return true
  },
}))
vi.mock('../options', () => ({
  useSectionOptions: () => ({ options: [] }),
  useStaffOptions: () => ({ options: [] }),
}))
vi.mock('./components', () => ({
  SectionCheckboxes: () => null,
}))
vi.mock('@/components/ui/dialog', () => ({
  Modal: ({ open, title, children, footer }: {
    open: boolean
    title: string
    children: React.ReactNode
    footer?: React.ReactNode
  }) => open ? <div role="dialog" aria-label={title}>{children}{footer}</div> : null,
  ConfirmDialog: ({ open, title, confirmLabel, onConfirm }: {
    open: boolean
    title: string
    confirmLabel: string
    onConfirm: () => Promise<unknown> | unknown
  }) => open ? <div role="dialog" aria-label={title}><button onClick={() => void onConfirm()}>{confirmLabel}</button></div> : null,
}))
vi.mock('@/lib/api/generated/endpoints/assessment-controller/assessment-controller', () => ({
  getGetAssessmentQueryKey: () => ['assessment'],
  getListAssessmentCandidatesQueryKey: () => ['candidates'],
  getListAssessmentChangesQueryKey: () => ['changes'],
  getListAssessmentInvigilatorsQueryKey: () => ['invigilators'],
  getListAssessmentSessionsQueryKey: () => ['sessions'],
  getListAssessmentsQueryKey: () => ['assessments'],
  useAllocateAssessmentCandidates: () => ({ mutateAsync: vi.fn() }),
  useAssignAssessmentInvigilator: () => ({ mutateAsync: vi.fn() }),
  useBulkCreateAssessmentSessions: () => ({ mutateAsync: vi.fn() }),
  useCreateAssessmentSession: () => ({ mutateAsync: vi.fn() }),
  useCreateAssessmentVersion: () => ({ mutateAsync: mocks.createVersion, isPending: false }),
  useDeleteAssessmentSession: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useGetAssessment: () => ({
    data: {
      assessment: {
        id: 'assessment-1',
        name: 'Final Examination',
        assessmentType: 'FINAL_EXAMINATION',
        academicSessionName: '2026–2027',
        termName: 'Term 1',
        startDate: '2026-11-20',
        endDate: '2026-11-20',
        classSections: [],
      },
      versions: [{
        id: 'version-1',
        versionNumber: 1,
        status: mocks.versionStatus,
        sessionCount: 0,
      }],
    },
    isPending: false,
    isError: false,
    refetch: vi.fn(),
  }),
  useListAssessmentCandidates: () => ({ data: [], isPending: false, isError: false }),
  useListAssessmentChanges: () => ({ data: [], isPending: false, isError: false }),
  useListAssessmentInvigilators: () => ({ data: [], isPending: false, isError: false }),
  useListAssessmentSessions: () => ({ data: [], isPending: false, isError: false }),
  usePublishAssessmentVersion: () => ({ mutateAsync: mocks.publishVersion, isPending: false }),
  useRemoveAssessmentCandidate: () => ({ mutateAsync: vi.fn() }),
  useRemoveAssessmentInvigilator: () => ({ mutateAsync: vi.fn() }),
  useUpdateAssessmentSession: () => ({ mutateAsync: vi.fn() }),
  useValidateAssessmentVersion: () => ({ mutateAsync: mocks.validateVersion, isPending: false }),
}))
vi.mock('@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller', () => ({
  useListSubjects: () => ({ data: [], isPending: false }),
}))
vi.mock('@/lib/api/generated/endpoints/venue-controller/venue-controller', () => ({
  useListVenues: () => ({ data: [], isPending: false }),
}))
vi.mock('@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller', () => ({
  useLoadDirectory: () => ({ data: [], isPending: false }),
}))

describe('AssessmentDetailPage version actions', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.versionStatus = 'DRAFT'
    mocks.createVersion.mockResolvedValue({ version: { id: 'version-2' } })
    mocks.validateVersion.mockResolvedValue({ valid: true, errors: [], warnings: [] })
    mocks.publishVersion.mockResolvedValue({})
  })

  it('publishes the selected draft only after the confirmation action', async () => {
    render(<AssessmentDetailPage />)

    fireEvent.click(await screen.findByRole('button', { name: 'Publish version 1' }))
    fireEvent.click(screen.getByRole('button', { name: 'Validate and publish' }))

    await waitFor(() => expect(mocks.publishVersion).toHaveBeenCalledWith({
      assessmentId: 'assessment-1',
      versionId: 'version-1',
    }))
  })

  it('requires a correction reason and sends it when starting a new draft from a published version', async () => {
    mocks.versionStatus = 'PUBLISHED'
    render(<AssessmentDetailPage />)

    fireEvent.click(await screen.findByRole('button', { name: 'New draft' }))
    const reasonField = await screen.findByRole('textbox', { name: /Reason for correction/ })
    fireEvent.change(reasonField, { target: { value: 'Correct the published examination schedule.' } })
    fireEvent.click(screen.getByRole('button', { name: 'Create draft' }))

    await waitFor(() => expect(mocks.createVersion).toHaveBeenCalledWith({
      assessmentId: 'assessment-1',
      data: { reason: 'Correct the published examination schedule.' },
    }))
    expect(screen.queryByRole('button', { name: 'Publish version 1' })).not.toBeInTheDocument()
  })

  it('does not create a correction draft without a reason', async () => {
    mocks.versionStatus = 'PUBLISHED'
    render(<AssessmentDetailPage />)

    fireEvent.click(await screen.findByRole('button', { name: 'New draft' }))
    fireEvent.click(screen.getByRole('button', { name: 'Create draft' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Enter a reason for this correction.')
    expect(mocks.createVersion).not.toHaveBeenCalled()
  })

  it('renders structured schedule issues and tolerates absent optional details', () => {
    render(<ScheduleConflictPanel error={new ApiError({
      message: 'The assessment schedule contains conflicts.',
      status: 400,
      kind: 'validation',
      issues: [
        {
          code: 'CLASS_SESSION_OVERLAP',
          message: 'The class section already has another assessment session in this time slot.',
          entityId: 'old-session-1',
          conflictDetails: {
            resourceType: 'CLASS_SECTION',
            resourceName: 'JSS 1A',
            sessions: [{
              sessionId: 'old-session-1',
              assessmentName: 'Mathematics Test',
              subjectName: 'Mathematics',
              assessmentDate: '2026-11-20',
              startTime: '10:00:00',
              endTime: '11:00:00',
              classSections: ['JSS 1A'],
            }],
          },
        },
        {
          code: 'VENUE_SESSION_OVERLAP',
          message: 'The venue is already hosting another assessment session in this time slot.',
          conflictDetails: {
            resourceType: 'VENUE',
            resourceName: 'Room 3',
            sessions: [{
              sessionId: 'old-session-2',
              assessmentName: 'English Examination',
              subjectName: 'English',
              assessmentDate: '2026-11-20',
              startTime: '10:00:00',
              endTime: '11:00:00',
              venueName: 'Room 3',
            }],
          },
        },
        { code: 'SESSION_DATE_REQUIRED', message: 'A session must have an assessment date.' },
        {
          code: 'INVIGILATOR_TEACHING_CONFLICT',
          message: 'The invigilator is scheduled to teach a lesson at the same time.',
          conflictDetails: {
            resourceType: 'TIMETABLE_LESSON',
            resourceName: 'Ivy Invigilator',
            relatedSchedules: [{
              scheduleId: 'timetable-entry-1',
              scheduleType: 'TIMETABLE_LESSON',
              name: 'Published timetable lesson',
              subjectName: 'Science',
              date: '2026-11-20',
              startTime: '10:00:00',
              endTime: '10:30:00',
              classSections: ['JSS 1B'],
              venueName: 'Lab 2',
            }],
          },
        },
      ],
    })} />)

    expect(screen.getByText(/4 scheduling issues found/)).toBeInTheDocument()
    expect(screen.getByText(/Mathematics Test/)).toBeInTheDocument()
    expect(screen.getAllByText(/JSS 1A/)).toHaveLength(2)
    expect(screen.getByText(/English Examination/)).toBeInTheDocument()
    expect(screen.getAllByText(/Room 3/)).toHaveLength(2)
    expect(screen.getByText(/Session ID: old-session-1/)).toBeInTheDocument()
    expect(screen.getByText(/Published timetable lesson/)).toBeInTheDocument()
    expect(screen.getByText(/Schedule ID: timetable-entry-1/)).toBeInTheDocument()
    expect(screen.getByText('A session must have an assessment date.')).toBeInTheDocument()
  })

  it('shows conflict session details returned by assessment validation', async () => {
    mocks.validateVersion.mockResolvedValue({
      valid: false,
      errors: [{
        code: 'VENUE_SESSION_OVERLAP',
        message: 'The venue is already hosting another assessment session in this time slot.',
        entityId: 'existing-session',
        conflictDetails: {
          resourceType: 'VENUE',
          resourceName: 'Room 8',
          sessions: [{
            sessionId: 'existing-session',
            assessmentName: 'Biology Examination',
            subjectName: 'Biology',
            assessmentDate: '2026-11-20',
            startTime: '13:00:00',
            endTime: '14:00:00',
            classSections: ['JSS 2B'],
            venueName: 'Room 8',
          }],
        },
      }],
      warnings: [],
    })
    render(<AssessmentDetailPage />)

    fireEvent.click(await screen.findByRole('button', { name: 'Validate' }))

    expect(await screen.findByText(/Biology Examination/)).toBeInTheDocument()
    expect(screen.getByText(/Session ID: existing-session/)).toBeInTheDocument()
    expect(screen.getAllByText(/Room 8/)).toHaveLength(2)
  })
})
