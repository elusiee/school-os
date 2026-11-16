import { beforeEach, describe, expect, it } from 'vitest'
import { resetGuide, useGuide } from './onboarding-store'

const KEY = 'aula:guide:s1:u1'
const saved = () => JSON.parse(window.localStorage.getItem(KEY) ?? 'null')

describe('guide store', () => {
  beforeEach(() => resetGuide())

  it('starts empty and remembers nothing until something changes', () => {
    useGuide.getState().load('s1:u1')
    expect(useGuide.getState()).toMatchObject({ manualDone: [], skipped: [], hidden: false, welcomed: false })
    expect(saved()).toBeNull()
  })
  it('remembers steps marked done, skipped, hidden and welcomed, for this school and person', () => {
    const g = useGuide.getState()
    g.load('s1:u1')
    g.markDone('verify'); g.skip('fees'); g.hide(); g.closeWelcome()
    expect(saved()).toEqual({ manualDone: ['verify'], skipped: ['fees'], hidden: true, welcomed: true })
  })
  it('marking done clears a skip, and undo takes it back', () => {
    const g = useGuide.getState()
    g.load('s1:u1')
    g.skip('verify'); g.markDone('verify')
    expect(useGuide.getState().skipped).toEqual([])
    g.unmark('verify')
    expect(useGuide.getState().manualDone).toEqual([])
    g.skip('verify'); g.unskip('verify')
    expect(useGuide.getState().skipped).toEqual([])
  })
  it('does not list a step twice', () => {
    const g = useGuide.getState()
    g.load('s1:u1')
    g.markDone('verify'); g.markDone('verify')
    expect(useGuide.getState().manualDone).toEqual(['verify'])
  })
  it('keeps each school and person apart', () => {
    const g = useGuide.getState()
    g.load('s1:u1'); g.markDone('verify')
    g.load('s1:u2')
    expect(useGuide.getState().manualDone).toEqual([])
    g.load('s1:u1')
    expect(useGuide.getState().manualDone).toEqual(['verify'])
  })
  it('hide closes the panel and reopen brings the guide and panel back', () => {
    const g = useGuide.getState()
    g.load('s1:u1'); g.setPanel(true); g.hide()
    expect(useGuide.getState()).toMatchObject({ hidden: true, panelOpen: false })
    g.reopen()
    expect(useGuide.getState()).toMatchObject({ hidden: false, panelOpen: true })
    expect(saved().hidden).toBe(false)
  })
  it('does not remember the open panel or the step being shown', () => {
    const g = useGuide.getState()
    g.load('s1:u1'); g.setPanel(true); g.focus('terms'); g.markDone('verify')
    expect(Object.keys(saved()).sort()).toEqual(['hidden', 'manualDone', 'skipped', 'welcomed'])
    g.load('s1:u2'); g.load('s1:u1')
    expect(useGuide.getState()).toMatchObject({ panelOpen: false, focusId: null })
  })
  it('survives damaged saved data', () => {
    window.localStorage.setItem(KEY, '{not json')
    useGuide.getState().load('s1:u1')
    expect(useGuide.getState().manualDone).toEqual([])
    window.localStorage.setItem('aula:guide:s1:u3', JSON.stringify({ manualDone: 'x', skipped: 5, hidden: 'yes', welcomed: 1 }))
    useGuide.getState().load('s1:u3')
    expect(useGuide.getState()).toMatchObject({ manualDone: [], skipped: [], hidden: false, welcomed: false })
  })
})
