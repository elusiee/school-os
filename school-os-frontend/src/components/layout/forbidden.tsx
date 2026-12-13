import { Link } from '@tanstack/react-router'
import { Search, ShieldAlert } from 'lucide-react'
import { useAuth } from '@/stores/auth'
import { Button } from '@/components/ui/button'

export function ForbiddenPage() {
  const slug = useAuth((s) => s.tenantSlug)
  return (
    <div className="mx-auto flex max-w-md flex-col items-center py-16 text-center">
      <div className="mb-4 rounded-full bg-warn-soft p-4 text-warn"><ShieldAlert className="h-8 w-8" aria-hidden /></div>
      <h1 className="text-xl font-semibold text-ink">You don't have access to this page</h1>
      <p className="mt-2 text-sm text-ink-2">Your permissions in this branch don't include it. If you think that's a mistake, ask a school administrator.</p>
      <Button asChild variant="secondary" className="mt-6"><Link to={`/${slug}` as never}>Back to dashboard</Link></Button>
    </div>
  )
}

export function NotFoundPage() {
  return (
    <div className="flex min-h-[60vh] flex-col items-center justify-center px-6 py-16 text-center">
      <div className="mb-6 flex h-24 w-24 items-center justify-center rounded-full bg-brand/10 text-brand">
        <span className="text-5xl" aria-hidden>🧭</span>
      </div>
      <p className="text-sm font-semibold uppercase tracking-widest text-brand">404</p>
      <h1 className="mt-2 text-3xl font-semibold tracking-tight text-ink sm:text-4xl">Are you lost?</h1>
      <p className="mt-3 max-w-md text-sm leading-relaxed text-ink-2">
        We couldn’t find that page. It may have moved, or the link might be a little out of date.
      </p>
      <div className="mt-8 flex flex-wrap items-center justify-center gap-3">
        <Button asChild>
          <a href="/">Take me to Home</a>
        </Button>
        <Button asChild variant="secondary">
          <a href="/login">Go to Login</a>
        </Button>
      </div>
      <div className="mt-6">
        <Link
          to="/school-finder"
          className="inline-flex items-center gap-2 rounded-lg border border-line bg-surface px-4 py-2.5 text-sm font-medium text-ink shadow-sm transition hover:bg-surface-2 hover:border-brand/40"
        >
          <Search className="h-4 w-4 text-brand" aria-hidden />
          Looking for your school? Click here
        </Link>
      </div>
    </div>
  )
}
