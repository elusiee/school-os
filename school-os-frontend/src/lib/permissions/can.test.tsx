import { act, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it } from 'vitest'
import { Can } from './use-permissions'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'

const set = (assignments: never[], branch: string | null) => { useAuth.setState({ assignments }); useWorkspace.setState({ activeBranchId: branch }) }
beforeEach(() => set([], null))

describe('<Can>', () => {
  it('shows protected content when the permission is held', () => {
    set([{ assignmentId: '1', role: { name: 'x' }, scope: { type: 'ORGANIZATION' }, permissions: ['STUDENT_CREATE'] }] as never[], 'b1')
    render(<Can permission="STUDENT_CREATE"><button>Enroll student</button></Can>)
    expect(screen.getByRole('button', { name: 'Enroll student' })).toBeInTheDocument()
  })
  it('hides it, and shows the fallback, when it is not', () => {
    render(<Can permission="STUDENT_CREATE" fallback={<span>No access</span>}><button>Enroll student</button></Can>)
    expect(screen.queryByRole('button', { name: 'Enroll student' })).toBeNull()
    expect(screen.getByText('No access')).toBeInTheDocument()
  })
  it('follows the active branch', () => {
    const a = [{ assignmentId: '1', scope: { type: 'BRANCH', branch: { id: 'b1', name: 'One' } }, permissions: ['PAYMENT_VIEW'] }] as never[]
    set(a, 'b1')
    const { rerender } = render(<Can permission="PAYMENT_VIEW"><p>Payments</p></Can>)
    expect(screen.getByText('Payments')).toBeInTheDocument()
    act(() => set(a, 'b2'))
    rerender(<Can permission="PAYMENT_VIEW"><p>Payments</p></Can>)
    expect(screen.queryByText('Payments')).toBeNull()
  })
  it('supports any / all / prefix rules', () => {
    set([{ assignmentId: '1', scope: { type: 'ORGANIZATION' }, permissions: ['REPORT_PRINT'] }] as never[], null)
    render(<><Can any={['A', 'REPORT_PRINT']}><p>any</p></Can><Can all={['REPORT_PRINT', 'B']}><p>all</p></Can><Can prefix={['REPORT_']}><p>prefix</p></Can></>)
    expect(screen.getByText('any')).toBeInTheDocument()
    expect(screen.queryByText('all')).toBeNull()
    expect(screen.getByText('prefix')).toBeInTheDocument()
  })
  it('requires an organization-scoped assignment for school-wide rules', () => {
    const branch = [{ assignmentId: 'b1', scope: { type: 'BRANCH', branch: { id: 'b1', name: 'One' } }, permissions: ['SCHOOL_EXPORT'] }] as never[]
    set(branch, 'b1')
    const { rerender } = render(<Can schoolWide="SCHOOL_EXPORT"><p>Export school</p></Can>)
    expect(screen.queryByText('Export school')).toBeNull()

    set([{ assignmentId: 'org', scope: { type: 'ORGANIZATION' }, permissions: ['SCHOOL_EXPORT'] }] as never[], 'b1')
    rerender(<Can schoolWide="SCHOOL_EXPORT"><p>Export school</p></Can>)
    expect(screen.getByText('Export school')).toBeInTheDocument()
  })
  it('allows school-wide alternatives without accepting branch-scoped grants', () => {
    set([{ assignmentId: 'branch', scope: { type: 'BRANCH', branch: { id: 'b1', name: 'One' } }, permissions: ['SCHOOL_SETTINGS_VIEW'] }] as never[], 'b1')
    const { rerender } = render(<Can schoolWideAny={['SCHOOL_SETTINGS_VIEW', 'SCHOOL_SETTINGS_UPDATE']}><p>Subscription</p></Can>)
    expect(screen.queryByText('Subscription')).toBeNull()

    set([{ assignmentId: 'org', scope: { type: 'ORGANIZATION' }, permissions: ['SCHOOL_SETTINGS_VIEW'] }] as never[], 'b1')
    rerender(<Can schoolWideAny={['SCHOOL_SETTINGS_VIEW', 'SCHOOL_SETTINGS_UPDATE']}><p>Subscription</p></Can>)
    expect(screen.getByText('Subscription')).toBeInTheDocument()
  })
})
