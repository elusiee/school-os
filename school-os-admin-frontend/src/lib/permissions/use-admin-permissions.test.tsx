import { render, renderHook, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { AdminAuthorizationAssignment } from '@/stores/auth'
import { Can, useAdminPermissions } from './use-admin-permissions'

const mocks = vi.hoisted(() => ({
  assignments: [] as AdminAuthorizationAssignment[],
}))

vi.mock('@/stores/auth', () => ({
  useAdminAuth: (selector: (state: { assignments: AdminAuthorizationAssignment[] }) => unknown) =>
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
        roleName: 'Support',
        roleCode: 'PLATFORM_SUPPORT',
        permissions: [{ id: 'p1', code: 'PLAN_VIEW' }, { id: 'p2', code: 'USER_VIEW' }],
        roleId: 'support',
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

  it('does not infer permissions from wildcard or unknown permission codes', () => {
    mocks.assignments = [{
      roleName: 'Helpdesk',
      roleCode: 'HELPDESK',
      roleId: 'helpdesk',
      permissions: [{ id: 'p1', code: '*' }, { id: 'p2', code: 'ADMIN_ALL' }],
    }]
    const { result } = renderHook(() => useAdminPermissions())

    expect(result.current.isSuperAdmin).toBe(false)
    expect(result.current.has('SYSTEM_MANAGE')).toBe(false)
    expect(result.current.allows({ all: ['SYSTEM_MANAGE', 'ORGANIZATION_PURGE'] })).toBe(false)
  })

  it('does not infer super-admin identity from similar role labels', () => {
    mocks.assignments = [
      { roleId: 'custom', roleName: 'Platform SUPER_ADMIN operator', roleCode: 'CUSTOM', permissions: [] },
    ]
    const { result } = renderHook(() => useAdminPermissions())

    expect(result.current.isSuperAdmin).toBe(false)
    expect(result.current.hasAny(['PLATFORM_DOCS_PUBLISH'])).toBe(false)
    expect(result.current.allows({ permission: 'ADMIN_MANAGE' })).toBe(false)
  })

  it('does not infer permissions from the exact super-admin role identity', () => {
    mocks.assignments = [
      { roleId: 'super', roleName: 'Super Admin', roleCode: 'SUPER_ADMIN', permissions: [] },
    ]
    const { result } = renderHook(() => useAdminPermissions())

    expect(result.current.isSuperAdmin).toBe(true)
    expect(result.current.hasAny(['PLATFORM_DOCS_PUBLISH'])).toBe(false)
    expect(result.current.allows({ permission: 'ADMIN_MANAGE' })).toBe(false)
  })

  it('renders <Can> children only when the rule is allowed', () => {
    mocks.assignments = [{
      roleId: 'billing',
      roleName: 'Billing',
      roleCode: 'BILLING',
      permissions: [{ id: 'payment-view', code: 'PAYMENT_VIEW' }],
    }]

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
