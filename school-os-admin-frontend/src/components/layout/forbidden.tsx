import { ShieldAlert } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function ForbiddenPage({
  title = 'Access Denied',
  description = 'You do not have the required platform administrator permissions to access this section.',
}: {
  title?: string
  description?: string
}) {
  return (
    <div className="flex min-h-[60vh] flex-col items-center justify-center p-6 text-center">
      <div className="mb-4 rounded-full bg-danger-soft p-4 text-danger">
        <ShieldAlert className="h-8 w-8" aria-hidden />
      </div>
      <h1 className="text-xl font-semibold text-ink">{title}</h1>
      <p className="mt-1 max-w-md text-sm text-ink-2">{description}</p>
      <div className="mt-6">
        <Button variant="secondary" onClick={() => window.history.back()}>
          Go Back
        </Button>
      </div>
    </div>
  )
}

