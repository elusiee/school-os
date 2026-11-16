import { describe, expect, it } from 'vitest'
import { DEFAULT_BRAND } from '@/features/settings/brand'
import { formatDate, formatDateTime, formatMoney, fullName } from './format'

const loc = DEFAULT_BRAND.localization
describe('formatting follows the school settings', () => {
  it('formats date-only values without shifting the day', () => {
    expect(formatDate('2026-01-01', loc)).toBe('01/01/2026')
    expect(formatDate('2026-01-01', { ...loc, timezone: 'Pacific/Honolulu' })).toBe('01/01/2026')
    expect(formatDate('2026-10-07', { ...loc, dateFormat: 'MM/DD/YYYY' })).toBe('10/07/2026')
    expect(formatDate('2026-10-07', { ...loc, dateFormat: 'YYYY-MM-DD' })).toBe('2026-10-07')
  })
  it('formats timestamps in the school time zone, 24-hour by default', () => {
    expect(formatDateTime('2026-10-07T23:30:00Z', loc)).toBe('08/10/2026 00:30')
    expect(formatDateTime('2026-10-07T13:05:00Z', { ...loc, timeFormat: '12-hour' })).toMatch(/02:05\s?pm/i)
  })
  it('handles missing values', () => { expect(formatDate(null, loc)).toBe('-'); expect(formatDateTime('nope', loc)).toBe('-') })
  it('formats money with the school symbol', () => expect(formatMoney(1234.5, loc)).toBe('₦1,234.50'))
  it('joins names', () => expect(fullName({ firstName: 'Ada', otherNames: 'Ngozi', lastName: 'Obi' })).toBe('Ada Ngozi Obi'))
})
