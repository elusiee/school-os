import { Badge } from '@/components/ui/primitives'

export const ENROLLMENT_STATUSES = ['ACTIVE', 'GRADUATED', 'WITHDRAWN', 'SUSPENDED', 'EXPELLED'] as const
export const FEE_STATUSES = ['PAID', 'PARTIALLY_PAID', 'UNPAID'] as const
const label = (s: string) => s.charAt(0) + s.slice(1).toLowerCase().replaceAll('_', ' ')
export const statusLabel = label

const TONE: Record<string, 'ok' | 'neutral' | 'warn' | 'danger'> = { ACTIVE: 'ok', GRADUATED: 'neutral', WITHDRAWN: 'neutral', SUSPENDED: 'warn', EXPELLED: 'danger' }
export function EnrollmentBadge({ status }: { status?: string }) {
  return status ? <Badge tone={TONE[status] ?? 'neutral'}>{label(status)}</Badge> : <span className="text-ink-3">-</span>
}
