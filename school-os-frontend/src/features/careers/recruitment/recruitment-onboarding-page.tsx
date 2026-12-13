import { useEffect, useMemo, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { onboardingApi, type OnboardingHandoff } from '../onboarding-api'
import { Button } from '@/components/ui/button'
import { Badge, Card, Input } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useToasts } from '@/stores/toast'

function statusTone(status: string) {
  if (status === 'APPROVED') return 'ok' as const
  if (status === 'READY_FOR_APPROVAL') return 'warn' as const
  if (status === 'CANCELLED') return 'danger' as const
  return 'neutral' as const
}

export function RecruitmentOnboardingPage() {
  const { hasAny } = usePermissions()
  const canView = hasAny(['CAREER_ONBOARDING_VIEW', 'CAREER_ONBOARDING_MANAGE', 'CAREER_ONBOARDING_APPROVE'])
  const canManage = hasAny(['CAREER_ONBOARDING_MANAGE', 'CAREER_ONBOARDING_APPROVE'])
  const { push } = useToasts()
  const [items, setItems] = useState<OnboardingHandoff[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<unknown>(null)
  const [statusFilter, setStatusFilter] = useState('')
  const [q, setQ] = useState('')

  const load = async () => {
    if (!canView) return
    setLoading(true)
    setError(null)
    try {
      setItems(await onboardingApi.listHandoffs())
    } catch (e) {
      setError(e)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { void load() }, [canView])

  const filtered = useMemo(() => {
    return items.filter(h => {
      if (statusFilter && h.status !== statusFilter) return false
      if (q && !(`${h.snapshotRoleTitle} ${h.offerId}`.toLowerCase().includes(q.toLowerCase()))) return false
      return true
    })
  }, [items, statusFilter, q])

  if (!canView) return <ErrorState error={new Error('You do not have permission to view onboarding handoffs.')} />
  if (loading) return <div className="p-6">Loading…</div>
  if (error) return <ErrorState error={error} onRetry={() => void load()} />

  return (
    <div className="space-y-4 p-6">
      <PageHeader title="Onboarding" description="Track staff onboarding handoffs created from accepted offers." />
      <div className="flex flex-wrap gap-2">
        <Input placeholder="Search role/offer…" value={q} onChange={e=>setQ(e.target.value)} className="max-w-xs" />
        <select className="rounded border px-2 py-1 text-sm" value={statusFilter} onChange={e=>setStatusFilter(e.target.value)}>
          <option value="">All statuses</option>
          <option value="PENDING">PENDING</option>
          <option value="IN_PROGRESS">IN_PROGRESS</option>
          <option value="READY_FOR_APPROVAL">READY_FOR_APPROVAL</option>
          <option value="APPROVED">APPROVED</option>
          <option value="CANCELLED">CANCELLED</option>
        </select>
      </div>
      {filtered.length === 0 ? <EmptyState title="No onboarding handoffs" description="No handoffs match your filters, or none exist yet." /> : (
        <div className="space-y-2">
          {filtered.map((h) => (
            <Card key={h.id} className="p-4">
              <div className="flex items-center justify-between gap-3">
                <div>
                  <Link to={`/careers/recruitment/onboarding/${h.id}`} className="font-medium underline">{h.snapshotRoleTitle}</Link>
                  <div className="text-sm text-ink-3">Offer {h.offerId.slice(0, 8)}… · Start {h.snapshotProposedStartDate}</div>
                </div>
                <Badge tone={statusTone(h.status)}>{h.status}</Badge>
              </div>
              {canManage && h.status !== 'APPROVED' && h.status !== 'CANCELLED' && (
                <div className="mt-3 flex gap-2">
                  <Button size="sm" variant="secondary" onClick={async () => {
                    const reason = window.prompt('Cancellation reason?')
                    if (!reason) return
                    try { await onboardingApi.cancelHandoff(h.id, reason); push('Cancelled'); await load() } catch { push('Failed') }
                  }}>Cancel</Button>
                </div>
              )}
            </Card>
          ))}
        </div>
      )}
    </div>
  )
}
