import { create } from 'zustand'

export type ThemeChoice = 'light' | 'dark' | 'system'

interface ThemeState {
  theme: ThemeChoice
  resolved: 'light' | 'dark'
  setTheme: (theme: ThemeChoice) => void
}

function resolveSystem(): 'light' | 'dark' {
  if (typeof window === 'undefined') return 'light'
  return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
}

function applyTheme(resolved: 'light' | 'dark') {
  if (typeof document === 'undefined') return
  const root = document.documentElement
  if (resolved === 'dark') {
    root.classList.add('dark')
  } else {
    root.classList.remove('dark')
  }
}

const STORAGE_KEY = 'aula_admin_theme'

export const useTheme = create<ThemeState>((set) => {
  const initial = (typeof localStorage !== 'undefined' ? localStorage.getItem(STORAGE_KEY) : null) as ThemeChoice | null
  const theme: ThemeChoice = initial === 'light' || initial === 'dark' || initial === 'system' ? initial : 'system'
  const resolved = theme === 'system' ? resolveSystem() : theme
  applyTheme(resolved)

  return {
    theme,
    resolved,
    setTheme: (next) => {
      try {
        localStorage.setItem(STORAGE_KEY, next)
      } catch {
        // ignore
      }
      const r = next === 'system' ? resolveSystem() : next
      applyTheme(r)
      set({ theme: next, resolved: r })
    },
  }
})

