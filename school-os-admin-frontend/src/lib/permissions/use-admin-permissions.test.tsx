import { render, renderHook, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { Can, useAdminPermissions } from './use-admin-permissions'

interface Assignment {
  roleCode?: string
  roleName?: string
  permissions?: { code: string }[] | string[]
}

const mocks = vi.hoisted(() => ({
  assignments: [] as Assignment[],
}))

vi.mock('@/stores/auth', () => ({
  useAdminAuth: (selector: (state: { assignments: Assignment[] }) => unknown) =>
    selector({ assignments: mocks.assignments }),
}))

describe('useAdminPermissions', () => {
  beforeEach(() => {
    mocks.assignments = []
  })

  it('hides everything when the administrator has no assignments', () => {
    const { result } = renderHook(() => useAdminPermissions())

    expect(result.current.isSuperAdmin).toBe(false)
    expect(result.current.has('PLAN_VIEW')).toBe(false)
    expect(result.current.hasAny(['PLAN_VIEW', 'USER_VIEW'])).toBe(false)
    expect(result.current.hasAll(['PLAN_VIEW'])).toBe(false)
    expect(result.current.allows({ permission: 'PLAN_VIEW' })).toBe(false)
    expect(result.current.permissions.size).toBe(0)
  })

  it('resolves has/hasAny/hasAll and rule visibility from granted codes', () => {
    mocks.assignments = [
      {
        roleCode: 'PLATFORM_SUPPORT',
        permissions: [{ code: 'PLAN_VIEW' }, { code: 'USER_VIEW' }],
      },
    ]
    const { result } = renderHook(() => useAdminPermissions())

    expect(result.current.has('PLAN_VIEW')).toBe(true)
    expect(result.current.hasAny(['PLAN_VIEW', 'PAYMENT_VIEW'])).toBe(true)
    expect(result.current.hasAll(['PLAN_VIEW', 'USER_VIEW'])).toBe(true)
    expect(result.current.hasAll(['PLAN_VIEW', 'PAYMENT_VIEW'])).toBe(false)
    expect(result.current.allows({ permission: 'PLAN_VIEW' })).toBe(true)
    expect(result.current.allows({ any: ['PLAN_VIEW', 'PAYMENT_VIEW'] })).toBe(true)
    expect(result.current.allows({ all: ['PLAN_VIEW', 'PAYMENT_VIEW'] })).toBe(false)
    expect(result.current.allows()).toBe(true)
  })

  it('treats a wildcard permission as super admin', () => {
    mocks.assignments = [{ roleCode: 'HELPDESK', permissions: [{ code: '*' }] }]
    const { result } = renderHook(() => useAdminPermissions())

    expect(result.current.isSuperAdmin).toBe(true)
    expect(result.current.has('SYSTEM_MANAGE')).toBe(true)
    expect(result.current.allows({ all: ['SYSTEM_MANAGE', 'ORGANIZATION_PURGE'] })).toBe(true)
  })

  it('treats a SUPER_ADMIN role code or name as super admin', () => {
    mocks.assignments = [
      { roleCode: 'SUPER_ADMIN', permissions: [] },
      { roleName: 'Platform ADMIN_ALL operator', permissions: [] },
    ]
    const { result } = renderHook(() => useAdminPermissions())

    expect(result.current.isSuperAdmin).toBe(true)
    expect(result.current.hasAny(['PLATFORM_DOCS_PUBLISH'])).toBe(true)
  })

  it('renders <Can> children only when the rule is allowed', () => {
    mocks.assignments = [{ roleCode: 'BILLING', permissions: ['PAYMENT_VIEW'] }]

    render(
      <>
        <Can permission="PAYMENT_VIEW" fallback={<span>denied payments</span>}>
          <span>allowed payments</span>
        </Can>
        <Can permission="PAYMENT_MANAGE" fallback={<span>denied management</span>}>
          <span>allowed management</span>
        </Can>
      </>,
    )

    expect(screen.getByText('allowed payments')).toBeInTheDocument()
    expect(screen.getByText('denied management')).toBeInTheDocument()
    expect(screen.queryByText('denied payments')).not.toBeInTheDocument()
    expect(screen.queryByText('allowed management')).not.toBeInTheDocument()
  })
})
