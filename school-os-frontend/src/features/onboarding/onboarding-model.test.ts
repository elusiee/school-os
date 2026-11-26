import { describe, expect, it } from 'vitest'
import { ALL_ITEMS } from '@/app/navigation'
import { isKnownPermission } from '@/lib/permissions/codes'
import type { Rule } from '@/lib/permissions/use-permissions'
import {
  GROUPS, MIN_STEPS_TO_GUIDE, ROLE_BUNDLES, STEPS, STEP_BY_ID, anyRows, evaluate, isEligible, nextOpen, otherStaff, pickSession, position, roleAssigned, roleNote, roleReady,
  sessionNote, staffAdded, staffNote, type StepId,
} from './onboarding-model'

/** Same meaning as usePermissions().allows, for a plain list of codes. */
const holding = (codes: string[]) => (r: Rule) => {
  const has = (c: string) => codes.includes(c)
  return (!r.permission || has(r.permission)) && (!r.any || r.any.some(has)) && (!r.all || r.all.every(has))
}
const codesOf = (r: Rule) => [...(r.permission ? [r.permission] : []), ...(r.any ?? []), ...(r.all ?? [])]
const EVERYTHING = [...new Set(STEPS.flatMap((s) => codesOf(s.rule)))]
const ids = (xs: { step: { id: StepId } }[]) => xs.map((i) => i.step.id)

describe('the guide content', () => {
  it('has unique steps, each in a known group', () => {
    expect(new Set(STEPS.map((s) => s.id)).size).toBe(STEPS.length)
    for (const s of STEPS) expect(GROUPS.map((g) => g.id)).toContain(s.group)
  })
  it('only asks for permission codes that exist', () => {
    for (const s of STEPS) for (const c of codesOf(s.rule)) expect(isKnownPermission(c), `${s.id}: ${c}`).toBe(true)
    for (const b of ROLE_BUNDLES) for (const c of b.codes) expect(isKnownPermission(c), `${b.name}: ${c}`).toBe(true)
  })
  it('lists prerequisites that exist and come earlier', () => {
    STEPS.forEach((s, i) => {
      for (const p of s.after ?? []) expect(STEPS.findIndex((x) => x.id === p), `${s.id} after ${p}`).toBeLessThan(i)
    })
  })
  it('points every step at a real screen the person is allowed to open', () => {
    for (const s of STEPS) {
      const nav = ALL_ITEMS.find((i) => i.path === s.path)
      expect(nav, `${s.id}: ${s.path}`).toBeTruthy()
      // if the step is theirs to do, the menu rule for its screen must let them in
      expect(holding(codesOf(s.rule))(nav!.rule ?? {}), `${s.id} opens ${s.path}`).toBe(true)
    }
  })
  it('tells people what to do: a reason, ordered actions, and a named button where there is one', () => {
    for (const s of STEPS) {
      expect(s.why.length).toBeGreaterThan(20)
      expect(s.how.length).toBeGreaterThanOrEqual(2)
    }
    for (const id of ['branch', 'session', 'terms', 'classes', 'sections', 'subjects', 'role', 'staff', 'grades', 'students'] as StepId[]) expect(STEP_BY_ID[id].optional).not.toBe(true)
  })
  it('starts with a branch, then organization details, then the school year', () => {
    expect(STEPS.slice(0, 9).map((s) => s.id)).toEqual(['branch', 'organization', 'session', 'terms', 'classes', 'sections', 'subjects', 'role', 'staff'])
  })
  it('cannot be finished by detection alone for steps that have no list to look at', () => {
    for (const id of ['organization', 'verify', 'curriculum', 'assessments', 'fees', 'calendar', 'timetable', 'attendance', 'reportCards', 'news'] as StepId[]) expect(STEP_BY_ID[id].manual).toBe(true)
  })
})

describe('who the guide is for', () => {
  it('needs at least the minimum number of required steps', () => {
    expect(isEligible(holding(EVERYTHING))).toBe(true)
    expect(isEligible(holding([]))).toBe(false)
    expect(isEligible(holding(['STUDENT_VIEW', 'ATTENDANCE_MARK']))).toBe(false)
    expect(MIN_STEPS_TO_GUIDE).toBeGreaterThanOrEqual(3)
  })
  it('a teacher or a bursar never gets it', () => {
    for (const b of ROLE_BUNDLES) expect(isEligible(holding(b.codes)), b.name).toBe(false)
  })
  it('counts only steps they may do, so one or two do not make a guide', () => {
    expect(isEligible(holding(['ACADEMIC_SESSION_VIEW', 'ACADEMIC_SESSION_CREATE', 'TERM_VIEW', 'TERM_CREATE']))).toBe(false)
    expect(isEligible(holding(['ACADEMIC_SESSION_VIEW', 'ACADEMIC_SESSION_CREATE', 'TERM_VIEW', 'TERM_CREATE', 'CLASS_VIEW', 'CLASS_CREATE']))).toBe(true)
  })
})

describe('progress', () => {
  const base = { allows: holding(EVERYTHING), signals: {}, manualDone: [] as string[], skipped: [] as string[] }
  it('starts at the first step with nothing done', () => {
    const p = evaluate(base)
    expect(p.current?.step.id).toBe('branch')
    expect(p.done).toBe(0)
    expect(p.percent).toBe(0)
    expect(p.complete).toBe(false)
    expect(p.eligible).toBe(true)
  })
  it('moves on when the data shows a step is done', () => {
    const p = evaluate({ ...base, signals: { branch: true, session: true } })
    expect(p.current?.step.id).toBe('terms')
    expect(p.items.find((i) => i.step.id === 'session')).toMatchObject({ state: 'done', auto: true })
  })
  it('treats a step whose data is unknown as still to do', () => {
    expect(evaluate({ ...base, signals: { branch: true, session: undefined } }).current?.step.id).toBe('session')
  })
  it('counts a step marked by the person, and says it was not seen in the data', () => {
    const p = evaluate({ ...base, signals: { branch: true, session: true, terms: true, classes: true, sections: true, subjects: true, role: true, staff: true, assign: true }, manualDone: ['curriculum'] })
    expect(p.items.find((i) => i.step.id === 'curriculum')).toMatchObject({ state: 'done', auto: false })
    expect(p.current?.step.id).toBe('grades')
  })
  it('leaves skipped steps out of the way and out of the total', () => {
    const a = evaluate({ ...base, signals: { branch: true } }), b = evaluate({ ...base, signals: { branch: true }, skipped: ['session'] })
    expect(b.current?.step.id).toBe('terms')
    expect(b.total).toBe(a.total - 1)
    expect(b.items.find((i) => i.step.id === 'session')?.state).toBe('skipped')
  })
  it('does not count optional steps until they are done, and is complete without them', () => {
    const required = STEPS.filter((s) => !s.optional).map((s) => s.id)
    const signals = Object.fromEntries(required.filter((id) => !STEP_BY_ID[id].manual).map((id) => [id, true]))
    const p = evaluate({ ...base, signals, manualDone: required.filter((id) => STEP_BY_ID[id].manual) })
    expect(p.complete).toBe(true)
    expect(p.percent).toBe(100)
    expect(p.total).toBe(required.length)
    const q = evaluate({ ...base, signals, manualDone: [...required.filter((id) => STEP_BY_ID[id].manual), 'fees'] })
    expect(q.total).toBe(required.length + 1)
  })
  it('puts a required step before an optional one when choosing what is next', () => {
    const p = evaluate({ ...base, signals: { branch: true, session: true, terms: true, classes: true, sections: true, subjects: true, role: true, staff: true, assign: true } })
    expect(p.current?.step.optional).not.toBe(true)
    expect(p.current?.step.id).toBe('curriculum')
  })
  it('hides steps the person may not do, and counts the rest', () => {
    const p = evaluate({ ...base, allows: holding(['ACADEMIC_SESSION_VIEW', 'ACADEMIC_SESSION_CREATE', 'TERM_VIEW', 'TERM_CREATE', 'CLASS_VIEW', 'CLASS_CREATE']) })
    expect(ids(p.items.filter((i) => i.state === 'todo'))).toEqual(['session', 'terms', 'classes'])
    expect(p.items.find((i) => i.step.id === 'role')?.state).toBe('unavailable')
    expect(p.total).toBe(3)
  })
  it('names earlier steps that are still open', () => {
    const p = evaluate({ ...base, signals: { classes: true } })
    const terms = p.items.find((i) => i.step.id === 'terms')!
    expect(terms.waitingFor.map((s) => s.id)).toEqual(['session'])
    expect(p.items.find((i) => i.step.id === 'session')!.waitingFor).toEqual([])
    const sections = p.items.find((i) => i.step.id === 'sections')!
    expect(sections.waitingFor.map((s) => s.id)).toEqual(['session'])
  })
  it('passes a note along only while the step is still to do', () => {
    const noteOn = evaluate({ ...base, notes: { session: 'hello' } }).items.find((i) => i.step.id === 'session')!
    expect(noteOn.note).toBe('hello')
    const noteOff = evaluate({ ...base, signals: { session: true }, notes: { session: 'hello' } }).items.find((i) => i.step.id === 'session')!
    expect(noteOff.note).toBeUndefined()
  })
})

describe('finding the next step', () => {
  const items = evaluate({ allows: holding(EVERYTHING), signals: { session: true }, manualDone: [], skipped: [] }).items
  it('is the next open step after this one', () => expect(nextOpen(items, 'session')?.step.id).toBe('terms'))
  it('wraps round to an earlier step that is still open', () => {
    const only = evaluate({ allows: holding(EVERYTHING), signals: Object.fromEntries(STEPS.filter((s) => s.id !== 'terms' && !s.manual).map((s) => [s.id, true])), manualDone: STEPS.filter((s) => s.manual).map((s) => s.id), skipped: [] }).items
    expect(nextOpen(only, 'students')?.step.id).toBe('terms')
  })
  it('is null when nothing is open', () => {
    const none = evaluate({ allows: holding(EVERYTHING), signals: Object.fromEntries(STEPS.filter((s) => !s.manual).map((s) => [s.id, true])), manualDone: STEPS.filter((s) => s.manual).map((s) => s.id), skipped: [] }).items
    expect(nextOpen(none, 'session')).toBeNull()
  })
  it('counts "step n of m" over the steps this person can do', () => {
    expect(position(items, 'terms')).toEqual({ n: 3, of: STEPS.filter((s) => !s.optional).length })
  })
})

describe('reading the school data', () => {
  it('anyRows is unknown until the list arrives', () => {
    expect(anyRows(undefined)).toBeUndefined()
    expect(anyRows([])).toBe(false)
    expect(anyRows([{}])).toBe(true)
  })
  it('looks for terms in the current session, else the first live one', () => {
    expect(pickSession([{ id: 'a' }, { id: 'b', isCurrent: true }])?.id).toBe('b')
    expect(pickSession([{ id: 'a', isArchived: true }, { id: 'b' }])?.id).toBe('b')
    expect(pickSession([{ id: 'a', isArchived: true }])?.id).toBe('a')
    expect(pickSession([])).toBeUndefined()
    expect(pickSession(undefined)).toBeUndefined()
  })
  it('warns when sessions exist but none is current', () => {
    expect(sessionNote([{ id: 'a' }])).toMatch(/Make current/)
    expect(sessionNote([{ id: 'a', isCurrent: true }])).toBeUndefined()
    expect(sessionNote([])).toBeUndefined()
  })
  it('counts a role only when the school made it and gave it permissions', () => {
    expect(roleReady(undefined)).toBeUndefined()
    expect(roleReady([{ systemRole: true, permissionCodes: ['A'] }])).toBe(false)
    expect(roleReady([{ systemRole: false, permissionCodes: [] }])).toBe(false)
    expect(roleReady([{ systemRole: false, permissionCodes: ['A'] }])).toBe(true)
    expect(roleNote([{ systemRole: false, permissionCodes: [] }])).toMatch(/no permissions/)
    expect(roleNote([{ systemRole: false, permissionCodes: ['A'] }])).toBeUndefined()
    expect(roleNote([{ systemRole: true, permissionCodes: [] }])).toBeUndefined()
  })
  const me = { id: 'me', email: 'Ada@School.edu' }
  it('ignores the signed-in person, by id or by email, and anyone deactivated', () => {
    const staff = [{ id: 'me', email: 'x@y' }, { id: 'other', email: 'ada@school.edu' }, { id: 'gone', email: 'g@y', active: false }]
    expect(otherStaff(staff, me)).toEqual([])
    expect(staffAdded(staff, me)).toBe(false)
    expect(staffAdded([...staff, { id: 's2', email: 'new@y' }], me)).toBe(true)
    expect(staffAdded(undefined, me)).toBeUndefined()
  })
  it('knows when a role has been given to someone else', () => {
    expect(roleAssigned([{ id: 's2', email: 'n@y', roles: [] }], me)).toBe(false)
    expect(roleAssigned([{ id: 's2', email: 'n@y', roles: ['Teacher'] }], me)).toBe(true)
    expect(roleAssigned([{ id: 'me', email: 'x', roles: ['School admin'] }], me)).toBe(false)
    expect(staffNote([{ id: 's2', email: 'n@y', roles: [] }], me)).toMatch(/no role yet/)
    expect(staffNote([{ id: 's2', email: 'n@y', roles: ['Teacher'] }], me)).toBeUndefined()
  })
})
