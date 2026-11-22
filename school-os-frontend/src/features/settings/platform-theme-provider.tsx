import { useEffect, useMemo, type ReactNode } from 'react'
import { useGetConfig } from '@/lib/api/generated/endpoints/auth-controller/auth-controller'
import { useTheme, type ThemeChoice } from '@/stores/theme'
import { getPlatformTheme, parsePlatformTheme, publishPlatformTheme } from './platform-theme'

const isDark = (choice: ThemeChoice) => choice === 'dark' || (choice === 'system' && window.matchMedia('(prefers-color-scheme: dark)').matches)

/**
 * Lives above AuthGate, so every unauthenticated surface uses the platform theme. It never
 * awaits the config request: a failure simply leaves the product defaults in place.
 */
export function PlatformThemeProvider({ children }: { children: ReactNode }) {
  const choice = useTheme((s) => s.choice)
  const config = useGetConfig({ query: { staleTime: 10 * 60_000, retry: false, refetchOnWindowFocus: false } })
  const theme = useMemo(() => parsePlatformTheme(config.data?.theme), [config.data?.theme])

  useEffect(() => { publishPlatformTheme(theme, isDark(choice)) }, [theme, choice])

  useEffect(() => {
    if (choice !== 'system') return
    const mq = window.matchMedia('(prefers-color-scheme: dark)')
    const onChange = () => publishPlatformTheme(getPlatformTheme().theme, mq.matches)
    mq.addEventListener('change', onChange)
    return () => mq.removeEventListener('change', onChange)
  }, [choice])

  return <>{children}</>
}
