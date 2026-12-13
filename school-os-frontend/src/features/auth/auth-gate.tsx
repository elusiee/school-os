import { useEffect, type ReactNode } from 'react'
import { Navigate } from '@tanstack/react-router'
import { useAuth } from '@/stores/auth'
import { Splash } from '@/components/layout/splash'
import { usePreloaderHold, usePreloaderOptional } from '@/features/settings/preloader-context'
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
  const preloader = usePreloaderOptional()
  const waiting = status === 'idle' || status === 'restoring'

  usePreloaderHold('auth', waiting)

  useEffect(() => {
    if (status === 'idle') void restore()
  }, [status, restore])

  // Remember the school on this device so the front door can offer it next time.
  useEffect(() => { if (status === 'authenticated') rememberSchool(slug) }, [status, slug])

  if (waiting) {
    return preloader?.effective.enabled
      ? <div className="h-full" aria-hidden />
      : <div className="h-full"><Splash label="Restoring your session" /></div>
  }
  if (status === 'error') {
    return (
      <div className="mx-auto flex h-full max-w-md flex-col justify-center gap-3 p-6">
        <ErrorState error={error} onRetry={() => void restore()} />
        <Button variant="ghost" onClick={() => void logout()}>Sign out instead</Button>
      </div>
    )
  }
  if (status === 'anonymous') {
    // Allow anonymous to reach public pages and 404 pages rendered inside app area.
    return <>{children}</>
  }
  return <>{children}</>
}
