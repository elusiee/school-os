import { useEffect, useMemo, type ReactNode } from 'react'
import { useQuery } from '@tanstack/react-query'
import { getGetThemeQueryKey, useGetTheme } from '@/lib/api/generated/endpoints/platform-setting-controller/platform-setting-controller'
import { fetchPublicConfig, publicConfigQueryKey } from '@/lib/api/platform-theme'
import { tokens } from '@/lib/auth/tokens'
import { applyPlatformTheme, DEFAULT_PLATFORM_THEME, normalizePlatformTheme } from '@/lib/platform-theme'
import { useAdminAuth } from '@/stores/auth'
import { usePlatformThemePreview } from '@/stores/platform-theme'
import { useTheme } from '@/stores/theme'

/**
 * Applies the global platform theme (used by public School OS surfaces and docs)
 * to the admin document root. Personal light/dark mode stays in `stores/theme.ts`.
 */
export function AdminPlatformThemeProvider({ children }: { children: ReactNode }) {
  const authStatus = useAdminAuth((state) => state.status)
  const resolvedMode = useTheme((state) => state.resolved)
  const preview = usePlatformThemePreview((state) => state.preview)

  const hasAdminSession =
    authStatus === 'authenticated' ||
    authStatus === 'restoring' ||
    (authStatus === 'idle' && (Boolean(tokens.getAccess()) || Boolean(tokens.readSession())))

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
    if (themeQuery.data) return normalizePlatformTheme(themeQuery.data)
    if (!hasAdminSession || themeQuery.isError) {
      const publicTheme = publicConfigQuery.data?.theme
      if (publicTheme) return normalizePlatformTheme(publicTheme)
    }
    return DEFAULT_PLATFORM_THEME
  }, [themeQuery.data, themeQuery.isError, hasAdminSession, publicConfigQuery.data])

  useEffect(() => {
    applyPlatformTheme(preview ?? activeTheme, resolvedMode)
  }, [preview, activeTheme, resolvedMode])

  return <>{children}</>
}
