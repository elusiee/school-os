import { create } from 'zustand'

export type ThemeChoice = 'light' | 'dark' | 'system'
const KEY = 'aula:theme'

function read(): ThemeChoice {
  try {
    const v = window.localStorage.getItem(KEY)
    return v === 'light' || v === 'dark' ? v : 'system'
  } catch {
    return 'system'
  }
}

export function applyTheme(choice: ThemeChoice) {
  const dark = choice === 'dark' || (choice === 'system' && window.matchMedia('(prefers-color-scheme: dark)').matches)
  document.documentElement.classList.toggle('dark', dark)
}

const initialChoice = read()
if (typeof document !== 'undefined') applyTheme(initialChoice)

export const useTheme = create<{ choice: ThemeChoice; set: (c: ThemeChoice) => void }>((set) => ({
  choice: initialChoice,
  set(choice) {
    try { window.localStorage.setItem(KEY, choice) } catch { /* ignore */ }
    applyTheme(choice)
    set({ choice })
  },
}))
