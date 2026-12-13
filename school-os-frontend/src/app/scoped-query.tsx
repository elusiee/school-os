import { useEffect, useMemo, type ReactNode } from 'react'
import { QueryClientProvider } from '@tanstack/react-query'
import { createQueryClient } from '@/lib/api/query-client'
import { usePreloaderOptional } from '@/features/settings/preloader-context'

/**
 * One QueryClient per (school, user, branch). Changing any of them throws the old cache away,
 * so data from another branch or school can never be shown or reused.
 */
export function ScopedQueryProvider({ scopeKey, children }: { scopeKey: string; children: ReactNode }) {
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const client = useMemo(() => createQueryClient(), [scopeKey])
  const preloader = usePreloaderOptional()
  const attachScopedClient = preloader?.attachScopedClient

  useEffect(() => {
    attachScopedClient?.(client)
    return () => {
      attachScopedClient?.(null)
      client.clear()
    }
  }, [client, attachScopedClient])

  return <QueryClientProvider client={client}>{children}</QueryClientProvider>
}
