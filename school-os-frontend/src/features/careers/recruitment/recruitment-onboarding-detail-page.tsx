import { useEffect, useMemo, useState } from 'react'
import { Link, useParams } from '@tanstack/react-router'
import { onboardingApi, type AuditLogEntry, type OnboardingHandoff, type OnboardingHandoffCategory, type OnboardingHandoffItem, type OnboardingEvidence } from '../onboarding-api'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Textarea } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useToasts } from '@/stores/toast'

function statusTone(status: string) {
  if (status === 'APPROVED') return 'ok' as const
  if (status === 'READY_FOR_APPROVAL') return 'warn' as const
  if (status === 'CANCELLED') return 'danger' as const
  return 'neutral' as const
}

export function RecruitmentOnboardingDetailPage() {
  const { id } = useParams({ strict: false }) as { id: string }
  const { hasAny } = usePermissions()
  const canManage = hasAny(['CAREER_ONBOARDING_MANAGE', 'CAREER_ONBOARDING_APPROVE'])
  const canApprove = hasAny(['CAREER_ONBOARDING_APPROVE'])
  const { push } = useToasts()
  const [handoff, setHandoff] = useState<OnboardingHandoff | null>(null)
  const [items, setItems] = useState<OnboardingHandoffItem[]>([])
  const [categories, setCategories] = useState<OnboardingHandoffCategory[]>([])
  const [evidence, setEvidence] = useState<OnboardingEvidence[]>([])
  const [history, setHistory] = useState<AuditLogEntry[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<unknown>(null)
  const [approvalNotes, setApprovalNotes] = useState('')
  const [uploadingFor, setUploadingFor] = useState<string | null>(null)
  const [replacingFor, setReplacingFor] = useState<string | null>(null)

  const load = async () => {
    if (!id) return
    setLoading(true)
    setError(null)
    try {
      const d = await onboardingApi.getHandoff(id)
      setHandoff(d.handoff)
      setItems(d.items || [])
      setCategories(d.categories || [])
      try {
        setEvidence(await onboardingApi.listEvidence(id))
      } catch {
        setEvidence([])
      }
      try {
        setHistory(await onboardingApi.listHistory(id))
      } catch {
        setHistory([])
      }
    } catch (e) {
      setError(e)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { void load() }, [id])

  const grouped = useMemo(() => {
    const byCat = new Map<string, OnboardingHandoffItem[]>()
    for (const it of items) {
      const arr = byCat.get(it.categoryId) || []
      arr.push(it)
      byCat.set(it.categoryId, arr)
    }
    return categories.map(c => ({ cat: c, items: (byCat.get(c.id) || []).sort((a,b)=>a.sortOrder-b.sortOrder) }))
  }, [items, categories])

  const progress = useMemo(() => {
    const req = items.filter(i => i.required)
    const done = req.filter(i => i.status === 'COMPLETED' || i.status === 'WAIVED').length
    return { done, total: req.length }
  }, [items])

  if (loading) return <div className="p-6">Loading…</div>
  if (error) return <ErrorState error={error} onRetry={() => void load()} />
  if (!handoff) return <EmptyState title="Not found" description="Handoff not found." />

  const canEdit = canManage && handoff.status !== 'APPROVED' && handoff.status !== 'CANCELLED'

  return (
    <div className="space-y-4 p-6">
      <PageHeader title={handoff.snapshotRoleTitle} description={`Onboarding handoff · Status ${handoff.status}`} actions={<Link to="/careers/recruitment/onboarding" className="text-sm text-blue-600 underline">Back</Link>} />
      <Card className="p-4 space-y-2">
        <div className="flex items-center gap-2"><Badge tone={statusTone(handoff.status)}>{handoff.status}</Badge><span className="text-sm text-ink-3">Progress (required): {progress.done}/{progress.total}</span></div>
        <div className="text-sm text-ink-2">Start date: {handoff.snapshotProposedStartDate} · {handoff.snapshotEmploymentType} · {String(handoff.snapshotCompensationAmount)} {handoff.snapshotCurrency} ({handoff.snapshotPaymentFrequency})</div>
        <div className="text-sm text-ink-3 whitespace-pre-wrap">{handoff.snapshotCandidateTerms}</div>
      </Card>

      {grouped.map(g => (
        <Card key={g.cat.id} className="p-4 space-y-3">
          <div className="font-medium">{g.cat.name}</div>
          {g.items.map(it => (
            <div key={it.id} className="border border-line rounded p-3 space-y-2">
              <div className="flex items-center justify-between gap-2">
                <div>
                  <div className="font-medium text-sm">{it.title}{it.required ? <span className="text-danger ml-1">*</span> : null}</div>
                  {it.description && <div className="text-xs text-ink-3">{it.description}</div>}
                </div>
                <Badge tone={it.status === 'COMPLETED' || it.status === 'WAIVED' ? 'ok' : 'neutral'}>{it.status}</Badge>
              </div>
              {it.waiveReason && <div className="text-xs text-ink-3">Waived reason: {it.waiveReason}</div>}
              {canEdit && (
                <div className="flex flex-wrap gap-2">
                  {it.status !== 'COMPLETED' && <Button size="sm" onClick={async ()=>{ try{ await onboardingApi.setItemStatus(handoff.id,it.id,'COMPLETED'); await load(); push('Updated'); }catch{ push('Failed'); } }}>Mark complete</Button>}
                  {it.status !== 'PENDING' && <Button size="sm" variant="secondary" onClick={async ()=>{ try{ await onboardingApi.setItemStatus(handoff.id,it.id,'PENDING'); await load(); push('Updated'); }catch{ push('Failed'); } }}>Reset</Button>}
                  {it.required && canApprove && it.status !== 'WAIVED' && <Button size="sm" variant="secondary" onClick={async ()=>{ const r=window.prompt('Waiver reason (required):'); if(!r) return; try{ await onboardingApi.waiveItem(handoff.id,it.id,r); await load(); push('Waived'); }catch{ push('Failed'); } }}>Waive</Button>}
                </div>
              )}
              <div className="space-y-1">
                <div className="text-xs font-medium text-ink-2">Evidence</div>
                {evidence.filter(e=>e.handoffItemId===it.id).map(ev => {
                  const isSuperseded = !!ev.supersededAt
                  const isVerified = !!ev.verifiedAt
                  return (
                    <div key={ev.id} className={`text-xs space-y-1 rounded p-2 ${isSuperseded ? 'bg-surface-2 opacity-75' : 'bg-transparent'}`}>
                      <div className="flex flex-wrap items-center gap-2">
                        <a className="underline" href={onboardingApi.downloadEvidenceUrl(handoff.id, ev.id)} target="_blank" rel="noreferrer">{ev.originalFileName || 'file'}</a>
                        {isSuperseded && <Badge tone="neutral">Superseded</Badge>}
                        {!isSuperseded && isVerified && <Badge tone="ok">Verified</Badge>}
                        {!isSuperseded && !isVerified && <Badge tone="warn">Awaiting review</Badge>}
                      </div>
                      <div className="text-ink-3">
                        Uploaded{ev.uploadedAt ? `: ${new Date(ev.uploadedAt).toLocaleString()}` : ''}{ev.uploadedByUserId ? ` (by user ${ev.uploadedByUserId})` : ''}
                      </div>
                      {isVerified && (
                        <div className="text-ink-3">
                          Verified{ev.verifiedAt ? `: ${new Date(ev.verifiedAt).toLocaleString()}` : ''}{ev.verifiedByUserId ? ` by user ${ev.verifiedByUserId}` : ''}{ev.verificationNote ? ` — ${ev.verificationNote}` : ''}
                        </div>
                      )}
                      {isSuperseded && (
                        <div className="text-ink-3">
                          Superseded{ev.supersededAt ? `: ${new Date(ev.supersededAt).toLocaleString()}` : ''}{ev.supersededByUserId ? ` by user ${ev.supersededByUserId}` : ''}{ev.supersededReason ? ` — ${ev.supersededReason}` : ''}
                        </div>
                      )}
                      {!isSuperseded && (
                        <div className="flex flex-wrap gap-2 pt-1">
                          {canApprove && !isVerified && (
                            <Button size="sm" variant="secondary" onClick={async ()=>{ const note=window.prompt('Verification note (optional):')||undefined; try{ await onboardingApi.verifyEvidence(handoff.id,ev.id,note); await load(); push('Verified'); }catch{ push('Verification failed'); } }}>Verify</Button>
                          )}
                          {canEdit && !isVerified && (
                            <Button size="sm" variant="secondary" disabled={replacingFor===ev.id} onClick={async ()=>{
                              if (replacingFor) return
                              const input = document.createElement('input')
                              input.type = 'file'
                              input.onchange = async () => {
                                const f = input.files?.[0]
                                if (!f) return
                                const reason = window.prompt('Replacement reason (optional):') || undefined
                                if (!window.confirm('Replace this evidence? The current file will be marked superseded.')) return
                                setReplacingFor(ev.id)
                                try {
                                  await onboardingApi.replaceEvidence(handoff.id, ev.id, f, reason)
                                  await load()
                                  push('Evidence replaced.')
                                } catch (e: any) {
                                  push(e?.response?.data?.message || 'Replace failed')
                                } finally {
                                  setReplacingFor(null)
                                }
                              }
                              input.click()
                            }}>{replacingFor===ev.id ? 'Replacing…' : 'Replace'}</Button>
                          )}
                          {canEdit && !isVerified && (
                            <Button size="sm" variant="secondary" onClick={async ()=>{ if(!window.confirm('Delete this evidence?')) return; try{ await onboardingApi.deleteEvidence(handoff.id,ev.id); await load(); push('Deleted'); }catch(e:any){ push(e?.response?.data?.message || 'Delete failed'); } }}>Delete</Button>
                          )}
                        </div>
                      )}
                    </div>
                  )
                })}
                {canEdit && (
                  <div>
                    <input type="file" disabled={uploadingFor===it.id} onChange={async (e)=>{ const f=e.target.files?.[0]; if(!f) return; setUploadingFor(it.id); try{ await onboardingApi.uploadEvidence(handoff.id,f,it.id); await load(); push('Uploaded'); }catch(e:any){ push(e?.response?.data?.message || 'Upload failed'); } finally{ setUploadingFor(null); e.target.value=''; } }} />
                  </div>
                )}
              </div>
            </div>
          ))}
        </Card>
      ))}

      <Card className="p-4 space-y-2">
        <div className="font-medium">Actions</div>
        {canApprove && handoff.status !== 'APPROVED' && handoff.status !== 'CANCELLED' && (
          <div className="space-y-2">
            <Field id="approval-notes" label="Approval notes (optional)">{(a) => <Textarea {...a} value={approvalNotes} onChange={e=>setApprovalNotes(e.target.value)} rows={2} />}</Field>
            <Button onClick={async ()=>{ try{ await onboardingApi.approveHandoff(handoff.id, approvalNotes||undefined); await load(); push('Approved'); }catch(e:any){ push(e?.response?.data?.message || 'Approve failed'); } }}>Approve onboarding</Button>
          </div>
        )}
        {canManage && handoff.status !== 'APPROVED' && handoff.status !== 'CANCELLED' && (
          <Button variant="secondary" onClick={async ()=>{ const r=window.prompt('Cancellation reason?'); if(!r) return; try{ await onboardingApi.cancelHandoff(handoff.id,r); await load(); push('Cancelled'); }catch{ push('Failed'); } }}>Cancel handoff</Button>
        )}
        {handoff.cancelledReason && <div className="text-sm text-ink-3">Cancelled: {handoff.cancelledReason}</div>}
        {handoff.approvalNotes && <div className="text-sm text-ink-3">Approval notes: {handoff.approvalNotes}</div>}
      </Card>

      <Card className="p-4 space-y-2">
        <div className="font-medium">Activity history</div>
        {history.length === 0 ? <div className="text-sm text-ink-3">No history recorded.</div> : (
          <ul className="space-y-2 text-sm">
            {history.map(h => (
              <li key={h.id} className="border-b border-line pb-2">
                <div className="font-medium">{h.action}</div>
                <div className="text-xs text-ink-3">{new Date(h.createdAt).toLocaleString()}{h.details ? ` — ${h.details}` : ''}</div>
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  )
}
