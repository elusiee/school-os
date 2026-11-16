import { describe, expect, it } from 'vitest'
import { endOfDay, isFiltered, noFilters, oneLine, prettyDetails, rangeOk, shortId, startOfDay, toLogParams } from './audit-model'

describe('audit filters', () => {
  it('turns a chosen day into the start and end of that day', () => {
    expect(startOfDay('2026-11-05')).toBe(new Date(2026, 10, 5, 0, 0, 0, 0).toISOString())
    expect(endOfDay('2026-11-05')).toBe(new Date(2026, 10, 5, 23, 59, 59, 999).toISOString())
    expect(startOfDay('')).toBeUndefined()
    expect(startOfDay('05/11/2026')).toBeUndefined()
    expect(endOfDay('nonsense')).toBeUndefined()
  })
  it('accepts a range only when it does not run backwards', () => {
    expect(rangeOk({ from: '2026-11-01', to: '2026-11-05' })).toBe(true)
    expect(rangeOk({ from: '2026-11-05', to: '2026-11-05' })).toBe(true)
    expect(rangeOk({ from: '2026-11-06', to: '2026-11-05' })).toBe(false)
    expect(rangeOk({ from: '', to: '2026-11-05' })).toBe(true)
    expect(rangeOk({ from: '2026-11-06', to: '' })).toBe(true)
  })
  it('sends only the filters that are filled in', () => {
    expect(toLogParams(noFilters, 0, 20)).toEqual({ page: 0, size: 20 })
    expect(toLogParams({ action: ' LOGIN ', entityType: '', from: '', to: '' }, 2, 20)).toEqual({ page: 2, size: 20, action: 'LOGIN' })
    expect(toLogParams({ action: '', entityType: 'Student', from: '2026-11-01', to: '2026-11-02' }, 0, 20)).toEqual({
      page: 0, size: 20, entityType: 'Student',
      from: new Date(2026, 10, 1, 0, 0, 0, 0).toISOString(), to: new Date(2026, 10, 2, 23, 59, 59, 999).toISOString(),
    })
  })
  it('knows when any filter is set', () => {
    expect(isFiltered(noFilters)).toBe(false)
    expect(isFiltered({ ...noFilters, action: '  ' })).toBe(false)
    expect(isFiltered({ ...noFilters, to: '2026-11-02' })).toBe(true)
  })
})

describe('audit text', () => {
  it('shortens IDs and tolerates a missing one', () => {
    expect(shortId('aaaaaaaa-1111-2222-3333-444444444444')).toBe('aaaaaaaa')
    expect(shortId(undefined)).toBe('')
  })
  it('lays out JSON details and leaves other text as it is', () => {
    expect(prettyDetails('{"a":1}')).toBe('{\n  "a": 1\n}')
    expect(prettyDetails('Signed in')).toBe('Signed in')
    expect(prettyDetails('[broken')).toBe('[broken')
    expect(prettyDetails(undefined)).toBe('')
  })
  it('folds details onto one line for the table', () => {
    expect(oneLine('a\n  b   c')).toBe('a b c')
    expect(oneLine(undefined)).toBe('')
  })
})
