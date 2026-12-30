import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { AttendancePage } from './attendance-page'

const mocks = vi.hoisted(() => ({
  resolveCard: vi.fn(),
  saveDaily: vi.fn(),
  sections: [{ id: 'section-1', classTeacherId: 'teacher-1', isActive: true }],
  options: [{ value: 'section-1', label: 'Year 7 A' }],
  roster: {
    content: [{ id: 'student-1', firstName: 'Ada', lastName: 'Learner', admissionNumber: 'A-1' }],
  },
  report: { records: [] },
}))

vi.mock('@/features/academics/options', () => ({
  useSectionOptions: () => ({
    sections: mocks.sections,
    options: mocks.options,
    loading: false,
    error: null,
    refetch: vi.fn(),
  }),
}))
vi.mock('@/features/shared/actions', () => ({
  RowMenu: () => null,
  useRun: () => async (action: () => Promise<void>) => action(),
}))
vi.mock('@/features/settings/brand-context', () => ({
  useLocale: () => ({ date: (value: string) => value }),
}))
vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({
    has: (permission: string) => permission === 'ATTENDANCE_MARK',
    hasAny: (permissions: string[]) => permissions.includes('ATTENDANCE_MARK'),
    hasSchoolWide: () => false,
  }),
}))
vi.mock('@/lib/permissions/use-parent-portal', () => ({ useIsParentPortal: () => false }))
vi.mock('@/stores/auth', () => ({
  useAuth: (selector: (state: { user: { id: string } }) => unknown) =>
    selector({ user: { id: 'teacher-1' } }),
}))
vi.mock('@/lib/api/attendance', () => ({
  listAttendanceSubjectAllocations: vi.fn().mockResolvedValue([]),
  resolveAttendanceStudentCard: mocks.resolveCard,
}))
vi.mock('@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller', () => ({
  useLoadDirectory: () => ({
    data: mocks.roster,
    isPending: false,
    isError: false,
    error: null,
    refetch: vi.fn(),
  }),
}))
vi.mock('@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller', () => ({
  useGetMyChildrenCrossBranch: () => ({ data: [], isPending: false, isError: false }),
}))
vi.mock('@/lib/api/generated/endpoints/attendance-controller/attendance-controller', () => ({
  useDeleteAttendance: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useGetMissedAttendanceRecords: () => ({ data: { content: [] }, isPending: false, isError: false }),
  useGetStudentSummary: () => ({ data: undefined, isPending: false, isError: false }),
  useRecordDailyBatch: () => ({ mutateAsync: mocks.saveDaily, isPending: false }),
  useRecordSubjectBatch: () => ({ mutateAsync: vi.fn(), isPending: false }),
  useReportAttendance: () => ({ data: mocks.report, isPending: false, isError: false }),
  useUpdateAttendance: () => ({ mutateAsync: vi.fn(), isPending: false }),
}))
vi.mock('@/components/ui/controls', () => ({
  Combobox: ({ id, value, onChange, options }: {
    id: string
    value: string
    onChange: (value: string) => void
    options: Array<{ value: string; label: string }>
  }) => (
    <select id={id} value={value} onChange={(event) => onChange(event.currentTarget.value)}>
      <option value="">Choose</option>
      {options.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
    </select>
  ),
  Segmented: () => null,
  Select: () => null,
  Tabs: ({ tabs, onChange }: {
    tabs: Array<{ value: string; label: string }>
    onChange: (value: string) => void
  }) => (
    <div role="tablist">
      {tabs.map((tab) => <button key={tab.value} role="tab" onClick={() => onChange(tab.value)}>{tab.label}</button>)}
    </div>
  ),
}))

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><AttendancePage /></QueryClientProvider>)
}

describe('AttendancePage scanner', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.resolveCard.mockResolvedValue({ studentProfileId: 'student-1' })
  })

  it('resolves a HID scan, highlights the roster match, and does not mark attendance', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.selectOptions(screen.getByRole('combobox'), 'section-1')
    const input = await screen.findByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${'A'.repeat(44)}` } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

    await waitFor(() => expect(mocks.resolveCard).toHaveBeenCalledWith({
      token: 'A'.repeat(44),
      classSectionId: 'section-1',
    }))
    expect(await screen.findByText(/Student identified\. Review the highlighted roster row/)).toBeInTheDocument()
    expect(screen.getByText('Ada Learner').closest('[aria-current="true"]')).not.toBeNull()
    expect(mocks.saveDaily).not.toHaveBeenCalled()
  })

  it('rejects malformed or out-of-roster scans without changing the register', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.selectOptions(screen.getByRole('combobox'), 'section-1')
    const input = await screen.findByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))

    fireEvent.change(input, { target: { value: 'not-a-card-token' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    expect(await screen.findByRole('alert')).toHaveTextContent('incomplete or could not be verified')
    expect(mocks.resolveCard).not.toHaveBeenCalled()

    mocks.resolveCard.mockResolvedValueOnce({ studentProfileId: 'student-outside-roster' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${'B'.repeat(44)}` } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    expect(await screen.findByRole('alert')).toHaveTextContent('not on the selected active class roster')
    expect(mocks.saveDaily).not.toHaveBeenCalled()
  })

  it('reports server validation and scope denials without submitting attendance', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.selectOptions(screen.getByRole('combobox'), 'section-1')
    const input = await screen.findByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    mocks.resolveCard.mockRejectedValueOnce(new Error('permission denied'))
    fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${'C'.repeat(44)}` } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

    expect(await screen.findByRole('alert')).toHaveTextContent('incomplete or could not be verified')
    expect(mocks.resolveCard).toHaveBeenCalledWith({
      token: 'C'.repeat(44),
      classSectionId: 'section-1',
    })
    expect(mocks.saveDaily).not.toHaveBeenCalled()
  })

  it('suppresses an in-flight duplicate while accepting a rapid distinct scan', async () => {
    const user = userEvent.setup()
    const pending: Array<(value: { studentProfileId: string }) => void> = []
    mocks.resolveCard.mockImplementation(() => new Promise((resolve) => pending.push(resolve)))
    renderPage()
    await user.selectOptions(screen.getByRole('combobox'), 'section-1')
    const input = await screen.findByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))

    for (const token of ['D'.repeat(44), 'D'.repeat(44), 'E'.repeat(44)]) {
      fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${token}` } })
      fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
      if (token === 'D'.repeat(44)) {
        await waitFor(() => expect(mocks.resolveCard).toHaveBeenCalledOnce())
      }
    }

    await waitFor(() => expect(mocks.resolveCard).toHaveBeenCalledTimes(2))
    expect(mocks.resolveCard).toHaveBeenNthCalledWith(1, {
      token: 'D'.repeat(44),
      classSectionId: 'section-1',
    })
    expect(mocks.resolveCard).toHaveBeenNthCalledWith(2, {
      token: 'E'.repeat(44),
      classSectionId: 'section-1',
    })
    await act(async () => {
      pending.forEach((resolve) => resolve({ studentProfileId: 'student-1' }))
    })
    expect(mocks.saveDaily).not.toHaveBeenCalled()
  })

  it('does not apply an in-flight result after the attendance scanner unmounts', async () => {
    let resolvePending: ((value: { studentProfileId: string }) => void) | undefined
    mocks.resolveCard.mockImplementation(() => new Promise((resolve) => { resolvePending = resolve }))
    const user = userEvent.setup()
    const view = renderPage()
    await user.selectOptions(screen.getByRole('combobox'), 'section-1')
    const input = await screen.findByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${'J'.repeat(44)}` } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    await waitFor(() => expect(mocks.resolveCard).toHaveBeenCalledOnce())

    view.unmount()
    await act(async () => { resolvePending?.({ studentProfileId: 'student-1' }) })
    expect(mocks.saveDaily).not.toHaveBeenCalled()
  })
})
