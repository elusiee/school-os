import { useEffect, type ReactNode } from 'react'
import { Navigate, useRouterState } from '@tanstack/react-router'
import { useAuth } from '@/stores/auth'
import { Splash } from '@/components/layout/splash'
import { ErrorState } from '@/components/ui/states'
import { Button } from '@/components/ui/button'
import { rememberSchool } from './school-address'

/** Everything inside needs a signed-in user. Restores the session after a reload. */
export function AuthGate({ children }: { children: ReactNode }) {
  const status = useAuth((s) => s.status)
  const error = useAuth((s) => s.error)
  const slug = useAuth((s) => s.tenantSlug)!
  const restore = useAuth((s) => s.restore)
  const logout = useAuth((s) => s.logout)
  const pathname = useRouterState({ select: (s) => s.location.pathname })

  useEffect(() => {
    if (status === 'idle') void restore()
  }, [status, restore])

  // Remember the school on this device so the front door can offer it next time.
  useEffect(() => { if (status === 'authenticated') rememberSchool(slug) }, [status, slug])

  if (status === 'idle' || status === 'restoring') return <div className="h-full"><Splash label="Restoring your session" /></div>
  if (status === 'error') {
    return (
      <div className="mx-auto flex h-full max-w-md flex-col justify-center gap-3 p-6">
        <ErrorState error={error} onRetry={() => void restore()} />
        <Button variant="ghost" onClick={() => void logout()}>Sign out instead</Button>
      </div>
    )
  }
  if (status === 'anonymous') {
    return <Navigate to={`/${slug}/login` as never} search={{ redirect: pathname } as never} replace />
  }
  return <>{children}</>
}
