import { useEffect } from 'react'
import { useNavigate } from '@tanstack/react-router'
import { useCareersAuth } from './careers-auth-store'
import { Button } from '@/components/ui/button'

export function CareersHomePage() {
  const navigate = useNavigate()
  const { status, candidate, restore, logout } = useCareersAuth()

  useEffect(() => { void restore() }, [restore])
  useEffect(() => {
    if (status === 'anonymous') void navigate({ to: '/careers/login' })
  }, [status, navigate])

  if (status === 'idle' || status === 'restoring') {
    return <div className="min-h-screen flex items-center justify-center bg-bg text-ink-2">Loading…</div>
  }
  if (!candidate) return null

  return (
    <div className="min-h-screen bg-bg px-4 py-10 text-ink">
      <div className="mx-auto max-w-2xl rounded-xl border border-line bg-surface p-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="text-sm font-medium text-ink-3">School OS Careers</p>
            <h1 className="mt-1 text-2xl font-semibold tracking-tight text-ink">Welcome, {candidate.firstName}</h1>
            <p className="mt-2 text-sm text-ink-2">{candidate.email}</p>
          </div>
          <Button variant="secondary" onClick={() => void logout()}>Sign out</Button>
        </div>
        <div className="mt-6 rounded-lg border border-line bg-surface-2/50 p-4 text-sm text-ink-2">
          Your Careers account is ready. Browse vacancies and track applications from the portal navigation.
        </div>
      </div>
    </div>
  )
}
