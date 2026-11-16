import { Link } from '@tanstack/react-router'
import { ShieldAlert } from 'lucide-react'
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
    <div className="mx-auto flex max-w-md flex-col items-center px-6 py-24 text-center">
      <p className="text-5xl font-semibold text-brand">404</p>
      <h1 className="mt-3 text-xl font-semibold text-ink">We can't find that page</h1>
      <p className="mt-2 text-sm text-ink-2">The address may be wrong, or the page may have moved.</p>
      <Button asChild variant="secondary" className="mt-6"><a href="/">Go to the start</a></Button>
    </div>
  )
}
