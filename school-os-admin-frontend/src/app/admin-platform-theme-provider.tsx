import { useEffect, useMemo, type ReactNode } from 'react'
import { useQuery } from '@tanstack/react-query'
import { getGetThemeQueryKey, useGetTheme } from '@/lib/api/generated/endpoints/platform-setting-controller/platform-setting-controller'
import { fetchPublicConfig, publicConfigQueryKey } from '@/lib/api/platform-theme'
import {
  applyPlatformTheme,
  DEFAULT_PLATFORM_THEME,
  normalizePlatformTheme,
  platformThemeCssVars,
} from '@/lib/platform-theme'
import { useAdminAuth } from '@/stores/auth'
import { usePlatformThemePreview } from '@/stores/platform-theme'
import { useTheme } from '@/stores/theme'

/**
 * Applies the global platform theme (used by public School OS surfaces and docs)
 * to the admin document root. Personal light/dark mode stays in `stores/theme.ts`.
 */

// Retain the last resolved theme while a query refetches (for example during
// sign-in or sign-out). Falling back to the built-in default in that window
// would briefly change the page background.
let lastKnownTheme: ReturnType<typeof normalizePlatformTheme> | null = null

export function AdminPlatformThemeProvider({ children }: { children: ReactNode }) {
  const authStatus = useAdminAuth((state) => state.status)
  const resolvedMode = useTheme((state) => state.resolved)
  const preview = usePlatformThemePreview((state) => state.preview)

  // The access token lives only in memory until restore() finishes. Calling the
  // authenticated theme endpoint before that produces a 401, which can trigger
  // session expiry and clear the whole query cache. Wait for 'authenticated'.
  const hasAdminSession = authStatus === 'authenticated'

  const themeQuery = useGetTheme({
    query: {
      enabled: hasAdminSession,
      retry: false,
      staleTime: 60_000,
    },
  })

  const publicConfigQuery = useQuery({
    queryKey: publicConfigQueryKey,
    queryFn: ({ signal }) => fetchPublicConfig(signal),
    enabled: !hasAdminSession || themeQuery.isError,
    retry: false,
    staleTime: 60_000,
  })

  const activeTheme = useMemo(() => {
    let resolved: ReturnType<typeof normalizePlatformTheme> | null = null
    if (themeQuery.data) {
      resolved = normalizePlatformTheme(themeQuery.data)
    } else if (!hasAdminSession || themeQuery.isError) {
      const publicTheme = publicConfigQuery.data?.theme
      if (publicTheme) resolved = normalizePlatformTheme(publicTheme)
    }
    if (resolved) lastKnownTheme = resolved
    return resolved ?? lastKnownTheme ?? DEFAULT_PLATFORM_THEME
  }, [themeQuery.data, themeQuery.isError, hasAdminSession, publicConfigQuery.data])

  useEffect(() => {
    const themeToApply = preview ?? activeTheme
    applyPlatformTheme(themeToApply, resolvedMode)
    // Remember the resolved background so the next document paints it from the
    // first frame, before the theme query resolves. This stops the page from
    // switching colours while signing in or out.
    try {
      localStorage.setItem(
        'aula_admin_platform_bg',
        JSON.stringify({
          light: platformThemeCssVars(themeToApply, 'light')['--bg'],
          dark: platformThemeCssVars(themeToApply, 'dark')['--bg'],
        })
      )
    } catch {
      // Ignore unavailable storage.
    }
  }, [preview, activeTheme, resolvedMode])

  return <>{children}</>
}
