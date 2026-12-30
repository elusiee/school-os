import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { DismissalPolicySettings } from './dismissal-policy-settings'

const mocks = vi.hoisted(() => ({
  create: vi.fn(),
  disable: vi.fn(),
  list: vi.fn(),
}))

vi.mock('@/lib/api/gate', () => ({
  createGateDismissalRestriction: mocks.create,
  disableGateDismissalRestriction: mocks.disable,
  listGateDismissalRestrictions: mocks.list,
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
    mocks.create.mockResolvedValue('rule-id')
    mocks.disable.mockResolvedValue(undefined)
  })

  it('creates a branch-scoped rule from visible controls with nested boolean logic and AM/PM times', async () => {
    const user = userEvent.setup()
    renderSettings()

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
})
