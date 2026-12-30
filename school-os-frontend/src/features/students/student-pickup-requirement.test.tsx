import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { StudentPickupRequirement } from './student-pickup-requirement'

const mocks = vi.hoisted(() => ({
  get: vi.fn(),
  update: vi.fn(),
  required: false,
  effectiveRequired: false,
  policyAvailable: true,
}))

vi.mock('@/lib/api/gate', () => ({
  getStudentPickupRequirement: mocks.get,
  updateStudentPickupRequirement: mocks.update,
}))

function renderPanel() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <StudentPickupRequirement studentId="student-1" />
    </QueryClientProvider>,
  )
}

describe('StudentPickupRequirement', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.required = false
    mocks.effectiveRequired = false
    mocks.policyAvailable = true
    mocks.get.mockImplementation(async () => ({
      required: mocks.required,
      ruleId: mocks.required ? 'rule-1' : null,
      effectiveStartDate: null,
      effectiveEndDate: null,
      reason: mocks.required ? 'School decision' : null,
      effectivePickupRequired: mocks.effectiveRequired,
      policyEvaluationAvailable: mocks.policyAvailable,
      ordinaryReleaseBlocked: false,
      policyExplanation: mocks.effectiveRequired ? 'A pickup requirement applies.' : 'No pickup requirement applies.',
    }))
    mocks.update.mockImplementation(async (_studentId: string, request: { required: boolean }) => {
      mocks.required = request.required
      return 'rule-1'
    })
  })

  it('turns on the individual student requirement with an audit reason', async () => {
    const user = userEvent.setup()
    renderPanel()

    await user.click(await screen.findByRole('checkbox', { name: /Require authorized pickup verification/ }))
    await user.type(screen.getByLabelText(/Reason for this change/), 'School safety decision')
    await user.click(screen.getByRole('button', { name: 'Save pickup requirement' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Pickup verification is now required for this student.')
    expect(mocks.update).toHaveBeenCalledWith('student-1', {
      required: true,
      reason: 'School safety decision',
    })
  })

  it('turns off the individual student requirement while preserving the reason requirement', async () => {
    mocks.required = true
    const user = userEvent.setup()
    renderPanel()

    const toggle = await screen.findByRole('checkbox', { name: /Require authorized pickup verification/ })
    expect(toggle).toBeChecked()
    await user.click(toggle)
    expect(screen.getByRole('button', { name: 'Save pickup requirement' })).toBeDisabled()
    await user.type(screen.getByLabelText(/Reason for this change/), 'Remove this school rule')
    await user.click(screen.getByRole('button', { name: 'Save pickup requirement' }))

    expect(await screen.findByRole('status')).toHaveTextContent('The student-specific pickup verification requirement is off.')
    expect(mocks.update).toHaveBeenCalledWith('student-1', {
      required: false,
      reason: 'Remove this school rule',
    })
  })

  it('shows effective pickup verification even when the school-specific rule is off', async () => {
    mocks.effectiveRequired = true
    renderPanel()

    expect(await screen.findByText('Pickup verification on')).toBeInTheDocument()
    expect(screen.getByText('Off (default)')).toBeInTheDocument()
  })
})
