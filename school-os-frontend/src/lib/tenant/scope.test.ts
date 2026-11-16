import { describe, expect, it } from 'vitest'
import { scope } from './scope'

describe('scope', () => {
  it('keeps the branch when the same school is applied again (every page navigation does this)', () => {
    scope.setSlug('greenfield-academy')
    scope.setBranchId('b1')
    scope.setSlug('greenfield-academy')
    expect(scope.getBranchId()).toBe('b1')
  })
  it('drops the branch when the school changes, or is cleared', () => {
    scope.setSlug('greenfield-academy')
    scope.setBranchId('b1')
    scope.setSlug('riverside-college')
    expect(scope.getBranchId()).toBeNull()
    scope.setBranchId('b2')
    scope.setSlug(null)
    expect(scope.getBranchId()).toBeNull()
  })
})
