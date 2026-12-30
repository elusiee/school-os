import { render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { StudentSafetyPage } from './student-safety-page'

const mocks = vi.hoisted(() => ({
  permissions: [] as string[],
  studentState: undefined as unknown,
  policy: undefined as unknown,
  requestedStudentIds: [] as string[],
  updateDecision: vi.fn(),
  suspend: vi.fn(),
  reinstate: vi.fn(),
}))

vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({ has: (permission: string) => mocks.permissions.includes(permission) }),
}))
vi.mock('@/app/workspace', () => ({ useBranches: () => ({ active: { id: 'branch-1' } }) }))
vi.mock('@/features/academics/options', () => ({
  useSectionOptions: () => ({ options: [], sections: [], loading: false, error: null, refetch: vi.fn() }),
}))
vi.mock('@/features/shared/student-picker', () => ({
  StudentPicker: ({ onChange }: { onChange: (id: string, label: string) => void }) => (
    <button type="button" onClick={() => onChange('student-off-campus', 'Off-campus learner')}>Find off-campus student</button>
  ),
}))
vi.mock('@/lib/api/gate', () => {
  const query = () => ({ data: undefined, isPending: false, isError: false, error: null, refetch: vi.fn() })
  return {
    useGetGateDashboard: query,
    useListGateCampus: query,
    useGetLateArrivals: query,
    useGetGateActivity: query,
    useGetGatePickupReport: query,
    useGetGateDismissalPolicy: () => ({ ...query(), data: mocks.policy }),
    useGetStudentDismissalAuthorization: (studentId: string) => {
      mocks.requestedStudentIds.push(studentId)
      return { ...query(), data: studentId ? mocks.studentState : undefined }
    },
    useUpdateStudentDismissalAuthorization: () => ({ mutateAsync: mocks.updateDecision, isPending: false }),
    useSuspendStudentDismissal: () => ({ mutateAsync: mocks.suspend, isPending: false }),
    useReinstateStudentDismissal: () => ({ mutateAsync: mocks.reinstate, isPending: false }),
  }
})

const studentState = () => ({
  studentProfileId: 'student-off-campus',
  studentName: 'Off-campus learner',
  admissionNumber: 'A-7',
  branchId: 'branch-1',
  branchName: 'North Campus',
  className: 'Class 2',
  classSectionName: 'Blue',
  profilePhotoUrl: null,
  parentDecision: { status: 'DISABLED', windows: [], reason: 'Not enabled by parent.' },
  schoolDecision: { status: 'DISABLED', windows: [], reason: 'No school grant.' },
  suspension: null,
  effectiveDecision: { allowed: false, code: 'CONSENT_REQUIRED', explanation: 'No dismissal authorization is active.' },
  history: [{
    id: 'history-1',
    source: 'PARENT',
    action: 'PARENT_DISABLED',
    actorUserId: 'parent-1',
    reason: 'Parent withdrew consent.',
    beforeState: { status: 'ENABLED' },
    afterState: { status: 'DISABLED' },
    recordedAt: '2026-12-28T10:00:00Z',
  }],
})

function renderPage() {
  return render(<StudentSafetyPage />)
}

describe('StudentSafetyPage dismissal management', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.permissions = ['GATE_STUDENT_DISMISSAL_MANAGE', 'GATE_SETTINGS_MANAGE']
    mocks.studentState = studentState()
    mocks.policy = {
      branchId: 'branch-1',
      branchName: 'North Campus',
      timeZone: 'Africa/Nairobi',
      pickupVerificationRequired: false,
      selfDismissalEnabled: false,
      schoolManagementEnabled: true,
    }
    mocks.updateDecision.mockResolvedValue({})
    mocks.suspend.mockResolvedValue({})
    mocks.reinstate.mockResolvedValue({})
  })

  it('does not expose management controls without the dismissal permission', () => {
    mocks.permissions = ['GATE_CAMPUS_VIEW']
    renderPage()

    expect(screen.queryByRole('tab', { name: 'Dismissal management' })).not.toBeInTheDocument()
    expect(screen.queryByText('Manage an individual student\'s self-dismissal')).not.toBeInTheDocument()
  })
})
