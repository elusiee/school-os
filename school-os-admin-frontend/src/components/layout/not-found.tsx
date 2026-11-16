import { HelpCircle } from 'lucide-react'
import { Link } from '@tanstack/react-router'
import { Button } from '@/components/ui/button'

export function NotFoundPage() {
  return (
    <div className="flex min-h-[60vh] flex-col items-center justify-center p-6 text-center">
      <div className="mb-4 rounded-full bg-surface-2 p-4 text-ink-3">
        <HelpCircle className="h-8 w-8" aria-hidden />
      </div>
      <h1 className="text-xl font-semibold text-ink">Page Not Found</h1>
      <p className="mt-1 max-w-md text-sm text-ink-2">
        The administration page you requested does not exist or has been moved.
      </p>
      <div className="mt-6">
        <Button asChild variant="primary">
          <Link to="/">Return to Dashboard</Link>
        </Button>
      </div>
    </div>
  )
}

