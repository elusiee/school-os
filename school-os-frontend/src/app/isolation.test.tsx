import { act, render } from '@testing-library/react'
import { useQueryClient, type QueryClient } from '@tanstack/react-query'
import { beforeEach, describe, expect, it } from 'vitest'
import { ScopedQueryProvider } from './scoped-query'
import { useAuth } from '@/stores/auth'
import { tokens } from '@/lib/auth/tokens'
import { scope } from '@/lib/tenant/scope'

let latest: QueryClient
function Probe() { latest = useQueryClient(); return null }

describe('branch and school isolation', () => {
  it('throws away cached data when the active branch changes', () => {
    const { rerender } = render(<ScopedQueryProvider scopeKey="school|user|branch-A"><Probe /></ScopedQueryProvider>)
    const clientA = latest
    clientA.setQueryData(['students'], ['Ada from branch A'])
    rerender(<ScopedQueryProvider scopeKey="school|user|branch-B"><Probe /></ScopedQueryProvider>)
    expect(latest).not.toBe(clientA)
    expect(latest.getQueryData(['students'])).toBeUndefined()
    expect(clientA.getQueryData(['students'])).toBeUndefined() // old cache is cleared, not just hidden
  })
  it('keeps the cache while nothing changes', () => {
    const { rerender } = render(<ScopedQueryProvider scopeKey="s|u|A"><Probe /></ScopedQueryProvider>)
    latest.setQueryData(['x'], 1)
    rerender(<ScopedQueryProvider scopeKey="s|u|A"><Probe /></ScopedQueryProvider>)
    expect(latest.getQueryData(['x'])).toBe(1)
  })
  it('does not reuse data across schools or users', () => {
    const { rerender } = render(<ScopedQueryProvider scopeKey="school-a|u1|b"><Probe /></ScopedQueryProvider>)
    latest.setQueryData(['students'], ['private'])
    rerender(<ScopedQueryProvider scopeKey="school-b|u1|b"><Probe /></ScopedQueryProvider>)
    expect(latest.getQueryData(['students'])).toBeUndefined()
    rerender(<ScopedQueryProvider scopeKey="school-b|u2|b"><Probe /></ScopedQueryProvider>)
    expect(latest.getQueryData(['students'])).toBeUndefined()
  })
})

describe('switching school', () => {
  beforeEach(() => { tokens.clearAccess(); useAuth.setState({ tenantSlug: null, status: 'idle' }) })
  it('drops the session and token of the previous school', () => {
    scope.setSlug('school-a')
    useAuth.getState().switchTenant('school-a')
    tokens.setAccess('token-a', 'school-a')
    useAuth.setState({ status: 'authenticated', assignments: [{ assignmentId: 'x', permissions: ['STUDENT_VIEW'] }] })
    act(() => { scope.setSlug('school-b'); useAuth.getState().switchTenant('school-b') })
    expect(tokens.getAccess()).toBeNull()
    expect(useAuth.getState().status).toBe('idle')
    expect(useAuth.getState().assignments).toEqual([])
    expect(scope.getBranchId()).toBeNull()
  })
})
