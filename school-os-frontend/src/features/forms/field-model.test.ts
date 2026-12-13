import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { describe, expect, it } from 'vitest'
import type { FieldResponse } from '@/lib/api/generated/model'
import {
  accessAudienceSummary, activeFields, audienceLabel, buildCreatePayload, buildUpdatePayload, draftErrors, draftFromField,
  emptyDraft, formActions, formatAnswer, formatFormRoleName, formSharePath, initialValues,
  isoToLocalInput, localErrors, localInputToIso, mapServerErrors, moveItem, suggestKey, toFieldCreate, toFieldUpdate, visibleFields,
} from './field-model'

const f = (over: Partial<FieldResponse>): FieldResponse => ({ id: over.fieldKey, fieldKey: 'k', label: 'K', type: 'TEXT', active: true, required: false, sensitive: false, sortOrder: 0, ...over })
const fields: FieldResponse[] = [
  f({ fieldKey: 'weight', label: 'Weight', type: 'NUMBER', sortOrder: 3 }),
  f({ fieldKey: 'blood', label: 'Blood group', type: 'SELECT', options: ['O+', 'A+'], required: true, sortOrder: 1 }),
  f({ fieldKey: 'dob', label: 'Birthday', type: 'DATE', sortOrder: 2 }),
  f({ fieldKey: 'bus', label: 'Uses bus', type: 'BOOLEAN', sortOrder: 4 }),
  f({ fieldKey: 'topics', label: 'Topics', type: 'MULTI_SELECT', options: ['a', 'b'], sortOrder: 5 }),
  f({ fieldKey: 'old', label: 'Old', active: false, sortOrder: 0 }),
  f({ fieldKey: 'secret', label: 'Secret', sensitive: true, sortOrder: 6 }),
]

describe('which fields to show', () => {
  it('keeps active fields only, in the school order', () => {
    expect(activeFields(fields).map((x) => x.fieldKey)).toEqual(['blood', 'dob', 'weight', 'bus', 'topics', 'secret'])
  })
  it('skips a sensitive field on edit without access, but offers it on create', () => {
    expect(visibleFields(fields, { canSeeSensitive: false, editing: true }).map((x) => x.fieldKey)).not.toContain('secret')
    expect(visibleFields(fields, { canSeeSensitive: false, editing: false }).map((x) => x.fieldKey)).toContain('secret')
    expect(visibleFields(fields, { canSeeSensitive: true, editing: true }).map((x) => x.fieldKey)).toContain('secret')
  })
})

describe('what is sent', () => {
  it('uses JSON types and leaves empty values out when creating', () => {
    expect(buildCreatePayload(fields, { blood: 'O+', weight: '42.5', dob: '2014-03-09', bus: false, topics: ['a'], secret: '   ', old: 'ignored' }))
      .toEqual({ blood: 'O+', weight: 42.5, dob: '2014-03-09', bus: false, topics: ['a'] })
    expect(buildCreatePayload(fields, {})).toBeUndefined()
    expect(buildCreatePayload(fields, { topics: [] })).toBeUndefined()
  })
  it('sends only what changed when editing, and null when a saved value is cleared', () => {
    const saved = { blood: 'O+', weight: 40, topics: ['a', 'b'] }
    const typed = initialValues(activeFields(fields), saved)
    expect(buildUpdatePayload(fields, typed, saved)).toBeUndefined()
    expect(buildUpdatePayload(fields, { ...typed, weight: '41' }, saved)).toEqual({ weight: 41 })
    const cleared = { ...typed }
    delete cleared.weight
    expect(buildUpdatePayload(fields, cleared, saved)).toEqual({ weight: null })
    expect(buildUpdatePayload(fields, { ...typed, topics: ['b', 'a'] }, saved)).toBeUndefined()
    expect(buildUpdatePayload(fields, { ...typed, topics: ['a'] }, saved)).toEqual({ topics: ['a'] })
  })
  it('never sends keys that are not active fields', () => {
    expect(buildUpdatePayload(fields, { old: 'x' }, { old: 'y' })).toBeUndefined()
  })
})

describe('local checks', () => {
  it('requires required fields when creating', () => {
    expect(localErrors(fields, {}, 'create')).toEqual({ blood: 'This field is required.' })
  })
  it('on edit only complains when a saved required value is cleared', () => {
    expect(localErrors(fields, {}, 'edit', {})).toEqual({})
    expect(localErrors(fields, {}, 'edit', { blood: 'O+' })).toEqual({ blood: 'This field is required.' })
  })
  it('rejects text in a number field', () => {
    expect(localErrors(fields, { blood: 'O+', weight: 'abc' }, 'create')).toEqual({ weight: 'Enter a number.' })
  })
})

describe('showing answers', () => {
  it('formats for people', () => {
    expect(formatAnswer({ type: 'TEXT' }, undefined)).toBe('-')
    expect(formatAnswer({ type: 'TEXT' }, '')).toBe('-')
    expect(formatAnswer({ type: 'MULTI_SELECT' }, ['a', 'b'])).toBe('a, b')
    expect(formatAnswer({ type: 'BOOLEAN' }, true)).toBe('Yes')
    expect(formatAnswer({ type: 'BOOLEAN' }, false)).toBe('No')
    expect(formatAnswer({ type: 'NUMBER' }, 0)).toBe('0')
  })
})

const reject = (data: unknown, status = 400) => {
  const cfg = {} as InternalAxiosRequestConfig
  return new AxiosError('x', undefined, cfg, null, { data, status, statusText: '', headers: {}, config: cfg })
}

describe('server errors', () => {
  it('puts messages under their inputs and flags a stale definition', () => {
    const m = mapServerErrors(reject({ message: 'Validation failed', errors: { 'customFields.blood': 'Must be one of the options.', 'customFields.gone': 'Unknown field.', email: 'Taken' } }), 'customFields')
    expect(m.byKey).toEqual({ blood: 'Must be one of the options.' })
    expect(m.rest).toEqual({ email: 'Taken' })
    expect(m.stale).toBe(true)
  })
  it('understands answers.<key>', () => {
    expect(mapServerErrors(reject({ errors: { 'answers.nick': 'Required.' } }), 'answers').byKey).toEqual({ nick: 'Required.' })
  })
})

describe('field builder', () => {
  it('suggests a key from the label', () => {
    expect(suggestKey('Blood group')).toBe('blood_group')
    expect(suggestKey('  Père & Mère  ')).toBe('pere_mere')
    expect(suggestKey('2nd language')).toBe('field_2nd_language')
    expect(suggestKey('???')).toBe('')
  })
  it('only sends settings that fit the type', () => {
    const d = { ...emptyDraft(), fieldKey: 'age', label: 'Age', type: 'NUMBER' as const, minValue: '3', maxValue: '30', minLength: '5', options: ['x'] }
    expect(toFieldCreate(d)).toMatchObject({ fieldKey: 'age', type: 'NUMBER', minValue: 3, maxValue: 30 })
    expect(toFieldCreate(d)).not.toHaveProperty('minLength')
    expect(toFieldCreate(d)).not.toHaveProperty('options')
    const sel = { ...emptyDraft(), fieldKey: 's', label: 'S', type: 'SELECT' as const, options: [' a ', '', 'b'] }
    expect(toFieldCreate(sel).options).toEqual(['a', 'b'])
  })
  it('update carries no key or type', () => {
    const upd = toFieldUpdate(draftFromField(f({ fieldKey: 'x', label: 'X' })))
    expect(upd).not.toHaveProperty('fieldKey')
    expect(upd).not.toHaveProperty('type')
  })
  it('checks the draft', () => {
    expect(draftErrors(emptyDraft(), true)).toMatchObject({ label: 'Enter a label.', fieldKey: 'Enter a key.' })
    expect(draftErrors({ ...emptyDraft(), label: 'L', fieldKey: 'Bad Key' }, true).fieldKey).toBeTruthy()
    expect(draftErrors({ ...emptyDraft(), label: 'L', type: 'SELECT', options: ['a', 'a'] }, false).options).toBe('Each option must be different.')
    expect(draftErrors({ ...emptyDraft(), label: 'L', type: 'SELECT', options: [] }, false).options).toBe('Add at least one option.')
  })
  it('moves items and stays put at the ends', () => {
    expect(moveItem([1, 2, 3], 1, -1)).toEqual([2, 1, 3])
    const same = [1, 2]
    expect(moveItem(same, 0, -1)).toBe(same)
  })
})

describe('form state', () => {
  it('offers only valid actions', () => {
    expect(formActions({ purpose: 'STANDALONE', status: 'DRAFT', fields: [] })).toMatchObject({ canPublish: true, publishBlocked: true, canClose: false, canArchive: true })
    expect(formActions({ purpose: 'STANDALONE', status: 'PUBLISHED', fields: [f({})] })).toMatchObject({ canPublish: false, canClose: true, publishBlocked: false })
    expect(formActions({ purpose: 'STANDALONE', status: 'CLOSED', fields: [f({})] })).toMatchObject({ canPublish: true, publishLabel: 'Reopen' })
    expect(formActions({ purpose: 'STANDALONE', status: 'ARCHIVED', fields: [] })).toMatchObject({ canEditFields: false, canArchive: false })
    expect(formActions({ purpose: 'USER_REGISTRATION', status: 'PUBLISHED', fields: [] })).toMatchObject({ builtIn: true, canEditFields: true, canClose: false, canArchive: false, canEditDetails: false })
  })
  it('round-trips date-times', () => {
    const iso = '2026-12-01T09:30:00.000Z'
    expect(localInputToIso(isoToLocalInput(iso))).toBe(iso)
    expect(localInputToIso('')).toBeUndefined()
    expect(isoToLocalInput(undefined)).toBe('')
  })

  it('formats access mode, audience summary and share paths', () => {
    expect(formatFormRoleName('SCHOOL_ADMINISTRATOR')).toBe('School Administrator')
    expect(formatFormRoleName('Robotics Mentor')).toBe('Robotics Mentor')
    expect(accessAudienceSummary({ accessMode: 'PUBLIC', audienceMode: 'ALL', targetRoles: [] })).toBe('Public · Everyone')
    expect(accessAudienceSummary({ accessMode: 'PRIVATE', audienceMode: 'ALL', targetRoles: [] })).toBe('Private · Everyone')
    expect(accessAudienceSummary({
      accessMode: 'PRIVATE',
      audienceMode: 'SELECTED',
      targetRoles: [{ id: 'r1', name: 'TEACHER' }, { id: 'r2', name: 'PRINCIPAL' }],
    })).toBe('Private · Teacher, Principal')
    expect(audienceLabel({
      accessMode: 'PUBLIC',
      audienceMode: 'SELECTED',
      targetRoles: [{ id: 'r1', name: 'TEACHER' }],
    })).toBe('Selected Roles')
    expect(formSharePath('greenfield', 'f1', 'PUBLIC', 'b1')).toBe('/greenfield/public/forms/f1?branchId=b1')
    expect(formSharePath('greenfield', 'f1', 'PRIVATE', 'b1')).toBe('/greenfield/forms/f1/fill')
  })
})
