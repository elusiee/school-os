import { useEffect, type PropsWithChildren, type ReactNode } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import { Briefcase, LogOut, UserRound } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { useCareersAuth } from './careers-auth-store'

export function CareersPortalShell({ title, subtitle, actions, children }: PropsWithChildren<{ title: string; subtitle?: string; actions?: ReactNode }>) {
  const navigate = useNavigate()
  const { candidate, accessToken, status, restore, logout } = useCareersAuth()

  useEffect(() => {
    if (status === 'idle') void restore()
  }, [status, restore])

  const handleLogout = async () => {
    await logout()
    await navigate({ to: '/careers/login' })
  }

  return (
    <div className="min-h-screen bg-bg text-ink">
      <header className="border-b border-line bg-surface">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-4 py-3 sm:px-6">
          <div className="flex items-center gap-4">
            <Link to="/careers" className="flex items-center gap-2">
              <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-brand-soft text-brand">
                <Briefcase className="h-4 w-4" />
              </div>
              <div>
                <div className="text-sm font-semibold text-ink">School OS Careers</div>
                <div className="text-xs text-ink-3">Candidate portal</div>
              </div>
            </Link>
            <nav className="hidden items-center gap-4 text-sm sm:flex">
              <Link to="/careers/vacancies" className="text-ink-2 hover:text-ink">Vacancies</Link>
              <Link to="/careers/me/applications" className="text-ink-2 hover:text-ink">My applications</Link>
              {accessToken ? <Link to="/careers/me/profile" className="text-ink-2 hover:text-ink">Profile</Link> : null}
            </nav>
          </div>
          <div className="flex items-center gap-2">
            {accessToken ? (
              <>
                <div className="hidden items-center gap-2 rounded-full border border-line bg-surface-2 px-3 py-1.5 text-sm text-ink-2 sm:flex">
                  <UserRound className="h-4 w-4" />
                  <span>{candidate?.firstName || candidate?.email || 'Candidate'}</span>
                </div>
                <Button variant="ghost" size="sm" onClick={() => void handleLogout()}>
                  <LogOut className="mr-2 h-4 w-4" />Sign out
                </Button>
              </>
            ) : (
              <>
                <Button asChild variant="ghost" size="sm"><Link to="/careers/login">Sign in</Link></Button>
                <Button asChild size="sm"><Link to="/careers/register">Create account</Link></Button>
              </>
            )}
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-4 py-8 sm:px-6">
        <div className="mb-6 flex flex-wrap items-start justify-between gap-4">
          <div>
            <h1 className="text-2xl font-semibold tracking-tight text-ink">{title}</h1>
            {subtitle ? <p className="mt-1 text-sm text-ink-2">{subtitle}</p> : null}
          </div>
          {actions}
        </div>
        {children}
      </main>
    </div>
  )
}




