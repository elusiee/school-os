import { useCallback, useEffect, useState } from 'react'
import { recruitmentApi, type InterviewItem, type Note, type Review, type SchoolApplicationDetail, type SchoolApplicationSummary } from '../recruitment-api'
import { evaluationApi, type EvalSummary, type EvalTemplate } from '../evaluation-api'
import { recruitmentOfferApi, type CareerOffer } from '../offer-api'
import { Button } from '@/components/ui/button'
import { Badge, Card, Input, Textarea, Field } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { Skeleton } from '@/components/ui/primitives'
import { api } from '@/lib/api/client'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useToasts } from '@/stores/toast'
import { scope } from '@/lib/tenant/scope'

const ALLOWED: Record<string, string[]> = {
  SUBMITTED: ['UNDER_REVIEW', 'SHORTLISTED', 'REJECTED'],
  UNDER_REVIEW: ['SHORTLISTED', 'INTERVIEW', 'REJECTED'],
  SHORTLISTED: ['INTERVIEW', 'OFFERED', 'REJECTED'],
  INTERVIEW: ['OFFERED', 'REJECTED', 'SHORTLISTED'],
  OFFERED: ['HIRED', 'REJECTED'],
  HIRED: [],
  REJECTED: [],
  WITHDRAWN: [],
}

function statusTone(status: string) {
  if (status === 'SUBMITTED') return 'brand' as const
  if (status === 'SHORTLISTED' || status === 'INTERVIEW') return 'warn' as const
  if (status === 'OFFERED' || status === 'HIRED') return 'ok' as const
  if (status === 'REJECTED' || status === 'WITHDRAWN') return 'danger' as const
  return 'neutral' as const
}

export function RecruitmentApplicationsPage() {
  const { hasAny } = usePermissions()
  const canView = hasAny(['CAREER_APPLICATION_VIEW'])
  const canManage = hasAny(['CAREER_APPLICATION_MANAGE'])
  const canAllCampuses = hasAny(['CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES'])
  const canInterviewView = hasAny(['CAREER_INTERVIEW_VIEW', 'CAREER_INTERVIEW_ASSIGNED_VIEW', 'CAREER_INTERVIEW_MANAGE'])
  const canInterviewManage = hasAny(['CAREER_INTERVIEW_MANAGE'])
  const canEvalTemplateManage = hasAny(['CAREER_EVALUATION_TEMPLATE_MANAGE'])
  const canEvalView = hasAny(['CAREER_EVALUATION_VIEW', 'CAREER_EVALUATION_SUBMIT'])
  const canEvalSubmit = hasAny(['CAREER_EVALUATION_SUBMIT'])
  const canOfferView = hasAny(['CAREER_OFFER_VIEW', 'CAREER_OFFER_MANAGE'])
  const canOfferManage = hasAny(['CAREER_OFFER_MANAGE'])
  const { push } = useToasts()

  const [scopeChoice, setScopeChoice] = useState<'CURRENT_BRANCH' | 'ALL_CAMPUSES'>('CURRENT_BRANCH')
  useEffect(() => {
    scope.setRecruitmentScope(canAllCampuses ? scopeChoice : 'CURRENT_BRANCH')
    return () => { scope.setRecruitmentScope('CURRENT_BRANCH') }
  }, [scopeChoice, canAllCampuses])

  const [page, setPage] = useState(0)
  const [size, setSize] = useState(20)
  const [q, setQ] = useState('')
  const [statusFilter, setStatusFilter] = useState('ALL')
  const [vacancyFilter, setVacancyFilter] = useState('')

  const [items, setItems] = useState<SchoolApplicationSummary[]>([])
  const [totalItems, setTotalItems] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [listLoading, setListLoading] = useState(true)
  const [listError, setListError] = useState<unknown>(null)

  const [selected, setSelected] = useState<SchoolApplicationDetail | null>(null)
  const [notes, setNotes] = useState<Note[]>([])
  const [reviews, setReviews] = useState<Review[]>([])
  const [detailLoading, setDetailLoading] = useState(false)
  const [detailError, setDetailError] = useState<unknown>(null)
  const [interviews, setInterviews] = useState<InterviewItem[]>([])
  const [interviewBusy, setInterviewBusy] = useState(false)
  const [intMode, setIntMode] = useState<'PHYSICAL'|'PHONE'|'ONLINE'>('PHYSICAL')
  const [intStart, setIntStart] = useState('')
  const [intEnd, setIntEnd] = useState('')
  const [intTz, setIntTz] = useState('UTC')
  const [intLocation, setIntLocation] = useState('')
  const [intMeetingUrl, setIntMeetingUrl] = useState('')
  const [intMeetingDetails, setIntMeetingDetails] = useState('')
  const [intInstructions, setIntInstructions] = useState('')
  const [intInternalNotes, setIntInternalNotes] = useState('')
  const [intInterviewers, setIntInterviewers] = useState('')
  const [evalTemplates, setEvalTemplates] = useState<EvalTemplate[]>([])
  const [evalAssignPick, setEvalAssignPick] = useState<Record<string, string>>({})
  const [evalSummaries, setEvalSummaries] = useState<Record<string, EvalSummary>>({})
  const [evalDraft, setEvalDraft] = useState<Record<string, Record<string, { score: string; comment: string }>>>({})
  const [evalOverall, setEvalOverall] = useState<Record<string, string>>({})
  const [evalBusy, setEvalBusy] = useState(false)
  const [offers, setOffers] = useState<CareerOffer[]>([])
  const [offersLoading, setOffersLoading] = useState(false)
  const [offerBusy, setOfferBusy] = useState(false)
  const [offerForm, setOfferForm] = useState({
    roleTitleSnapshot: '',
    employmentType: '',
    compensationAmount: '',
    currency: 'USD',
    paymentFrequency: '',
    proposedStartDate: '',
    expiryDate: '',
    candidateTerms: '',
    internalNotes: '',
  })

  const [note, setNote] = useState('')
  const [reviewFeedback, setReviewFeedback] = useState('')
  const [reviewRecommendation, setReviewRecommendation] = useState('')
  const [statusValue, setStatusValue] = useState('')
  const [statusNote, setStatusNote] = useState('')
  const [busy, setBusy] = useState(false)

  const loadList = useCallback(async () => {
    if (!canView) return
    setListLoading(true)
    setListError(null)
    try {
      const params: Record<string, unknown> = { page, size }
      if (q.trim()) params.q = q.trim()
      if (statusFilter !== 'ALL') params.status = statusFilter
      if (vacancyFilter.trim()) params.vacancyId = vacancyFilter.trim()
      const res = await recruitmentApi.listApplications(params)
      setItems(res.items)
      setTotalItems(res.totalItems)
      setTotalPages(res.totalPages)
    } catch (e) {
      setListError(e)
    } finally {
      setListLoading(false)
    }
  }, [canView, page, size, q, statusFilter, vacancyFilter])

  useEffect(() => { void loadList() }, [loadList])

  const open = async (id: string) => {
    setDetailLoading(true)
    setDetailError(null)
    try {
      const [detail, noteList, reviewList] = await Promise.all([
        recruitmentApi.getApplication(id),
        recruitmentApi.listNotes(id),
        recruitmentApi.listReviews(id),
      ])
      setSelected(detail)
      setNotes(noteList)
      setReviews(reviewList)
      const allowed = ALLOWED[detail.status] ?? []
      setStatusValue(allowed[0] ?? detail.status)
      setStatusNote('')
      if (canInterviewView) {
        try {
          setInterviews(await recruitmentApi.listInterviews(id))
        } catch {
          setInterviews([])
        }
      } else {
        setInterviews([])
      }
      if (canOfferView || canOfferManage) {
        setOffersLoading(true)
        try {
          setOffers(await recruitmentOfferApi.listByApplication(id))
        } catch {
          setOffers([])
        } finally {
          setOffersLoading(false)
        }
      } else {
        setOffers([])
      }
      setOfferForm({
        roleTitleSnapshot: detail.vacancyTitle || '',
        employmentType: 'FULL_TIME',
        compensationAmount: '',
        currency: 'USD',
        paymentFrequency: 'MONTHLY',
        proposedStartDate: '',
        expiryDate: '',
        candidateTerms: '',
        internalNotes: '',
      })
    } catch (e) {
      setDetailError(e)
      setSelected(null)
    } finally {
      setDetailLoading(false)
    }
  }

  const refreshDetail = async () => {
    if (!selected) return
    try {
      const [detail, noteList, reviewList] = await Promise.all([
        recruitmentApi.getApplication(selected.id),
        recruitmentApi.listNotes(selected.id),
        recruitmentApi.listReviews(selected.id),
      ])
      setSelected(detail)
      setNotes(noteList)
      setReviews(reviewList)
    } catch (e) {
      setDetailError(e)
    }
  }

  const download = async (applicationId: string, documentId: string, name: string) => {
    try {
      const res = await api.get(recruitmentApi.downloadDocumentUrl(applicationId, documentId), { responseType: 'blob' })
      const url = URL.createObjectURL(res.data as Blob)
      const a = document.createElement('a')
      a.href = url
      a.download = name
      a.click()
      URL.revokeObjectURL(url)
    } catch (e) {
      setDetailError(e)
    }
  }

  const actStatus = async () => {
    if (!selected || !canManage) return
    if (!statusValue || statusValue === selected.status) return
    setBusy(true)
    setDetailError(null)
    try {
      await recruitmentApi.updateStatus(selected.id, { status: statusValue, note: statusNote || undefined })
      push('Application status updated.', 'ok')
      setStatusNote('')
      await refreshDetail()
      await loadList()
    } catch (e) {
      setDetailError(e)
    } finally {
      setBusy(false)
    }
  }

  const actAddNote = async () => {
    if (!selected || !canManage || !note.trim()) return
    setBusy(true)
    setDetailError(null)
    try {
      await recruitmentApi.addNote(selected.id, note.trim())
      setNote('')
      push('Note added.', 'ok')
      await refreshDetail()
    } catch (e) {
      setDetailError(e)
    } finally {
      setBusy(false)
    }
  }

  const actAddReview = async () => {
    if (!selected || !canManage || !reviewFeedback.trim()) return
    setBusy(true)
    setDetailError(null)
    try {
      await recruitmentApi.addReview(selected.id, {
        feedback: reviewFeedback.trim(),
        recommendation: reviewRecommendation.trim() || undefined,
      })
      setReviewFeedback('')
      setReviewRecommendation('')
      push('Review added.', 'ok')
      await refreshDetail()
    } catch (e) {
      setDetailError(e)
    } finally {
      setBusy(false)
    }
  }

  const refreshInterviews = async () => {
    if (!selected || !canInterviewView) return
    try {
      const list = await recruitmentApi.listInterviews(selected.id)
      setInterviews(list)
      if (canEvalTemplateManage) {
        try {
          const tpls = await evaluationApi.listTemplates()
          setEvalTemplates(tpls)
        } catch { /* ignore */ }
      }
      if (canEvalView || canEvalSubmit) {
        const next: Record<string, EvalSummary> = {}
        for (const iv of list) {
          try { next[iv.id] = await evaluationApi.summary(iv.id) } catch { /* skip */ }
        }
        setEvalSummaries(next)
      } else {
        setEvalSummaries({})
      }
    } catch { /* ignore */ }
  }

  const createInterview = async () => {
    if (!selected || !canInterviewManage) return
    if (!intStart || !intEnd || !intTz.trim()) { push('Start, end, timezone required.', 'danger'); return }
    setInterviewBusy(true)
    try {
      const body: Record<string, unknown> = {
        mode: intMode,
        scheduledStartAt: new Date(intStart).toISOString(),
        scheduledEndAt: new Date(intEnd).toISOString(),
        timezone: intTz.trim(),
        location: intLocation || undefined,
        meetingUrl: intMeetingUrl || undefined,
        meetingDetails: intMeetingDetails || undefined,
        instructionsForCandidate: intInstructions || undefined,
        internalNotes: intInternalNotes || undefined,
        interviewerUserIds: intInterviewers.split(',').map(s => s.trim()).filter(Boolean),
      }
      await recruitmentApi.createInterview(selected.id, body)
      push('Interview created.', 'ok')
      await refreshInterviews()
    } catch (e: any) {
      push(e?.response?.data?.detail || 'Failed to create interview.', 'danger')
    } finally {
      setInterviewBusy(false)
    }
  }

  const sendInvite = async (id: string) => {
    setInterviewBusy(true)
    try { await recruitmentApi.sendInterviewInvitation(id); push('Invitation sent.', 'ok'); await refreshInterviews() }
    catch (e: any) { push(e?.response?.data?.detail || 'Failed.', 'danger') }
    finally { setInterviewBusy(false) }
  }

  const cancelInterview = async (id: string) => {
    setInterviewBusy(true)
    try {
      await recruitmentApi.cancelInterview(id, { messageForCandidate: 'Cancelled by school.' })
      push('Cancelled.', 'ok')
      await refreshInterviews()
    } catch (e: unknown) {
      const msg = (e as { response?: { data?: { detail?: string } } })?.response?.data?.detail
      push(msg || 'Failed.', 'danger')
    } finally {
      setInterviewBusy(false)
    }
  }

  const completeInterview = async (id: string, outcome: 'COMPLETED' | 'CANDIDATE_ABSENT' | 'INTERVIEWER_ABSENT') => {
    setInterviewBusy(true)
    try {
      await recruitmentApi.completeInterview(id, { outcome })
      push('Updated.', 'ok')
      await refreshInterviews()
    } catch (e: unknown) {
      const msg = (e as { response?: { data?: { detail?: string } } })?.response?.data?.detail
      push(msg || 'Failed.', 'danger')
    } finally {
      setInterviewBusy(false)
    }
  }

  const assignEvalTemplate = async (interviewId: string) => {
    const vid = evalAssignPick[interviewId]
    if (!vid) {
      push('Select a template version first.', 'danger')
      return
    }
    setEvalBusy(true)
    try {
      await evaluationApi.assignToInterview(interviewId, vid)
      push('Evaluation template assigned.', 'ok')
      await refreshInterviews()
    } catch (e: unknown) {
      const msg = (e as { response?: { data?: { detail?: string } } })?.response?.data?.detail
      push(msg || 'Failed to assign template.', 'danger')
    } finally {
      setEvalBusy(false)
    }
  }

  const initEvalDraftFromSummary = (interviewId: string, summary: EvalSummary) => {
    const tplId = summary.myEvaluation?.templateVersionId
    if (!tplId) return
    let ver: { criteria?: { id: string }[] } | undefined
    for (const t of evalTemplates) {
      const v = (t.versions || []).find((x) => x.id === tplId)
      if (v) {
        ver = v
        break
      }
    }
    const crits = ver?.criteria || summary.myEvaluation?.scores?.map((s) => ({ id: s.criterionId })) || []
    const next: Record<string, { score: string; comment: string }> = {}
    const existing = new Map((summary.myEvaluation?.scores || []).map((s) => [s.criterionId, s]))
    for (const c of crits) {
      const id = 'id' in c ? c.id : (c as { criterionId?: string }).criterionId
      if (!id) continue
      const ex = existing.get(id)
      next[id] = { score: ex ? String(ex.score) : '', comment: ex?.comment || '' }
    }
    setEvalDraft((d) => ({ ...d, [interviewId]: next }))
    setEvalOverall((o) => ({ ...o, [interviewId]: summary.myEvaluation?.overallComment || '' }))
  }

  const saveEvalDraft = async (interviewId: string) => {
    const d = evalDraft[interviewId] || {}
    const scores = Object.entries(d)
      .filter(([, v]) => v.score !== '')
      .map(([criterionId, v]) => ({
        criterionId,
        score: Number(v.score),
        comment: v.comment.trim() || undefined,
      }))
    if (scores.length === 0) {
      push('Enter at least one score.', 'danger')
      return
    }
    setEvalBusy(true)
    try {
      await evaluationApi.saveDraft(interviewId, scores)
      push('Draft saved.', 'ok')
      await refreshInterviews()
    } catch (e: unknown) {
      const msg = (e as { response?: { data?: { detail?: string } } })?.response?.data?.detail
      push(msg || 'Failed to save draft.', 'danger')
    } finally {
      setEvalBusy(false)
    }
  }

  const submitEval = async (interviewId: string) => {
    const overall = (evalOverall[interviewId] || '').trim()
    if (!overall) {
      push('Overall comment is required to submit.', 'danger')
      return
    }
    setEvalBusy(true)
    try {
      await evaluationApi.submit(interviewId, overall)
      push('Evaluation submitted.', 'ok')
      await refreshInterviews()
    } catch (e: unknown) {
      const msg = (e as { response?: { data?: { detail?: string } } })?.response?.data?.detail
      push(msg || 'Failed to submit evaluation.', 'danger')
    } finally {
      setEvalBusy(false)
    }
  }

  if (!canView) {
    return (
      <div className="space-y-6">
        <PageHeader title="Recruitment applications" description="Review candidate applications." />
        <ErrorState error={{ message: "You don't have permission to view applications." }} />
      </div>
    )
  }

  const allowedTransitions = selected ? (ALLOWED[selected.status] ?? []) : []
  const isTerminal = selected ? allowedTransitions.length === 0 && ['HIRED', 'REJECTED', 'WITHDRAWN'].includes(selected.status) : false

  return (
    <div className="space-y-6">
      <PageHeader title="Recruitment applications" description="Review candidate applications, update statuses, and leave internal notes." />

      <Card className="p-5">
        <div className="mb-4 space-y-2">
          <div className="text-sm font-medium text-ink">Recruitment scope</div>
          <div className="flex flex-wrap gap-2">
            <Button type="button" size="sm" variant={scopeChoice === 'CURRENT_BRANCH' ? 'primary' : 'secondary'} onClick={() => { setScopeChoice('CURRENT_BRANCH'); setPage(0) }}>Current branch</Button>
            {canAllCampuses && <Button type="button" size="sm" variant={scopeChoice === 'ALL_CAMPUSES' ? 'primary' : 'secondary'} onClick={() => { setScopeChoice('ALL_CAMPUSES'); setPage(0) }}>All campuses</Button>}
          </div>
        </div>
        <div className="grid gap-3 md:grid-cols-4">
          <Input placeholder="Search name/email/vacancy" value={q} onChange={(e) => { setQ(e.target.value); setPage(0) }} aria-label="Search applications" />
          <select className="h-10 rounded-lg border border-line bg-surface px-3 text-sm text-ink" value={statusFilter} onChange={(e) => { setStatusFilter(e.target.value); setPage(0) }} aria-label="Status filter">
            <option value="ALL">All statuses</option>
            {Object.keys(ALLOWED).map((s) => <option key={s} value={s}>{s.replace(/_/g, ' ')}</option>)}
          </select>
          <Input placeholder="Vacancy ID (optional)" value={vacancyFilter} onChange={(e) => { setVacancyFilter(e.target.value); setPage(0) }} aria-label="Vacancy filter" />
          <select className="h-10 rounded-lg border border-line bg-surface px-3 text-sm text-ink" value={String(size)} onChange={(e) => { setSize(Number(e.target.value)); setPage(0) }} aria-label="Page size">
            {[10, 20, 50].map((n) => <option key={n} value={String(n)}>{n} per page</option>)}
          </select>
        </div>
      </Card>

      {listError ? <ErrorState error={listError} onRetry={() => void loadList()} /> : null}

      <div className="grid gap-6 xl:grid-cols-[380px_minmax(0,1fr)]">
        <Card className="overflow-hidden">
          <div className="border-b border-line px-5 py-4">
            <h2 className="text-base font-semibold text-ink">Applications</h2>
            <p className="mt-1 text-sm text-ink-2">{listLoading ? 'Loading…' : `${totalItems} total`}</p>
          </div>
          {listLoading ? (
            <div className="space-y-2 p-5">{[1, 2, 3, 4].map((i) => <Skeleton key={i} className="h-20 w-full rounded-lg" />)}</div>
          ) : items.length === 0 ? (
            <div className="p-5"><EmptyState title="No applications" description="Try adjusting filters." /></div>
          ) : (
            <div className="divide-y divide-line">
              {items.map((a) => (
                <button key={a.id} type="button" className={`block w-full px-5 py-4 text-left transition-colors hover:bg-surface-2 ${selected?.id === a.id ? 'bg-surface-2' : ''}`} onClick={() => void open(a.id)}>
                  <div className="flex items-start justify-between gap-3">
                    <div className="min-w-0">
                      <div className="truncate font-medium text-ink">{a.candidateName || a.candidateEmail}</div>
                      <div className="mt-1 truncate text-sm text-ink-2">{a.vacancyTitle}</div>
                      <div className="mt-1 text-xs text-ink-3">{new Date(a.submittedAt).toLocaleString()}</div>
                    </div>
                    <Badge tone={statusTone(a.status)}>{a.status.replace(/_/g, ' ')}</Badge>
                  </div>
                </button>
              ))}
            </div>
          )}
          <div className="flex items-center justify-between gap-2 border-t border-line px-5 py-3 text-sm text-ink-2">
            <Button size="sm" variant="secondary" disabled={page <= 0} onClick={() => setPage((p) => Math.max(0, p - 1))}>Previous</Button>
            <span>Page {page + 1} of {Math.max(1, totalPages)}</span>
            <Button size="sm" variant="secondary" disabled={page + 1 >= totalPages} onClick={() => setPage((p) => p + 1)}>Next</Button>
          </div>
        </Card>

        <Card className="p-5">
          {detailLoading ? (
            <div className="space-y-3"><Skeleton className="h-8 w-1/2" /><Skeleton className="h-24 w-full" /></div>
          ) : detailError ? (
            <ErrorState error={detailError} onRetry={() => selected && void open(selected.id)} />
          ) : !selected ? (
            <div className="flex min-h-[240px] items-center justify-center rounded-xl border border-dashed border-line bg-surface-2/40 p-8 text-center text-sm text-ink-2">
              Select an application to review.
            </div>
          ) : (
            <div className="space-y-6">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <h2 className="text-lg font-semibold text-ink">{selected.candidateFirstName} {selected.candidateLastName}</h2>
                  <div className="mt-1 text-sm text-ink-2">{selected.candidateEmail}{selected.candidatePhone ? ` • ${selected.candidatePhone}` : ''}</div>
                  <div className="mt-1 text-sm text-ink-2">Vacancy: <span className="font-medium text-ink">{selected.vacancyTitle}</span></div>
                  <div className="mt-1 text-xs text-ink-3">Submitted {new Date(selected.submittedAt).toLocaleString()}{selected.withdrawnAt ? ` · Withdrawn ${new Date(selected.withdrawnAt).toLocaleString()}` : ''}</div>
                </div>
                <Badge tone={statusTone(selected.status)}>{selected.status.replace(/_/g, ' ')}</Badge>
              </div>

              {selected.coverLetter && (
                <div>
                  <div className="text-sm font-medium text-ink">Cover letter</div>
                  <p className="mt-2 whitespace-pre-wrap rounded-lg border border-line bg-surface-2/40 p-3 text-sm text-ink-2">{selected.coverLetter}</p>
                </div>
              )}

              <div>
                <div className="mb-2 text-sm font-medium text-ink">Documents</div>
                <div className="space-y-2">
                  {selected.documents?.map((d) => (
                    <div key={d.id} className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-line bg-surface-2/40 px-3 py-2">
                      <div className="min-w-0">
                        <div className="truncate text-sm text-ink">{d.originalFileName}</div>
                        <div className="text-xs text-ink-3">{d.documentType} · {(d.fileSizeBytes / 1024).toFixed(1)} KB · {new Date(d.uploadedAt).toLocaleString()}</div>
                      </div>
                      <Button size="sm" variant="secondary" onClick={() => void download(selected.id, d.id, d.originalFileName)}>Download</Button>
                    </div>
                  ))}
                  {(!selected.documents || selected.documents.length === 0) && <div className="text-sm text-ink-3">No documents.</div>}
                </div>
              </div>

              {canInterviewView && (
                <div className="space-y-3 rounded-xl border border-line p-4">
                  <div className="text-sm font-medium text-ink">Interviews</div>
                  <div className="space-y-2">
                    {interviews.map((iv) => (
                      <div key={iv.id} className="rounded-lg border border-line bg-surface-2/40 px-3 py-2 text-sm">
                        <div className="font-medium text-ink">{iv.mode} • {new Date(iv.scheduledStartAt).toLocaleString()} ({iv.timezone})</div>
                        <div className="text-xs text-ink-3">Status: {String(iv.status).replace(/_/g, ' ')}</div>
                        {iv.location && <div className="text-xs text-ink-2">Location: {iv.location}</div>}
                        {iv.meetingUrl && <div className="text-xs text-ink-2">Link: {iv.meetingUrl}</div>}
                        {iv.instructionsForCandidate && <div className="mt-1 text-xs text-ink-2">Candidate notes: {iv.instructionsForCandidate}</div>}
                        {canInterviewManage && (
                          <div className="mt-2 flex flex-wrap gap-2">
                            {['DRAFT', 'SCHEDULED', 'INVITATION_SENT', 'CONFIRMED'].includes(iv.status) && (
                              <Button size="sm" variant="secondary" disabled={interviewBusy} onClick={() => void sendInvite(iv.id)}>Send invite</Button>
                            )}
                            {!['CANCELLED', 'COMPLETED', 'CANDIDATE_ABSENT', 'INTERVIEWER_ABSENT', 'RESCHEDULED'].includes(iv.status) && (
                              <>
                                <Button size="sm" variant="secondary" disabled={interviewBusy} onClick={() => void cancelInterview(iv.id)}>Cancel</Button>
                                <Button size="sm" variant="secondary" disabled={interviewBusy} onClick={() => void completeInterview(iv.id, 'COMPLETED')}>Mark completed</Button>
                                <Button size="sm" variant="secondary" disabled={interviewBusy} onClick={() => void completeInterview(iv.id, 'CANDIDATE_ABSENT')}>Candidate absent</Button>
                                <Button size="sm" variant="secondary" disabled={interviewBusy} onClick={() => void completeInterview(iv.id, 'INTERVIEWER_ABSENT')}>Interviewer absent</Button>
                              </>
                            )}
                          </div>
                        )}
                      </div>
                    ))}
                    {interviews.length === 0 && <div className="text-sm text-ink-3">No interviews scheduled.</div>}
                  </div>
                  {canInterviewManage && (
                    <div className="grid gap-2 border-t border-line pt-3 md:grid-cols-2">
                      <select className="h-10 rounded-lg border border-line bg-surface px-3 text-sm text-ink" value={intMode} onChange={(e) => setIntMode(e.target.value as any)}>
                        <option value="PHYSICAL">Physical</option>
                        <option value="PHONE">Phone</option>
                        <option value="ONLINE">Online</option>
                      </select>
                      <Input placeholder="Timezone (e.g. Africa/Lagos)" value={intTz} onChange={(e) => setIntTz(e.target.value)} />
                      <Input type="datetime-local" value={intStart} onChange={(e) => setIntStart(e.target.value)} aria-label="Start" />
                      <Input type="datetime-local" value={intEnd} onChange={(e) => setIntEnd(e.target.value)} aria-label="End" />
                      <Input placeholder="Location" value={intLocation} onChange={(e) => setIntLocation(e.target.value)} />
                      <Input placeholder="Meeting URL" value={intMeetingUrl} onChange={(e) => setIntMeetingUrl(e.target.value)} />
                      <Input placeholder="Meeting details" value={intMeetingDetails} onChange={(e) => setIntMeetingDetails(e.target.value)} className="md:col-span-2" />
                      <Textarea rows={2} placeholder="Candidate instructions" value={intInstructions} onChange={(e) => setIntInstructions(e.target.value)} className="md:col-span-2" />
                      <Textarea rows={2} placeholder="Internal notes (not shown to candidate)" value={intInternalNotes} onChange={(e) => setIntInternalNotes(e.target.value)} className="md:col-span-2" />
                      <Input placeholder="Interviewer user UUIDs (comma-separated)" value={intInterviewers} onChange={(e) => setIntInterviewers(e.target.value)} className="md:col-span-2" />
                      <div className="md:col-span-2 flex justify-end">
                        <Button disabled={interviewBusy} onClick={() => void createInterview()}>Create interview</Button>
                      </div>
                    </div>
                  )}
                </div>
              )}

              {canManage && (
                <div className="space-y-3 rounded-xl border border-line p-4">
                  <div>
                    <div className="text-sm font-medium text-ink">Update status</div>
                    <p className="mt-1 text-xs text-ink-3">Only allowed transitions are shown. Withdrawn applications cannot be changed.</p>
                  </div>
                  {selected.status === 'WITHDRAWN' ? (
                    <div className="text-sm text-ink-2">This application was withdrawn by the candidate.</div>
                  ) : isTerminal ? (
                    <div className="text-sm text-ink-2">This application is in a terminal state ({selected.status.replace(/_/g, ' ')}).</div>
                  ) : allowedTransitions.length === 0 ? (
                    <div className="text-sm text-ink-2">No transitions available from {selected.status.replace(/_/g, ' ')}.</div>
                  ) : (
                    <div className="grid gap-3 md:grid-cols-[220px_minmax(0,1fr)_auto]">
                      <select className="h-10 rounded-lg border border-line bg-surface px-3 text-sm text-ink" value={statusValue} onChange={(e) => setStatusValue(e.target.value)}>
                        {allowedTransitions.map((s) => <option key={s} value={s}>{s.replace(/_/g, ' ')}</option>)}
                      </select>
                      <Input placeholder="Note (optional)" value={statusNote} onChange={(e) => setStatusNote(e.target.value)} />
                      <Button disabled={busy || !statusValue || statusValue === selected.status} onClick={() => void actStatus()}>Update</Button>
                    </div>
                  )}
                </div>
              )}

              {(canOfferView || canOfferManage) && (
                <div className="space-y-3 rounded-xl border border-line p-4">
                  <div>
                    <div className="text-sm font-medium text-ink">Employment offers</div>
                    <p className="mt-1 text-xs text-ink-3">Create drafts, send, and revoke offers. Candidate sees only sent/answered offers in portal (no internal notes).</p>
                  </div>
                  {offersLoading ? (
                    <div className="text-sm text-ink-3">Loading offers...</div>
                  ) : (
                    <div className="space-y-2">
                      {offers.map((o) => (
                        <div key={o.id} className="rounded-lg border border-line bg-surface-2/40 px-3 py-2 text-sm">
                          <div className="flex flex-wrap justify-between gap-2">
                            <div className="font-medium text-ink">{o.roleTitleSnapshot} <span className="text-xs font-normal text-ink-3">({o.status})</span></div>
                          </div>
                          <div className="text-xs text-ink-3">{o.employmentType} · {o.currency} {typeof o.compensationAmount === 'number' ? o.compensationAmount.toFixed(2) : o.compensationAmount} / {o.paymentFrequency}</div>
                          <div className="text-xs text-ink-3">Start {o.proposedStartDate} · Expires {o.expiryDate}</div>
                          {o.internalNotes && canOfferManage && <div className="mt-1 text-xs text-ink-2">Internal: {o.internalNotes}</div>}
                          {canOfferManage && o.status === 'DRAFT' && (
                            <div className="mt-2 flex flex-wrap gap-2">
                              <Button size="sm" variant="secondary" disabled={offerBusy} onClick={async () => {
                                setOfferBusy(true)
                                try {
                                  await recruitmentOfferApi.send(o.id)
                                  push('Offer sent.', 'ok')
                                  setOffers(await recruitmentOfferApi.listByApplication(selected.id))
                                } catch (e: any) {
                                  push(e?.response?.data?.detail || e?.message || 'Could not send offer', 'danger')
                                } finally { setOfferBusy(false) }
                              }}>Send</Button>
                            </div>
                          )}
                          {canOfferManage && o.status === 'SENT' && (
                            <div className="mt-2 flex flex-wrap gap-2">
                              <Button size="sm" variant="secondary" disabled={offerBusy} onClick={async () => {
                                setOfferBusy(true)
                                try {
                                  await recruitmentOfferApi.revoke(o.id, undefined)
                                  push('Offer revoked.', 'ok')
                                  setOffers(await recruitmentOfferApi.listByApplication(selected.id))
                                } catch (e: any) {
                                  push(e?.response?.data?.detail || e?.message || 'Could not revoke offer', 'danger')
                                } finally { setOfferBusy(false) }
                              }}>Revoke</Button>
                            </div>
                          )}
                        </div>
                      ))}
                      {offers.length === 0 && <div className="text-sm text-ink-3">No offers yet.</div>}
                    </div>
                  )}
                  {canOfferManage && (
                    <div className="space-y-2 border-t border-line pt-3">
                      <div className="text-xs font-medium text-ink-2">Create draft offer</div>
                      <div className="grid gap-2 md:grid-cols-2">
                        <Input placeholder="Role title (snapshot)" value={offerForm.roleTitleSnapshot} onChange={(e) => setOfferForm((f) => ({ ...f, roleTitleSnapshot: e.target.value }))} />
                        <Input placeholder="Employment type" value={offerForm.employmentType} onChange={(e) => setOfferForm((f) => ({ ...f, employmentType: e.target.value }))} />
                        <Input placeholder="Compensation amount" type="number" value={offerForm.compensationAmount} onChange={(e) => setOfferForm((f) => ({ ...f, compensationAmount: e.target.value }))} />
                        <Input placeholder="Currency (e.g. USD)" value={offerForm.currency} onChange={(e) => setOfferForm((f) => ({ ...f, currency: e.target.value }))} />
                        <Input placeholder="Payment frequency" value={offerForm.paymentFrequency} onChange={(e) => setOfferForm((f) => ({ ...f, paymentFrequency: e.target.value }))} />
                        <Input type="date" placeholder="Proposed start date" value={offerForm.proposedStartDate} onChange={(e) => setOfferForm((f) => ({ ...f, proposedStartDate: e.target.value }))} />
                        <Input type="date" placeholder="Expiry date" value={offerForm.expiryDate} onChange={(e) => setOfferForm((f) => ({ ...f, expiryDate: e.target.value }))} />
                      </div>
                      <Textarea rows={3} placeholder="Candidate-facing terms (required)" value={offerForm.candidateTerms} onChange={(e) => setOfferForm((f) => ({ ...f, candidateTerms: e.target.value }))} />
                      <Textarea rows={2} placeholder="Internal notes (not shown to candidate)" value={offerForm.internalNotes} onChange={(e) => setOfferForm((f) => ({ ...f, internalNotes: e.target.value }))} />
                      <div className="flex justify-end">
                        <Button
                          size="sm"
                          disabled={offerBusy || !offerForm.roleTitleSnapshot.trim() || !offerForm.employmentType.trim() || !offerForm.compensationAmount || !offerForm.currency.trim() || !offerForm.paymentFrequency.trim() || !offerForm.proposedStartDate || !offerForm.expiryDate || !offerForm.candidateTerms.trim()}
                          onClick={async () => {
                            setOfferBusy(true)
                            try {
                              await recruitmentOfferApi.createDraft(selected.id, {
                                roleTitleSnapshot: offerForm.roleTitleSnapshot.trim(),
                                employmentType: offerForm.employmentType.trim(),
                                compensationAmount: Number(offerForm.compensationAmount),
                                currency: offerForm.currency.trim(),
                                paymentFrequency: offerForm.paymentFrequency.trim(),
                                proposedStartDate: offerForm.proposedStartDate,
                                expiryDate: offerForm.expiryDate,
                                candidateTerms: offerForm.candidateTerms.trim(),
                                internalNotes: offerForm.internalNotes.trim() || undefined,
                              })
                              push('Offer draft created.', 'ok')
                              setOffers(await recruitmentOfferApi.listByApplication(selected.id))
                              setOfferForm((f) => ({ ...f, compensationAmount: '', candidateTerms: '', internalNotes: '' }))
                            } catch (e: any) {
                              push(e?.response?.data?.detail || e?.message || 'Could not create offer', 'danger')
                            } finally {
                              setOfferBusy(false)
                            }
                          }}
                        >
                          Create draft
                        </Button>
                      </div>
                    </div>
                  )}
                </div>
              )}

              <div className="space-y-3 rounded-xl border border-line p-4">
                <div>
                  <div className="text-sm font-medium text-ink">Internal notes</div>
                  <p className="mt-1 text-xs text-ink-3">Visible to the recruitment team only.</p>
                </div>
                <div className="space-y-2">
                  {notes.map((n) => (
                    <div key={n.id} className="rounded-lg border border-line bg-surface-2/40 px-3 py-2 text-sm">
                      <div className="text-ink whitespace-pre-wrap">{n.note}</div>
                      <div className="mt-1 text-xs text-ink-3">{new Date(n.createdAt).toLocaleString()}{n.authorId ? ` · ${n.authorId}` : ''}</div>
                    </div>
                  ))}
                  {notes.length === 0 && <div className="text-sm text-ink-3">No notes yet.</div>}
                </div>
                {canManage && (
                  <>
                    <Textarea rows={3} placeholder="Write an internal note..." value={note} onChange={(e) => setNote(e.target.value)} />
                    <div className="flex justify-end">
                      <Button variant="secondary" disabled={busy || !note.trim()} onClick={() => void actAddNote()}>Add note</Button>
                    </div>
                  </>
                )}
              </div>

              <div className="space-y-3 rounded-xl border border-line p-4">
                <div>
                  <div className="text-sm font-medium text-ink">Reviews</div>
                  <p className="mt-1 text-xs text-ink-3">Record review feedback for this application.</p>
                </div>
                <div className="space-y-2">
                  {reviews.map((r) => (
                    <div key={r.id} className="rounded-lg border border-line bg-surface-2/40 px-3 py-2 text-sm">
                      {r.recommendation && <div className="mb-1 text-xs font-medium text-ink-2">Recommendation: {r.recommendation}</div>}
                      <div className="text-ink whitespace-pre-wrap">{r.feedback}</div>
                      <div className="mt-1 text-xs text-ink-3">{new Date(r.createdAt).toLocaleString()}{r.reviewerId ? ` · ${r.reviewerId}` : ''}</div>
                    </div>
                  ))}
                  {reviews.length === 0 && <div className="text-sm text-ink-3">No reviews yet.</div>}
                </div>
                {canManage && (
                  <>
                    <Input placeholder="Recommendation (optional)" value={reviewRecommendation} onChange={(e) => setReviewRecommendation(e.target.value)} />
                    <Textarea rows={3} placeholder="Write review feedback..." value={reviewFeedback} onChange={(e) => setReviewFeedback(e.target.value)} />
                    <div className="flex justify-end">
                      <Button variant="secondary" disabled={busy || !reviewFeedback.trim()} onClick={() => void actAddReview()}>Add review</Button>
                    </div>
                  </>
                )}
              </div>

              <div>
                <div className="mb-2 text-sm font-medium text-ink">Status history</div>
                <div className="space-y-2">
                  {selected.statusHistory?.map((h) => (
                    <div key={h.id} className="rounded-lg border border-line bg-surface-2/40 px-3 py-2 text-sm">
                      <div className="text-ink">{h.fromStatus || '—'} → <span className="font-medium">{h.toStatus.replace(/_/g, ' ')}</span></div>
                      <div className="mt-0.5 text-xs text-ink-3">{new Date(h.changedAt).toLocaleString()}{h.note ? ` • ${h.note}` : ''}</div>
                    </div>
                  ))}
                  {(!selected.statusHistory || selected.statusHistory.length === 0) && <div className="text-sm text-ink-3">No history.</div>}
                </div>
              </div>
            </div>
          )}
        </Card>
      </div>
    </div>
  )
}
