import { useEffect, useState } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import { Download, FileText, Upload } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { careersApplicationsApi, type CandidateInterview, type CareerApplication, type CareerApplicationDocument } from './careers-applications-api'
import { candidateOfferApi, type CareerOffer } from './offer-api'
import { useCareersAuth } from './careers-auth-store'
import { CareersPortalShell } from './careers-portal-shell'

function statusClasses(status: string) {
  switch (status) {
    case 'SUBMITTED': return 'bg-blue-50 text-blue-700 dark:bg-blue-950/30 dark:text-blue-300'
    case 'SHORTLISTED': return 'bg-amber-50 text-amber-700 dark:bg-amber-950/30 dark:text-amber-300'
    case 'INTERVIEW': return 'bg-violet-50 text-violet-700 dark:bg-violet-950/30 dark:text-violet-300'
    case 'OFFERED':
    case 'HIRED': return 'bg-green-50 text-green-700 dark:bg-green-950/30 dark:text-green-300'
    case 'REJECTED':
    case 'WITHDRAWN': return 'bg-surface-2 text-ink-3'
    default: return 'bg-surface-2 text-ink-2'
  }
}

export function CareersMyApplicationsPage() {
  const navigate = useNavigate()
  const { accessToken, candidate, status, restore } = useCareersAuth()

  useEffect(() => {
    if (status === 'idle') void restore()
  }, [status, restore])

  useEffect(() => {
    if (!accessToken && status !== 'idle' && status !== 'restoring') {
      void navigate({ to: '/careers/login' })
    }
  }, [accessToken, status, navigate])
  const [items, setItems] = useState<CareerApplication[]>([])
  const [docsByApp, setDocsByApp] = useState<Record<string, CareerApplicationDocument[]>>({})
  const [myInterviews, setMyInterviews] = useState<CandidateInterview[]>([])
  const [myOffers, setMyOffers] = useState<CareerOffer[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState<string | null>(null)

  const load = async () => {
    if (!accessToken) return
    setLoading(true)
    setError(null)
    try {
      const [res, interviews, offers] = await Promise.all([
        careersApplicationsApi.mine(),
        careersApplicationsApi.listMyInterviews().catch(() => [] as CandidateInterview[]),
        candidateOfferApi.listMine().catch(() => [] as CareerOffer[]),
      ])
      setItems(res.items)
      setMyInterviews(interviews)
      setMyOffers(offers)
      const entries = await Promise.all(res.items.map(async (a) => [a.id, await careersApplicationsApi.documents(a.id)] as const))
      setDocsByApp(Object.fromEntries(entries))
    } catch (e: any) {
      setError(e?.response?.data?.detail || e?.message || 'Could not load applications.')
    } finally {
      setLoading(false)
    }
  }
  useEffect(() => { void load() }, [accessToken])

  if (!accessToken) {
    const restoring = status === 'idle' || status === 'restoring'
    return (
      <CareersPortalShell title="My applications" subtitle="Track the status of your job applications.">
        <div className="rounded-xl border border-line bg-surface p-8 text-center">
          {restoring ? (
            <p className="text-sm text-ink-2">Loading your session...</p>
          ) : (
            <p className="text-sm text-ink-2">Redirecting to sign in...</p>
          )}
        </div>
      </CareersPortalShell>
    )
  }

  const withdraw = async (id: string) => {
    setBusy(id)
    try { await careersApplicationsApi.withdraw(id); await load() }
    catch (e: any) { setError(e?.response?.data?.detail || e?.message || 'Could not withdraw application.') }
    finally { setBusy(null) }
  }

  const upload = async (id: string, file: File | null) => {
    if (!file) return
    setBusy(id)
    try { await careersApplicationsApi.uploadDocument(id, file, 'SUPPORTING_DOCUMENT'); await load() }
    catch (e: any) { setError(e?.response?.data?.detail || e?.message || 'Could not upload document.') }
    finally { setBusy(null) }
  }

  const download = async (applicationId: string, doc: CareerApplicationDocument) => {
    setBusy(doc.id)
    try {
      const blob = await careersApplicationsApi.downloadDocument(applicationId, doc.id)
      const url = URL.createObjectURL(blob)
      const a = document.createElement('a')
      a.href = url; a.download = doc.originalFileName; a.click()
      URL.revokeObjectURL(url)
    } catch (e: any) {
      setError(e?.response?.data?.detail || e?.message || 'Could not download document.')
    } finally { setBusy(null) }
  }

  return (
    <CareersPortalShell
      title="My applications"
      subtitle={candidate?.email ? `Signed in as ${candidate.email}` : 'Track the status of your job applications.'}
      actions={<Button asChild variant="secondary" size="sm"><Link to="/careers/vacancies">Browse vacancies</Link></Button>}
    >
      {loading && <div className="rounded-xl border border-line bg-surface p-6 text-sm text-ink-2">Loading applications...</div>}
      {error && <div className="mb-4 rounded-xl border border-danger/30 bg-danger/5 p-4 text-sm text-danger">{error}</div>}
      {!loading && items.length === 0 && (
        <div className="rounded-xl border border-line bg-surface p-8 text-center">
          <p className="text-sm text-ink-2">You have not submitted any applications yet.</p>
          <Button asChild className="mt-4"><Link to="/careers/vacancies">Find vacancies</Link></Button>
        </div>
      )}

      <div className="space-y-4">
        {items.map(a => (
          <div key={a.id} className="rounded-xl border border-line bg-surface p-5">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <h2 className="text-base font-semibold text-ink">{a.vacancyTitle || 'Vacancy'}</h2>
                <p className="mt-1 text-sm text-ink-2">{a.schoolName}{a.branchName ? ` • ${a.branchName}` : ''}</p>
              </div>
              <span className={`rounded-full px-2.5 py-1 text-xs font-medium ${statusClasses(a.status)}`}>{a.status}</span>
            </div>

            <p className="mt-2 text-xs text-ink-3">Submitted {new Date(a.submittedAt).toLocaleString()}</p>
            {a.coverLetter && <p className="mt-3 whitespace-pre-wrap text-sm text-ink-2">{a.coverLetter}</p>}

            <div className="mt-5 border-t border-line pt-4">
              <div className="flex items-center gap-2 text-sm font-medium text-ink">
                <FileText className="h-4 w-4 text-ink-3" /> Documents
              </div>
              <div className="mt-3 space-y-2">
                {(docsByApp[a.id] || []).map(doc => (
                  <div key={doc.id} className="flex items-center justify-between gap-3 rounded-lg border border-line bg-surface-2/50 px-3 py-2">
                    <div className="min-w-0">
                      <div className="truncate text-sm text-ink">{doc.originalFileName}</div>
                      <div className="text-xs text-ink-3">{doc.documentType} • {Math.round(doc.fileSizeBytes / 1024)} KB</div>
                    </div>
                    <Button variant="ghost" size="sm" disabled={busy === doc.id} onClick={() => void download(a.id, doc)}>
                      <Download className="mr-1.5 h-4 w-4" />Download
                    </Button>
                  </div>
                ))}
                {(docsByApp[a.id] || []).length === 0 && <div className="text-sm text-ink-3">No documents uploaded.</div>}
              </div>
            </div>

            <div className="mt-4 flex flex-wrap items-center gap-3">
              <label className="inline-flex cursor-pointer items-center">
                <input type="file" className="hidden" onChange={e => { void upload(a.id, e.target.files?.[0] ?? null); e.target.value = '' }} />
                <span className="inline-flex h-8 items-center gap-1.5 rounded-lg border border-line bg-surface px-3 text-xs font-medium text-ink-2 hover:bg-surface-2">
                  <Upload className="h-3.5 w-3.5" />Upload document
                </span>
              </label>
              {a.status !== 'WITHDRAWN' && a.status !== 'REJECTED' && a.status !== 'HIRED' && (
                <Button variant="ghost" size="sm" className="text-danger hover:text-danger" disabled={busy === a.id} onClick={() => void withdraw(a.id)}>
                  Withdraw
                </Button>
              )}
              {busy === a.id && <span className="text-xs text-ink-3">Working...</span>}
            </div>

            <div className="mt-4 border-t border-line pt-4">
              <div className="text-sm font-medium text-ink">Interviews</div>
              <div className="mt-2 space-y-2">
                {myInterviews.filter(iv => iv.applicationId === a.id).map(iv => (
                  <div key={iv.id} className="rounded-lg border border-line bg-surface-2/50 px-3 py-2 text-sm">
                    <div className="font-medium text-ink">{iv.friendlyStatus} • {iv.mode}</div>
                    <div className="text-xs text-ink-3">{new Date(iv.scheduledStartAt).toLocaleString()} - {new Date(iv.scheduledEndAt).toLocaleString()} ({iv.timezone})</div>
                    {iv.location && <div className="text-xs text-ink-2">Location: {iv.location}</div>}
                    {iv.meetingUrl && <div className="text-xs text-ink-2">Link: {iv.meetingUrl}</div>}
                    {iv.instructionsForCandidate && <div className="mt-1 text-xs text-ink-2">Instructions: {iv.instructionsForCandidate}</div>}
                    {!iv.candidateConfirmedAt && !['CANCELLED', 'RESCHEDULED', 'COMPLETED', 'CANDIDATE_ABSENT', 'INTERVIEWER_ABSENT'].includes(iv.status) && (
                      <Button
                        size="sm"
                        variant="secondary"
                        className="mt-2"
                        disabled={busy === iv.id}
                        onClick={async () => {
                          setBusy(iv.id)
                          try {
                            await careersApplicationsApi.confirmMyInterview(iv.id)
                            await load()
                          } catch (e: any) {
                            setError(e?.response?.data?.detail || e?.message || 'Could not confirm.')
                          } finally {
                            setBusy(null)
                          }
                        }}
                      >
                        Confirm attendance
                      </Button>
                    )}
                    {iv.candidateConfirmedAt && <div className="mt-1 text-xs text-green-700">Confirmed</div>}
                  </div>
                ))}
                {myInterviews.filter(iv => iv.applicationId === a.id).length === 0 && (
                  <div className="text-sm text-ink-3">No interviews listed for this application.</div>
                )}
              </div>
            </div>

            <div className="mt-4 border-t border-line pt-4">
              <div className="text-sm font-medium text-ink">Offers</div>
              <div className="mt-2 space-y-2">
                {myOffers.filter(o => o.applicationId === a.id).map(o => (
                  <div key={o.id} className="rounded-lg border border-line bg-surface-2/50 px-3 py-3 text-sm">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <div className="font-medium text-ink">{o.roleTitleSnapshot}</div>
                      <span className="rounded-full bg-surface px-2 py-0.5 text-xs text-ink-2">{o.status}</span>
                    </div>
                    <div className="mt-1 text-xs text-ink-3">
                      {o.employmentType} · {o.currency} {typeof o.compensationAmount === 'number' ? o.compensationAmount.toFixed(2) : o.compensationAmount} / {o.paymentFrequency}
                    </div>
                    <div className="mt-1 text-xs text-ink-3">Start: {o.proposedStartDate} · Expires: {o.expiryDate}</div>
                    {o.status === 'SENT' && (
                      <>
                        <div className="mt-2 whitespace-pre-wrap text-sm text-ink-2">{o.candidateTerms}</div>
                        <div className="mt-3 flex flex-wrap gap-2">
                          <Button
                            size="sm"
                            disabled={busy === o.id}
                            onClick={async () => {
                              setBusy(o.id)
                              try {
                                await candidateOfferApi.accept(o.id)
                                await load()
                              } catch (e: any) {
                                setError(e?.response?.data?.detail || e?.message || 'Could not accept offer.')
                              } finally {
                                setBusy(null)
                              }
                            }}
                          >
                            Accept
                          </Button>
                          <Button
                            size="sm"
                            variant="secondary"
                            disabled={busy === o.id}
                            onClick={async () => {
                              setBusy(o.id)
                              try {
                                await candidateOfferApi.decline(o.id)
                                await load()
                              } catch (e: any) {
                                setError(e?.response?.data?.detail || e?.message || 'Could not decline offer.')
                              } finally {
                                setBusy(null)
                              }
                            }}
                          >
                            Decline
                          </Button>
                        </div>
                      </>
                    )}
                    {o.status !== 'SENT' && o.respondedAt && (
                      <div className="mt-2 text-xs text-ink-3">Responded: {new Date(o.respondedAt).toLocaleString()}</div>
                    )}
                  </div>
                ))}
                {myOffers.filter(o => o.applicationId === a.id).length === 0 && (
                  <div className="text-sm text-ink-3">No offers for this application.</div>
                )}
              </div>
            </div>
          </div>
        ))}
      </div>
    </CareersPortalShell>
  )
}





