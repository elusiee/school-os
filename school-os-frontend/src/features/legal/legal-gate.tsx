import { useState } from 'react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useRequirements } from '@/lib/api/generated/endpoints/legal-controller/legal-controller'
import { AcceptDialog } from './accept-dialog'

const key = (slug: string | null) => `legal-later:${slug ?? ''}`
const readSnooze = (slug: string | null) => { try { return sessionStorage.getItem(key(slug)) === '1' } catch { return false } }
const writeSnooze = (slug: string | null) => { try { sessionStorage.setItem(key(slug), '1') } catch { /* private window: the reminder simply returns next load */ } }

/**
 * Asks the right people to accept the agreements that are waiting for them.
 * "Remind me later" hides it for this visit only, so nobody is ever locked out of their work.
 */
export function LegalGate() {
  const { has } = usePermissions()
  const slug = useAuth((s) => s.tenantSlug)
  const [later, setLater] = useState(() => readSnooze(slug))
  const enabled = has('LEGAL_VIEW') || has('LEGAL_ACCEPT')
  const reqs = useRequirements({ query: { enabled, retry: false, staleTime: 5 * 60_000 } })
  const next = (reqs.data ?? []).find((r) => r.canAccept && !r.accepted) ?? null
  return (
    <AcceptDialog req={next} open={!!next && !later} laterLabel="Remind me later"
      onOpenChange={(o) => { if (!o) { writeSnooze(slug); setLater(true) } }} />
  )
}
