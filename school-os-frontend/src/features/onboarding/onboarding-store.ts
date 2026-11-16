import { create } from 'zustand'
import type { StepId } from './onboarding-model'

/** What a person has told the guide, kept per school and per user in this browser. Progress itself comes from the school's data. */
interface Saved { manualDone: StepId[]; skipped: StepId[]; hidden: boolean; welcomed: boolean }
const blank: Saved = { manualDone: [], skipped: [], hidden: false, welcomed: false }
const storageKey = (key: string) => `aula:guide:${key}`

function read(key: string): Saved {
  try {
    const raw = window.localStorage.getItem(storageKey(key))
    if (!raw) return blank
    const v = JSON.parse(raw) as Partial<Saved>
    return {
      manualDone: Array.isArray(v.manualDone) ? v.manualDone : [],
      skipped: Array.isArray(v.skipped) ? v.skipped : [],
      hidden: v.hidden === true,
      welcomed: v.welcomed === true,
    }
  } catch { return blank }
}
function write(key: string | null, s: Saved) {
  if (!key) return
  try { window.localStorage.setItem(storageKey(key), JSON.stringify(s)) } catch { /* private mode: it just will not be remembered */ }
}

interface GuideState extends Saved {
  key: string | null
  /** not remembered: open panel, the step being shown, and the first-time welcome */
  panelOpen: boolean
  focusId: StepId | null
  welcomeOpen: boolean
  load: (key: string) => void
  markDone: (id: StepId) => void
  unmark: (id: StepId) => void
  skip: (id: StepId) => void
  unskip: (id: StepId) => void
  hide: () => void
  reopen: () => void
  setPanel: (open: boolean) => void
  focus: (id: StepId | null) => void
  openWelcome: () => void
  closeWelcome: () => void
}

const saved = (s: GuideState): Saved => ({ manualDone: s.manualDone, skipped: s.skipped, hidden: s.hidden, welcomed: s.welcomed })
const without = (list: StepId[], id: StepId) => list.filter((x) => x !== id)
const withId = (list: StepId[], id: StepId) => (list.includes(id) ? list : [...list, id])

export const useGuide = create<GuideState>((set, get) => {
  const change = (fn: (s: GuideState) => Partial<GuideState>) => {
    set(fn(get()))
    write(get().key, saved(get()))
  }
  return {
    ...blank, key: null, panelOpen: false, focusId: null, welcomeOpen: false,
    load: (key) => { if (get().key !== key) set({ ...read(key), key, panelOpen: false, focusId: null, welcomeOpen: false }) },
    markDone: (id) => change((s) => ({ manualDone: withId(s.manualDone, id), skipped: without(s.skipped, id) })),
    unmark: (id) => change((s) => ({ manualDone: without(s.manualDone, id) })),
    skip: (id) => change((s) => ({ skipped: withId(s.skipped, id) })),
    unskip: (id) => change((s) => ({ skipped: without(s.skipped, id) })),
    hide: () => change(() => ({ hidden: true, panelOpen: false })),
    reopen: () => change(() => ({ hidden: false, panelOpen: true })),
    setPanel: (open) => set({ panelOpen: open }),
    focus: (id) => set({ focusId: id }),
    openWelcome: () => set({ welcomeOpen: true }),
    closeWelcome: () => change(() => ({ welcomed: true, welcomeOpen: false })),
  }
})

/** Test helper: forget everything, including what was saved in the browser. */
export function resetGuide() {
  try { for (const k of Object.keys(window.localStorage)) if (k.startsWith('aula:guide:')) window.localStorage.removeItem(k) } catch { /* ignore */ }
  useGuide.setState({ ...blank, key: null, panelOpen: false, focusId: null, welcomeOpen: false })
}
