import { useEffect, type ReactNode } from 'react'
import { Navigate, useRouterState } from '@tanstack/react-router'
import { Loader2 } from 'lucide-react'
import { useAdminAuth } from '@/stores/auth'
import { Button } from '@/components/ui/button'

export function AdminAuthGate({ children }: { children: ReactNode }) {
  const status = useAdminAuth((s) => s.status)
  const error = useAdminAuth((s) => s.error)
  const restore = useAdminAuth((s) => s.restore)
  const pathname = useRouterState({ select: (s) => s.location.pathname })

  useEffect(() => {
    if (status === 'idle') {
      restore()
    }
  }, [status, restore])

  if (status === 'idle' || status === 'restoring') {
    return (
      <div className="flex h-screen w-screen flex-col items-center justify-center bg-bg text-ink">
        <Loader2 className="h-8 w-8 animate-spin text-brand" />
        <p className="mt-3 text-sm text-ink-3">Verifying platform administrator session…</p>
      </div>
    )
  }

  if (status === 'anonymous') {
    return <Navigate to="/login" search={{ redirect: pathname }} />
  }

  if (status === 'error') {
    return (
      <div className="flex h-screen w-screen flex-col items-center justify-center bg-bg p-6 text-center text-ink">
        <div className="rounded-2xl border border-line bg-surface p-8 max-w-md shadow-sm">
          <h2 className="text-lg font-semibold text-danger">Connection Error</h2>
          <p className="mt-2 text-sm text-ink-2">
            {error?.message ?? 'Could not verify your platform session with the backend.'}
          </p>
          <div className="mt-6 flex justify-center gap-3">
            <Button variant="secondary" onClick={() => restore()}>
              Retry Connection
            </Button>
            <Button variant="ghost" onClick={() => useAdminAuth.getState().expire()}>
              Sign In Again
            </Button>
          </div>
        </div>
      </div>
    )
  }

  return <>{children}</>
}

