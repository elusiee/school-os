import { describe, expect, it } from 'vitest'
import { ALL_ADMIN_ITEMS, ADMIN_NAV } from './navigation'

describe('commercial navigation', () => {
  it('registers the instalment and override pages with view permissions', () => {
    const instalments = ALL_ADMIN_ITEMS.find((item) => item.path === '/subscription-instalments')
    const overrides = ALL_ADMIN_ITEMS.find((item) => item.path === '/subscription-overrides')
    expect(instalments).toBeDefined()
    expect(instalments?.rule).toEqual({ any: ['SUBSCRIPTION_VIEW'] })
    expect(overrides).toBeDefined()
    expect(overrides?.rule).toEqual({ any: ['SUBSCRIPTION_VIEW'] })
  })

  it('keeps the commercial pages in the SaaS Commercials group', () => {
    const group = ADMIN_NAV.find((g) => g.label === 'SaaS Commercials')
    expect(group?.items.map((i) => i.path)).toEqual(expect.arrayContaining([
      '/plans', '/subscriptions', '/subscription-instalments', '/subscription-overrides', '/payments', '/billing/checkout',
    ]))
  })

  it('does not introduce a student portal route', () => {
    expect(ALL_ADMIN_ITEMS.some((item) => item.path.includes('student-portal'))).toBe(false)
  })
})
