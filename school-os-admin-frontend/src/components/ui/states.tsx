import type { ReactNode } from 'react'
import { AlertTriangle, Inbox, Lock, WifiOff } from 'lucide-react'
import { ApiError } from '@/lib/api/errors'
import { Button } from './button'
import { Card } from './primitives'

export function PageHeader({
  title,
  description,
  actions,
}: {
  title: string
  description?: string
  actions?: ReactNode
}) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight text-ink">{title}</h1>
        {description && <p className="mt-1 max-w-2xl text-sm text-ink-2">{description}</p>}
      </div>
      {actions && <div className="flex items-center gap-2">{actions}</div>}
    </div>
  )
}

export function EmptyState({
  title,
  description,
  action,
}: {
  title: string
  description?: string
  action?: ReactNode
}) {
  return (
    <Card className="flex flex-col items-center px-6 py-12 text-center">
      <div className="mb-3 rounded-full bg-surface-2 p-3 text-ink-3">
        <Inbox className="h-6 w-6" aria-hidden />
      </div>
      <p className="font-medium text-ink">{title}</p>
      {description && <p className="mt-1 max-w-sm text-sm text-ink-2">{description}</p>}
      {action && <div className="mt-4">{action}</div>}
    </Card>
  )
}

export function ErrorState({
  error,
  onRetry,
}: {
  error: unknown
  onRetry?: () => void
}) {
  const e = error instanceof ApiError ? error : null
  const forbidden = e?.kind === 'forbidden'
  const offline = e?.kind === 'network'
  const Icon = forbidden ? Lock : offline ? WifiOff : AlertTriangle
  return (
    <Card role="alert" className="flex flex-col items-center px-6 py-10 text-center">
      <div className={`mb-3 rounded-full p-3 ${forbidden ? 'bg-warn-soft text-warn' : 'bg-danger-soft text-danger'}`}>
        <Icon className="h-6 w-6" aria-hidden />
      </div>
      <p className="font-medium text-ink">{forbidden ? 'Access Denied' : offline ? "You're Offline" : "Operation Failed"}</p>
      <p className="mt-1 max-w-sm text-sm text-ink-2">{e?.message ?? 'An unexpected error occurred.'}</p>
      {onRetry && !forbidden && (
        <Button variant="secondary" size="sm" className="mt-4" onClick={onRetry}>
          Try again
        </Button>
      )}
    </Card>
  )
}

