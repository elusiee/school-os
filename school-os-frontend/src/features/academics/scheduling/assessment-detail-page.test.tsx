import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AssessmentDetailPage } from './assessment-detail-page'

const mocks = vi.hoisted(() => ({
  createVersion: vi.fn(),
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
  useValidateAssessmentVersion: () => ({ mutateAsync: vi.fn(), isPending: false }),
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

  it('starts a new correction draft instead of editing the published version', async () => {
    mocks.versionStatus = 'PUBLISHED'
    render(<AssessmentDetailPage />)

    fireEvent.click(await screen.findByRole('button', { name: 'New draft' }))

    await waitFor(() => expect(mocks.createVersion).toHaveBeenCalledWith({ assessmentId: 'assessment-1' }))
    expect(screen.queryByRole('button', { name: 'Publish version 1' })).not.toBeInTheDocument()
  })
})
