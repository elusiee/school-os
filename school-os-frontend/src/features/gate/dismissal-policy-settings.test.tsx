import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { DismissalPolicySettings } from './dismissal-policy-settings'

const mocks = vi.hoisted(() => ({
  create: vi.fn(),
  disable: vi.fn(),
  list: vi.fn(),
  listReconciliations: vi.fn(),
  preview: vi.fn(),
  resolveParent: vi.fn(),
  update: vi.fn(),
}))

vi.mock('@/lib/api/gate', () => ({
  createGateDismissalRestriction: mocks.create,
  disableGateDismissalRestriction: mocks.disable,
  listGateParentRelationshipReconciliations: mocks.listReconciliations,
  listGateDismissalRestrictions: mocks.list,
  previewGateDismissalRestriction: mocks.preview,
  resolveGateParentRelationship: mocks.resolveParent,
  updateGateDismissalRestriction: mocks.update,
}))

vi.mock('@/lib/api/generated/endpoints/user-controller/user-controller', () => ({
  useListParents: () => ({ data: { content: [] }, isPending: false }),
}))

vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({ has: () => true }),
}))

vi.mock('@/features/academics/options', () => ({
  useSectionOptions: () => ({ sections: [], options: [], loading: false, error: null, refetch: vi.fn() }),
}))

vi.mock('@/features/shared/student-picker', () => ({
  StudentPicker: ({ value, onChange }: { value: string; onChange: (id: string) => void }) => (
    <select aria-label="Student" value={value} onChange={(event) => onChange(event.target.value)}>
      <option value="">Choose a student</option>
      <option value="student-id">Test Student</option>
    </select>
  ),
}))

function renderSettings() {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  })
  return render(
    <QueryClientProvider client={queryClient}>
      <DismissalPolicySettings branchId="11111111-1111-4111-8111-111111111111" />
    </QueryClientProvider>,
  )
}

describe('DismissalPolicySettings', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.list.mockResolvedValue([])
    mocks.listReconciliations.mockResolvedValue({
      content: [],
      page: { size: 20, number: 0, totalElements: 0, totalPages: 0 },
    })
    mocks.create.mockResolvedValue('rule-id')
    mocks.disable.mockResolvedValue(undefined)
    mocks.preview.mockResolvedValue({
      studentProfileId: 'student-id',
      studentName: 'Test Student',
      matches: true,
      evaluatedAt: '2026-12-30T15:00:00Z',
      explanation: 'This rule matches the student at the current branch time and would block ordinary release.',
    })
    mocks.resolveParent.mockResolvedValue(undefined)
    mocks.update.mockResolvedValue('rule-id')
  })

  it('creates a branch-scoped rule from visible controls with nested boolean logic and AM/PM times', async () => {
    const user = userEvent.setup()
    renderSettings()

    await user.click(screen.getByRole('tab', { name: 'Create rule' }))
    expect(screen.queryByRole('textbox', { name: /schema-v2/i })).not.toBeInTheDocument()
    await user.type(screen.getByLabelText('Reason'), 'Early departure restriction')
    await user.click(screen.getByRole('button', { name: 'Add condition' }))
    await user.selectOptions(screen.getByLabelText('Condition'), 'TIME_RANGE')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Start time hour' }), '9')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Start time minute' }), '30')

    await user.click(screen.getByRole('button', { name: 'Add nested group' }))
    const matchControls = screen.getAllByLabelText('Match')
    await user.selectOptions(matchControls[1], 'OR')
    await user.click(screen.getAllByRole('button', { name: 'Add condition' })[0])
    await user.click(screen.getByRole('button', { name: 'Create restriction' }))

    await waitFor(() => expect(mocks.create).toHaveBeenCalledWith(expect.objectContaining({
      targets: [{
        targetType: 'BRANCH',
        targetId: '11111111-1111-4111-8111-111111111111',
      }],
      expression: {
        schemaVersion: 2,
        root: {
          op: 'AND',
          children: [
            { type: 'TIME_RANGE', start: '21:30', end: '18:00' },
            { op: 'OR', children: [{ type: 'WEEKDAY', values: [1, 2, 3, 4, 5] }] },
          ],
        },
      },
    })))
  })

  it('rejects a date range whose start is after its end', async () => {
    const user = userEvent.setup()
    renderSettings()

    await user.click(screen.getByRole('tab', { name: 'Create rule' }))
    await user.click(screen.getByRole('button', { name: 'Add condition' }))
    const conditionSelectors = screen.getAllByLabelText('Condition')
    await user.selectOptions(conditionSelectors[0], 'DATE_RANGE')
    fireEvent.change(screen.getByLabelText('Start date'), { target: { value: '2026-12-31' } })
    fireEvent.change(screen.getByLabelText('End date'), { target: { value: '2026-12-30' } })
    await user.type(screen.getByLabelText('Reason'), 'Date validation')
    await user.click(screen.getByRole('button', { name: 'Create restriction' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('The start date must be on or before the end date.')
    expect(mocks.create).not.toHaveBeenCalled()
  })

  it('resolves a zero-parent-link issue through the linked backend workflow', async () => {
    const user = userEvent.setup()
    mocks.listReconciliations.mockResolvedValue({
      content: [{
        studentProfileId: 'student-id',
        firstName: 'Test',
        lastName: 'Student',
        admissionNumber: 'A-1',
        status: 'ZERO_PARENT_LINK',
        candidates: [{ userId: 'parent-id', firstName: 'Pat', lastName: 'Guardian' }],
      }],
      page: { size: 20, number: 0, totalElements: 1, totalPages: 1 },
    })
    renderSettings()

    await user.click(screen.getByRole('tab', { name: 'Parent accounts' }))
    await user.selectOptions(await screen.findByLabelText('Parent account'), 'parent-id')
    await user.type(screen.getByLabelText('Reason for resolving'), 'Verified with the family')
    await user.click(screen.getByRole('button', { name: 'Resolve' }))

    await waitFor(() => expect(mocks.resolveParent).toHaveBeenCalledWith(
      'student-id',
      'parent-id',
      'Verified with the family',
    ))
  })

  it('disables an active rule only after a reason is confirmed', async () => {
    const user = userEvent.setup()
    mocks.list
      .mockResolvedValueOnce([{
        id: 'rule-id',
        scope: 'BRANCH',
        status: 'ACTIVE',
        reason: 'Early departure restriction',
        expression: { schemaVersion: 2, root: { op: 'AND', children: [{ type: 'WEEKDAY', values: [1] }] } },
        targets: [{ targetType: 'BRANCH', targetId: '11111111-1111-4111-8111-111111111111' }],
      }])
      .mockResolvedValueOnce([])
    renderSettings()

    await user.click(await screen.findByRole('button', { name: 'Disable' }))
    expect(screen.getByText('This rule stays active until you enter a reason and confirm below.')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Reason for disabling'), 'No longer needed')
    await user.click(screen.getByRole('button', { name: 'Confirm disable' }))

    await waitFor(() => expect(mocks.disable).toHaveBeenCalledWith('rule-id', 'No longer needed'))
    expect(await screen.findByRole('status')).toHaveTextContent('Restriction disabled')
  })

  it('edits an existing rule without changing its scope or saved conditions', async () => {
    const user = userEvent.setup()
    const rule = {
      id: 'rule-id',
      scope: 'BRANCH' as const,
      status: 'ACTIVE',
      effectiveStartDate: '2026-12-01',
      effectiveEndDate: '2027-01-31',
      reason: 'Initial rule',
      expression: {
        schemaVersion: 2,
        root: { op: 'AND', children: [{ type: 'WEEKDAY', values: [1, 2, 3, 4, 5] }] },
      },
      targets: [{ targetType: 'BRANCH' as const, targetId: '11111111-1111-4111-8111-111111111111' }],
    }
    mocks.list.mockResolvedValue([rule])
    renderSettings()

    await user.click(await screen.findByRole('button', { name: 'Edit' }))
    await user.clear(screen.getByLabelText('Reason'))
    await user.type(screen.getByLabelText('Reason'), 'Updated rule')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    await waitFor(() => expect(mocks.update).toHaveBeenCalledWith('rule-id', expect.objectContaining({
      reason: 'Updated rule',
      active: true,
      effectiveStartDate: '2026-12-01',
      effectiveEndDate: '2027-01-31',
      targets: rule.targets,
      expression: {
        schemaVersion: 2,
        root: { op: 'AND', children: [{ type: 'WEEKDAY', values: [1, 2, 3, 4, 5] }] },
      },
    })))
  })

  it('previews the unsaved rule against a selected student', async () => {
    const user = userEvent.setup()
    renderSettings()

    await user.click(screen.getByRole('tab', { name: 'Create rule' }))
    await user.click(screen.getByRole('button', { name: 'Add condition' }))
    await user.selectOptions(screen.getByLabelText('Student'), 'student-id')
    await user.click(screen.getByRole('button', { name: 'Preview rule' }))

    await waitFor(() => expect(mocks.preview).toHaveBeenCalledTimes(1))
    expect(mocks.preview.mock.calls[0][0]).toEqual({
      studentProfileId: 'student-id',
      expression: {
        schemaVersion: 2,
        root: { op: 'AND', children: [{ type: 'WEEKDAY', values: [1, 2, 3, 4, 5] }] },
      },
      effectiveStartDate: undefined,
      effectiveEndDate: undefined,
    })
    expect(await screen.findByRole('status')).toHaveTextContent('Test Student: This rule matches')
  })
})
