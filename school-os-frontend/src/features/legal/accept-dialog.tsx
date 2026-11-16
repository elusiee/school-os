import { useEffect, useState } from 'react'
import { Modal } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import { useRefresh, useRun } from '@/features/shared/actions'
import { getHistoryQueryKey, getRequirementsQueryKey, useAccept } from '@/lib/api/generated/endpoints/legal-controller/legal-controller'
import type { RequirementResponse } from '@/lib/api/generated/model'
import { DocumentBody } from './public-pages'

/** Reads one agreement and, when the person is allowed to, accepts that exact version. */
export function AcceptDialog({ req, open, onOpenChange, laterLabel }: { req: RequirementResponse | null; open: boolean; onOpenChange: (o: boolean) => void; laterLabel?: string }) {
  const accept = useAccept(), run = useRun(), refresh = useRefresh()
  const [agreed, setAgreed] = useState(false)
  useEffect(() => { if (open) setAgreed(false) }, [open, req?.versionId])
  const needs = !!req && !!req.canAccept && !req.accepted
  const forSchool = req?.scope === 'ORGANIZATION'
  const submit = async () => {
    if (!req?.versionId) return
    const ok = await run(async () => { await accept.mutateAsync({ data: { versionId: req.versionId! } }); await refresh(getRequirementsQueryKey(), getHistoryQueryKey()) }, 'Thank you. Your acceptance is recorded.')
    if (ok) onOpenChange(false)
  }
  return (
    <Modal open={open && !!req} onOpenChange={onOpenChange} size="lg" title={req?.title ?? 'Agreement'}
      description={needs ? (forSchool ? 'You are accepting this on behalf of your school.' : 'Please read this before you continue.') : undefined}
      footer={needs
        ? <><Button variant="secondary" onClick={() => onOpenChange(false)}>{laterLabel ?? 'Close'}</Button><Button disabled={!agreed} loading={accept.isPending} onClick={submit}>Accept</Button></>
        : <Button variant="secondary" onClick={() => onOpenChange(false)}>Close</Button>}>
      {req?.documentKey && <DocumentBody docKey={req.documentKey} version={req.versionLabel} />}
      {needs && (
        <label className="mt-5 flex items-start gap-2 border-t border-line pt-4 text-sm text-ink">
          <input type="checkbox" className="mt-0.5 h-4 w-4" checked={agreed} onChange={(e) => setAgreed(e.target.checked)} />
          <span>{forSchool ? 'I have read this and I accept it for my school.' : 'I have read this and I accept it.'}</span>
        </label>
      )}
    </Modal>
  )
}
