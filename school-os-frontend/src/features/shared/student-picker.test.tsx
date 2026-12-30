import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { StudentPicker } from './student-picker'

const mocks = vi.hoisted(() => ({
  students: [
    { id: 'student-on-campus', firstName: 'Already', lastName: 'Arrived', admissionNumber: 'A-1' },
    { id: 'student-not-arrived', firstName: 'Not', lastName: 'Arrived', admissionNumber: 'N-1' },
  ],
}))

vi.mock('@/hooks/use-debounced', () => ({ useDebounced: (value: string) => value }))
vi.mock('@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller', () => ({
  useLoadDirectory: () => ({ data: { content: mocks.students }, isFetching: false }),
}))

describe('StudentPicker', () => {
  beforeEach(() => {
    mocks.students = [
      { id: 'student-on-campus', firstName: 'Already', lastName: 'Arrived', admissionNumber: 'A-1' },
      { id: 'student-not-arrived', firstName: 'Not', lastName: 'Arrived', admissionNumber: 'N-1' },
    ]
  })

  it('omits excluded students from the searchable options', async () => {
    const user = userEvent.setup()
    render(
      <StudentPicker
        value=""
        onChange={vi.fn()}
        excludeStudentIds={new Set(['student-on-campus'])}
      />,
    )

    await user.click(screen.getByRole('combobox'))
    expect(screen.queryByRole('option', { name: /Already Arrived/ })).not.toBeInTheDocument()
    expect(screen.getByRole('option', { name: /Not Arrived/ })).toBeInTheDocument()
  })

  it('clears a selection if it becomes excluded after the roster refreshes', async () => {
    const user = userEvent.setup()
    const Wrapper = ({ excluded }: { excluded: ReadonlySet<string> }) => {
      const [value, setValue] = useState('')
      return (
        <StudentPicker
          value={value}
          onChange={(id) => setValue(id)}
          excludeStudentIds={excluded}
        />
      )
    }
    const view = render(<Wrapper excluded={new Set()} />)
    await user.click(screen.getByRole('combobox'))
    await user.click(screen.getByRole('option', { name: /Already Arrived/ }))
    expect(screen.getByRole('combobox')).toHaveValue('Already Arrived')

    view.rerender(<Wrapper excluded={new Set(['student-on-campus'])} />)

    expect(screen.getByRole('combobox')).toHaveValue('')
  })
})
