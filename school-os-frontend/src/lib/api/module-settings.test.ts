import { describe, expect, it } from 'vitest'
import { isModuleEffective, type EffectiveModuleStatus } from '@/lib/api/module-settings'
import { navItemModuleAllowed, type NavItem } from '@/app/navigation'
import { PERMISSION_CODES } from '@/lib/permissions/codes'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { ShieldCheck } from 'lucide-react'

const status = (overrides: Partial<EffectiveModuleStatus>): EffectiveModuleStatus => ({
  moduleCode: 'HOSTEL',
  entitlementCode: 'hostel',
  displayName: 'Hostel management',
  branchId: 'branch-a',
  planEntitled: true,
  orgEnabled: true,
  branchEnabled: true,
  effectiveEnabled: true,
  statusReason: 'ENABLED',
  updatedAt: null,
  ...overrides,
})

describe('S1 shared module activation & permissions', () => {
  it('exposes hostel and transportation entitlements and S1 permissions', () => {
    expect(ENTITLEMENTS.HOSTEL).toBe('hostel')
    expect(ENTITLEMENTS.TRANSPORTATION).toBe('transportation')
    expect(PERMISSION_CODES).toContain('MODULE_SETTINGS_VIEW')
    expect(PERMISSION_CODES).toContain('MODULE_SETTINGS_MANAGE')
    expect(PERMISSION_CODES).toContain('BRANCH_MODULE_SETTINGS_MANAGE')
    expect(PERMISSION_CODES).toContain('HOSTEL_WELFARE_VIEW')
    expect(PERMISSION_CODES).toContain('TRANSPORT_PASSENGER_SCAN')
  })

  it('fails closed when module status list is missing or disabled', () => {
    expect(isModuleEffective(undefined, 'HOSTEL')).toBe(false)
    expect(isModuleEffective([status({ effectiveEnabled: false, statusReason: 'BRANCH_DISABLED' })], 'HOSTEL')).toBe(false)
    expect(isModuleEffective([status({ moduleCode: 'HOSTEL', effectiveEnabled: true })], 'TRANSPORTATION')).toBe(false)
    expect(isModuleEffective([status({ moduleCode: 'HOSTEL', effectiveEnabled: true })], 'HOSTEL')).toBe(true)
  })

  it('gates navigation items independently by managedModule', () => {
    const hostelItem: NavItem = { label: 'Hostel', path: '/hostel', icon: ShieldCheck, managedModule: 'HOSTEL' }
    const regularItem: NavItem = { label: 'Dashboard', path: '', icon: ShieldCheck }
    expect(navItemModuleAllowed(regularItem, undefined)).toBe(true)
    expect(navItemModuleAllowed(hostelItem, undefined)).toBe(false)
    expect(navItemModuleAllowed(hostelItem, new Set(['TRANSPORTATION']))).toBe(false)
    expect(navItemModuleAllowed(hostelItem, new Set(['HOSTEL']))).toBe(true)
  })
})
