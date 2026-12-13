import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { applyTheme as applyAppTheme, useTheme as useAppThemeStore } from '@/stores/theme'

export type Theme = 'light' | 'dark' | 'system'
const KEY = 'schoolos:public-theme'

type Ctx = {
  theme: Theme
  resolvedTheme: 'light' | 'dark'
  setTheme: (t: Theme) => void
}

const ThemeContext = createContext<Ctx | null>(null)

function read(): Theme {
  try {
    const v = window.localStorage.getItem(KEY)
    return v === 'light' || v === 'dark' ? v : 'system'
  } catch {
    return 'system'
  }
}

function resolveTheme(theme: Theme): 'light' | 'dark' {
  if (theme === 'system') {
    if (typeof window === 'undefined') return 'light'
    return window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'
  }
  return theme
}

function applyTheme(choice: Theme) {
  const dark = resolveTheme(choice) === 'dark'
  document.documentElement.classList.toggle('dark', dark)
}

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  const [theme, setThemeState] = useState<Theme>(() => (typeof window === 'undefined' ? 'system' : read()))
  const [resolvedTheme, setResolvedTheme] = useState<'light' | 'dark'>(() => (typeof window === 'undefined' ? 'light' : resolveTheme(read())))

  useEffect(() => {
    applyTheme(theme)
    setResolvedTheme(resolveTheme(theme))
  }, [theme])

  useEffect(() => {
    if (theme !== 'system' || typeof window === 'undefined') return
    const media = window.matchMedia('(prefers-color-scheme: dark)')
    const handler = () => {
      applyTheme('system')
      setResolvedTheme(resolveTheme('system'))
    }
    media.addEventListener('change', handler)
    return () => media.removeEventListener('change', handler)
  }, [theme])

  // When leaving public site, restore the authenticated/app theme.
  useEffect(() => {
    return () => {
      try { applyAppTheme(useAppThemeStore.getState().choice) } catch { /* ignore */ }
    }
  }, [])

  const setTheme = useCallback((next: Theme) => {
    try { window.localStorage.setItem(KEY, next) } catch { /* ignore */ }
    setThemeState(next)
  }, [])

  const value = useMemo(() => ({ theme, resolvedTheme, setTheme }), [theme, resolvedTheme, setTheme])
  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>
}

export function useTheme() {
  const ctx = useContext(ThemeContext)
  if (!ctx) throw new Error('useTheme must be used within public-site ThemeProvider')
  return ctx
}
