import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from '@/lib/api/errors'
import { ChildSafetyPage } from './child-safety-page'

const mocks = vi.hoisted(() => ({
  authorize: vi.fn(),
  getCredential: vi.fn(),
  updateDismissal: vi.fn(),
  updatePickupPreference: vi.fn(),
  getPickupPreferences: vi.fn(),
  children: [{ studentProfileId: 'student-1', firstName: 'Ada', lastName: 'Learner', branchName: 'North Campus' }],
  dismissal: undefined as unknown,
  authorizations: [] as Array<{
    authorizationId: string
    studentProfileId: string
    authorizationType: string
    collectorName: string
    status: string
    validFrom: string
    expiresAt: string
    createdAt: string
    credentialAvailable: boolean
  }>,
}))

vi.mock('@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller', () => ({
  useGetMyChildSummariesCrossBranch: () => ({
    data: mocks.children,
    isPending: false,
    isError: false,
  }),
}))

vi.mock('@/lib/api/gate', () => ({
  authorizeParentPickup: mocks.authorize,
  updateParentPickupPreferences: mocks.updatePickupPreference,
  getParentPickupPreferences: mocks.getPickupPreferences,
  getParentPickupCredential: mocks.getCredential,
  useCancelParentPickupAuthorization: () => ({ mutate: vi.fn(), isPending: false, isError: false }),
  useGetParentGateAuthorizations: () => ({ data: mocks.authorizations, isPending: false, isError: false, refetch: vi.fn() }),
  useGetParentGatePhoto: () => ({ data: undefined, isPending: false, isError: false }),
  useGetParentGateSummary: () => ({
    data: {
      studentProfileId: 'student-1',
      firstName: 'Ada',
      lastName: 'Learner',
      admissionNumber: 'A-1',
      classSectionName: 'Class 1',
      branchName: 'North Campus',
      presenceStatus: 'OUTSIDE',
    },
    isPending: false,
    isError: false,
  }),
  useGetParentGateTimeline: () => ({ data: [], isPending: false, isError: false }),
  useGetParentDismissalAuthorization: () => ({
    data: mocks.dismissal,
    isPending: false,
    isError: false,
    refetch: vi.fn(),
  }),
  useUpdateParentDismissalAuthorization: () => ({
    mutateAsync: mocks.updateDismissal,
    isPending: false,
  }),
}))

vi.mock('qrcode.react', () => ({
  QRCodeSVG: ({ value }: { value: string }) => <svg data-testid="pickup-qr" data-value={value} />,
}))

function renderPage() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={queryClient}><ChildSafetyPage /></QueryClientProvider>)
}

async function openPickupPreferences(user: ReturnType<typeof userEvent.setup>) {
  await user.click(screen.getByRole('tab', { name: 'Pickup preference' }))
}

describe('ChildSafetyPage pickup code display', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.authorizations = []
    mocks.children = [{ studentProfileId: 'student-1', firstName: 'Ada', lastName: 'Learner', branchName: 'North Campus' }]
    mocks.getPickupPreferences.mockResolvedValue({
      children: [{
        studentProfileId: 'student-1',
        pickupRequired: false,
        canManage: true,
        rules: [],
        effectivePickupRequired: false,
        policyEvaluationAvailable: true,
        ordinaryReleaseBlocked: false,
        policyExplanation: 'No school restriction or active pickup requirement applies.',
      }],
    })
    mocks.authorize.mockResolvedValue({
      credentialCode: 'AB12CD',
      credentialSecret: '004271',
      expiresAt: '2026-12-29T10:00:00Z',
    })
    mocks.dismissal = {
      studentProfileId: 'student-1',
      studentName: 'Ada Learner',
      className: 'Class 1',
      branchPolicy: {
        branchId: 'branch-1',
        branchName: 'North Campus',
        timeZone: 'Africa/Nairobi',
        pickupVerificationRequired: false,
        selfDismissalEnabled: true,
        parentManagementEnabled: true,
        schoolManagementEnabled: true,
        minimumAge: 12,
        maximumAge: null,
        eligibleClassIds: [],
        eligibleClasses: [],
        windows: [{ dayOfWeek: 1, startTime: '15:00:00', endTime: '17:00:00' }],
      },
      parentDecision: null,
      schoolDecision: null,
      suspension: null,
      effectiveDecision: { allowed: false, code: 'PICKUP_REQUIRED', explanation: 'An adult must pick up the student.' },
      history: [],
    }
    mocks.updateDismissal.mockResolvedValue({})
  })

  it('shows the pickup code and QR while keeping the private code hidden until toggled', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.click(screen.getByRole('button', { name: 'Create pickup code' }))

    expect(await screen.findByText('Pickup code')).toBeInTheDocument()
    expect(screen.getByText('AB12CD')).toBeInTheDocument()
    expect(screen.getByText('••••••')).toBeInTheDocument()
    expect(screen.queryByText('004271')).not.toBeInTheDocument()
    expect(screen.getByTestId('pickup-qr')).toHaveAttribute('data-value', 'PICKUP:AB12CD:004271')
    expect(mocks.authorize).toHaveBeenCalledWith('student-1', expect.objectContaining({ studentProfileId: 'student-1' }))

    await user.click(screen.getByRole('button', { name: 'Show private code' }))
    expect(screen.getByText('004271')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Hide private code' }))
    expect(screen.getByText('••••••')).toBeInTheDocument()
  })

  it('shows pickup preferences instead of independent-dismissal consent', async () => {
    const user = userEvent.setup()
    mocks.updatePickupPreference.mockResolvedValue('operation-1')
    renderPage()
    await openPickupPreferences(user)

    expect(screen.getByRole('heading', { name: 'Pickup preference' })).toBeVisible()
    expect(screen.queryByText(/go home alone/i)).not.toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Pickup & codes' })).toHaveAttribute('aria-selected', 'false')

    await user.type(screen.getByLabelText('Why are you changing this?'), 'Family schedule')
    await user.click(screen.getByRole('button', { name: 'Turn on pickup preference' }))
    expect(await screen.findByText('Pickup preference saved.')).toBeInTheDocument()
    expect(mocks.updatePickupPreference).toHaveBeenCalledWith(expect.objectContaining({
      enabled: true,
      studentIds: ['student-1'],
      reason: 'Family schedule',
      operationId: expect.any(String),
      expression: {
        schemaVersion: 2,
        root: {
          op: 'AND',
          children: [
            { type: 'WEEKDAY', values: [1, 2, 3, 4, 5] },
            { type: 'TIME_RANGE', start: '14:00', end: '18:00' },
          ],
        },
      },
    }))
  })

  it('keeps pickup, preference, and school history in separate tabs', async () => {
    const user = userEvent.setup()
    renderPage()

    expect(screen.getByRole('heading', { name: 'Arrange pickup' })).toBeVisible()
    expect(screen.queryByRole('heading', { name: 'Pickup preference' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('tab', { name: 'Pickup preference' }))
    expect(screen.getByRole('heading', { name: 'Pickup preference' })).toBeVisible()
    expect(screen.queryByRole('heading', { name: 'Arrange pickup' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('tab', { name: 'School day & history' }))
    expect(screen.getByRole('heading', { name: 'School day & pickup history' })).toBeVisible()
    expect(screen.queryByRole('heading', { name: 'Pickup preference' })).not.toBeInTheDocument()
  })

  it('copies the pickup code and private code independently', async () => {
    const user = userEvent.setup()
    const originalClipboard = Object.getOwnPropertyDescriptor(navigator, 'clipboard')
    const writeText = vi.fn().mockResolvedValue(undefined)
    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText } })

    try {
      renderPage()
      await user.click(screen.getByRole('button', { name: 'Create pickup code' }))

      await user.click(await screen.findByRole('button', { name: 'Copy pickup code' }))
      expect(writeText).toHaveBeenLastCalledWith('AB12CD')
      expect(await screen.findByText('Pickup code copied.')).toBeInTheDocument()

      await user.click(screen.getByRole('button', { name: 'Copy private code' }))
      expect(writeText).toHaveBeenLastCalledWith('004271')
      expect(await screen.findByText('Private code copied.')).toBeInTheDocument()
    } finally {
      if (originalClipboard) Object.defineProperty(navigator, 'clipboard', originalClipboard)
      else Reflect.deleteProperty(navigator, 'clipboard')
    }
  })

  it('shows a clear error when clipboard copy is unavailable', async () => {
    const user = userEvent.setup()
    const originalClipboard = Object.getOwnPropertyDescriptor(navigator, 'clipboard')
    Object.defineProperty(navigator, 'clipboard', {
      configurable: true,
      value: { writeText: vi.fn().mockRejectedValue(new Error('permission denied')) },
    })

    try {
      renderPage()
      await user.click(screen.getByRole('button', { name: 'Create pickup code' }))
      await user.click(await screen.findByRole('button', { name: 'Copy pickup code' }))

      expect(await screen.findByRole('alert')).toHaveTextContent('Could not copy the pickup code. Copy it manually.')
    } finally {
      if (originalClipboard) Object.defineProperty(navigator, 'clipboard', originalClipboard)
      else Reflect.deleteProperty(navigator, 'clipboard')
    }
  })

  it('shows an existing pickup code without creating another one', async () => {
    const user = userEvent.setup()
    mocks.authorizations = [{
      authorizationId: 'authorization-1',
      studentProfileId: 'student-1',
      authorizationType: 'DELEGATED',
      collectorName: 'Grace Guardian',
      status: 'ACTIVE',
      validFrom: '2026-12-29T09:00:00Z',
      expiresAt: '2026-12-30T09:00:00Z',
      createdAt: '2026-12-29T09:00:00Z',
      credentialAvailable: true,
    }]
    mocks.getCredential.mockResolvedValue({
      credentialCode: 'ZX98YU',
      credentialSecret: '123456',
      expiresAt: '2026-12-29T10:00:00Z',
    })
    renderPage()

    await user.click(screen.getByRole('button', { name: 'Show pickup code' }))

    expect(await screen.findByText('ZX98YU')).toBeInTheDocument()
    expect(screen.getByText('••••••')).toBeInTheDocument()
    expect(screen.getByTestId('pickup-qr')).toHaveAttribute('data-value', 'PICKUP:ZX98YU:123456')
    expect(mocks.getCredential).toHaveBeenCalledWith('student-1', 'authorization-1')
    expect(mocks.authorize).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Show private code' }))
    expect(screen.getByText('123456')).toBeInTheDocument()
  })

  it('does not show a pickup code after it becomes unavailable', () => {
    mocks.authorizations = [{
      authorizationId: 'authorization-used',
      studentProfileId: 'student-1',
      authorizationType: 'DELEGATED',
      collectorName: 'Grace Guardian',
      status: 'COMPLETED',
      validFrom: '2026-12-29T09:00:00Z',
      expiresAt: '2026-12-30T09:00:00Z',
      createdAt: '2026-12-29T09:00:00Z',
      credentialAvailable: false,
    }]
    renderPage()

    expect(screen.queryByRole('button', { name: 'Show pickup code' })).not.toBeInTheDocument()
    expect(screen.queryByText('123456')).not.toBeInTheDocument()
  })

  it('snapshots all currently linked children for an all-linked preference', async () => {
    const user = userEvent.setup()
    mocks.children = [
      { studentProfileId: 'student-1', firstName: 'Ada', lastName: 'Learner', branchName: 'North Campus' },
      { studentProfileId: 'student-2', firstName: 'Grace', lastName: 'Learner', branchName: 'South Campus' },
    ]
    mocks.getPickupPreferences.mockResolvedValue({
      children: [
        { studentProfileId: 'student-1', pickupRequired: false, canManage: true, rules: [], effectivePickupRequired: false, policyEvaluationAvailable: true, ordinaryReleaseBlocked: false, policyExplanation: 'Off by default.' },
        { studentProfileId: 'student-2', pickupRequired: false, canManage: true, rules: [], effectivePickupRequired: false, policyEvaluationAvailable: true, ordinaryReleaseBlocked: false, policyExplanation: 'Off by default.' },
      ],
    })
    mocks.updatePickupPreference.mockResolvedValue('operation-1')
    renderPage()

    await openPickupPreferences(user)
    await user.selectOptions(screen.getByLabelText('Who is this for?'), 'all')
    await user.type(screen.getByLabelText('Why are you changing this?'), 'Family schedule')
    await user.click(screen.getByRole('button', { name: 'Turn on pickup preference' }))

    expect(await screen.findByText('Pickup preference saved.')).toBeInTheDocument()
    expect(mocks.updatePickupPreference).toHaveBeenCalledWith(expect.objectContaining({
      enabled: true,
      studentIds: ['student-1', 'student-2'],
    }))
  })

  it('lets a parent choose a specific child without changing the viewed child', async () => {
    const user = userEvent.setup()
    mocks.children = [
      { studentProfileId: 'student-1', firstName: 'Ada', lastName: 'Learner', branchName: 'North Campus' },
      { studentProfileId: 'student-2', firstName: 'Grace', lastName: 'Learner', branchName: 'South Campus' },
    ]
    mocks.getPickupPreferences.mockResolvedValue({
      children: [
        { studentProfileId: 'student-1', pickupRequired: false, canManage: true, rules: [], effectivePickupRequired: false, policyEvaluationAvailable: true, ordinaryReleaseBlocked: false, policyExplanation: 'Off by default.' },
        { studentProfileId: 'student-2', pickupRequired: false, canManage: true, rules: [], effectivePickupRequired: false, policyEvaluationAvailable: true, ordinaryReleaseBlocked: false, policyExplanation: 'Off by default.' },
      ],
    })
    mocks.updatePickupPreference.mockResolvedValue('operation-1')
    renderPage()

    await openPickupPreferences(user)
    await user.selectOptions(screen.getByLabelText('Who is this for?'), 'choose')
    await user.click(screen.getByRole('checkbox', { name: /Grace Learner/ }))
    await user.type(screen.getByLabelText('Why are you changing this?'), 'Family schedule')
    await user.click(screen.getByRole('button', { name: 'Turn on pickup preference' }))

    expect(await screen.findByText('Pickup preference saved.')).toBeInTheDocument()
    expect(mocks.updatePickupPreference).toHaveBeenCalledWith(expect.objectContaining({
      enabled: true,
      studentIds: ['student-2'],
    }))
  })

  it('disables the preference for each selected child', async () => {
    const user = userEvent.setup()
    mocks.updatePickupPreference.mockResolvedValue('operation-1')
    renderPage()

    await openPickupPreferences(user)
    await user.type(screen.getByLabelText('Why are you changing this?'), 'Preference no longer needed')
    await user.click(screen.getByRole('button', { name: 'Turn off for selected children' }))

    expect(await screen.findByText('Pickup preference disabled for the selected children.')).toBeInTheDocument()
    expect(mocks.updatePickupPreference).toHaveBeenCalledWith(expect.objectContaining({
      enabled: false,
      studentIds: ['student-1'],
      reason: 'Preference no longer needed',
      expression: {
        schemaVersion: 2,
        root: {
          op: 'AND',
          children: [
            { type: 'WEEKDAY', values: [1, 2, 3, 4, 5] },
            { type: 'TIME_RANGE', start: '00:00', end: '23:59' },
          ],
        },
      },
    }))
  })

  it('retries a failed preference request with the same operation ID and payload', async () => {
    const user = userEvent.setup()
    mocks.updatePickupPreference
      .mockRejectedValueOnce(new Error('network failure'))
      .mockResolvedValueOnce('operation-1')
    renderPage()

    await openPickupPreferences(user)
    await user.type(screen.getByLabelText('Why are you changing this?'), 'Family schedule')
    await user.click(screen.getByRole('button', { name: 'Turn on pickup preference' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not save the pickup preference')
    const firstRequest = mocks.updatePickupPreference.mock.calls[0][0]

    await user.click(screen.getByRole('button', { name: 'Retry same request' }))

    expect(await screen.findByText('Pickup preference saved.')).toBeInTheDocument()
    expect(mocks.updatePickupPreference.mock.calls[1][0]).toEqual(firstRequest)
  })

  it('shows the school restriction reason and does not report a blocked preference as saved', async () => {
    mocks.updatePickupPreference.mockRejectedValueOnce(new ApiError({
      status: 409,
      kind: 'conflict',
      message: 'PICKUP_PREFERENCE_RESTRICTION_CONFLICT:Ada Learner: School event in progress',
    }))
    const user = userEvent.setup()
    renderPage()

    await openPickupPreferences(user)
    await user.type(screen.getByLabelText('Why are you changing this?'), 'Family schedule')
    await user.click(screen.getByRole('button', { name: 'Turn on pickup preference' }))

    expect(await screen.findByRole('heading', { name: 'Restricted to leave by School' })).toBeInTheDocument()
    expect(screen.getByText('Your pickup preference was not changed.')).toBeInTheDocument()
    expect(screen.getByText('Ada Learner: School event in progress')).toBeInTheDocument()
    expect(mocks.updatePickupPreference).toHaveBeenCalledTimes(1)
  })

  it('shows the active school restriction reason from the student status', async () => {
    mocks.getPickupPreferences.mockResolvedValue({
      children: [{
        studentProfileId: 'student-1',
        pickupRequired: false,
        canManage: true,
        rules: [],
        effectivePickupRequired: false,
        policyEvaluationAvailable: true,
        ordinaryReleaseBlocked: true,
        policyExplanation: 'Restricted to leave by School',
        schoolRestrictionReason: 'School event in progress',
      }],
    })
    const user = userEvent.setup()
    renderPage()

    await openPickupPreferences(user)
    expect(screen.getByText('Restricted to leave by School')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'School restriction details: School event in progress' }))

    expect(await screen.findByText('This school rule is active for this child.')).toBeInTheDocument()
    expect(screen.getByText('School event in progress')).toBeInTheDocument()
  })

  it('shows saved rule conditions and blocks edits for an unresolved relationship', async () => {
    mocks.getPickupPreferences.mockResolvedValue({
      children: [{
        studentProfileId: 'student-1',
        pickupRequired: true,
        canManage: false,
        effectivePickupRequired: true,
        policyEvaluationAvailable: true,
        ordinaryReleaseBlocked: false,
        policyExplanation: 'A parent pickup rule is active.',
        rules: [{
          ruleId: 'rule-1',
          expression: {
            schemaVersion: 2,
            root: {
              op: 'AND',
              children: [
                { type: 'WEEKDAY', values: [1, 2, 3, 4, 5] },
                { type: 'TIME_RANGE', start: '14:00', end: '18:00' },
              ],
            },
          },
        }],
      }],
    })
    const user = userEvent.setup()
    renderPage()

    await openPickupPreferences(user)
    expect(screen.getByText('Pickup verification on')).toBeInTheDocument()
    await user.click(screen.getByRole('tab', { name: 'Saved rules (1)' }))
    expect(await screen.findByText(/Days: Monday, Tuesday, Wednesday, Thursday, Friday AND 2:00 PM-6:00 PM/)).toBeInTheDocument()
    await user.click(screen.getByRole('tab', { name: 'Set preference' }))
    expect(screen.getByText(/relationship is unresolved/i)).toBeInTheDocument()
    await user.type(screen.getByLabelText('Why are you changing this?'), 'Family schedule')
    await user.click(screen.getByRole('button', { name: 'Turn on pickup preference' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Ask the school to update the child’s account link')
    expect(mocks.updatePickupPreference).not.toHaveBeenCalled()
  })

  it('shows saved rules only for the child currently selected', async () => {
    const user = userEvent.setup()
    mocks.children = [
      { studentProfileId: 'student-1', firstName: 'Ada', lastName: 'Learner', branchName: 'North Campus' },
      { studentProfileId: 'student-2', firstName: 'Grace', lastName: 'Learner', branchName: 'South Campus' },
    ]
    const makeRule = (ruleId: string, reason: string) => ({
      ruleId,
      reason,
      expression: {
        schemaVersion: 2,
        root: {
          op: 'AND',
          children: [
            { type: 'WEEKDAY', values: [1, 2, 3, 4, 5] },
            { type: 'TIME_RANGE', start: '14:00', end: '18:00' },
          ],
        },
      },
    })
    mocks.getPickupPreferences.mockResolvedValue({
      children: [
        {
          studentProfileId: 'student-1',
          pickupRequired: true,
          canManage: true,
          rules: [makeRule('ada-rule', 'Ada weekday pickup')],
          effectivePickupRequired: true,
          policyEvaluationAvailable: true,
          ordinaryReleaseBlocked: false,
          policyExplanation: 'Ada has a parent pickup rule.',
        },
        {
          studentProfileId: 'student-2',
          pickupRequired: true,
          canManage: true,
          rules: [makeRule('grace-rule', 'Grace weekday pickup')],
          effectivePickupRequired: true,
          policyEvaluationAvailable: true,
          ordinaryReleaseBlocked: false,
          policyExplanation: 'Grace has a parent pickup rule.',
        },
      ],
    })
    renderPage()

    await openPickupPreferences(user)
    await user.click(screen.getByRole('tab', { name: 'Saved rules (1)' }))
    expect(screen.getByText('Ada weekday pickup')).toBeInTheDocument()
    expect(screen.queryByText('Grace weekday pickup')).not.toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Choose child to view'), 'student-2')
    expect(await screen.findByText('Saved rules for Grace Learner')).toBeInTheDocument()
    expect(screen.getByText('Grace weekday pickup')).toBeInTheDocument()
    expect(screen.queryByText('Ada weekday pickup')).not.toBeInTheDocument()
  })
})
