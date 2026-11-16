import { describe, expect, it } from 'vitest'
import { serializeParams } from './params'

describe('serializeParams', () => {
  it('flattens a criteria object the way Spring binds it', () => {
    expect(serializeParams({ criteria: { nameOrId: 'ada', classSectionId: 'c1' }, page: 0, size: 20 })).toBe('nameOrId=ada&classSectionId=c1&page=0&size=20')
  })
  it('drops empty values but keeps false and 0', () => {
    expect(serializeParams({ criteria: { nameOrId: '', classId: undefined, hasLinkedParent: false }, page: 0 })).toBe('hasLinkedParent=false&page=0')
  })
  it('repeats array keys', () => expect(serializeParams({ ids: ['a', 'b'] })).toBe('ids=a&ids=b'))
  it('encodes special characters', () => expect(serializeParams({ q: 'a&b c' })).toBe('q=a%26b+c'))
})
