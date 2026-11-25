import { useEffect, useState } from 'react'
import { useMutation, useQuery } from '@tanstack/react-query'
import { Link, useParams } from '@tanstack/react-router'
import { ArrowLeft, Paperclip } from 'lucide-react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useLocale } from '@/features/settings/brand-context'
import { useRun, useRefresh } from '@/features/shared/actions'
import { Button } from '@/components/ui/button'
import { Badge, Card, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Segmented } from '@/components/ui/controls'
import { Pagination } from '@/components/ui/data-table'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { useAuth } from '@/stores/auth'
import { downloadFile } from '@/lib/download'
import {
  assignmentKeys, audienceLabel, getAssignment, getAssignmentRoster, getAssignmentStats,
  recordCompletion, typeLabel, type RosterEntry, type TrackingStatus,
} from '@/lib/api/assignments'

const PAGE = 50
const DRAFT = { label: 'Draft', tone: 'warn' as const }
const LIVE = { label: 'Published', tone: 'ok' as const }
const ARCHIVED = { label: 'Archived', tone: 'neutral' as const }

export function AssignmentDetailPage() {
  const { assignmentId } = useParams({ strict: false }) as { assignmentId: string }
  const { has } = usePermissions()
  const { date, dateTime } = useLocale()
  const run = useRun(), refresh = useRefresh()
  const slug = useAuth((s) => s.tenantSlug) ?? ''
  const [page, setPage] = useState(0)
  const [status, setStatus] = useState<'ALL' | TrackingStatus>('ALL')
  const [search, setSearch] = useState('')
  const [draft, setDraft] = useState<Record<string, { score: string; feedback: string }>>({})

  const detailQ = useQuery({ queryKey: assignmentKeys.detail(assignmentId), queryFn: () => getAssignment(assignmentId) })
  const rosterQ = useQuery({
    queryKey: assignmentKeys.roster(assignmentId, { page, status, search }),
    queryFn: () => getAssignmentRoster(assignmentId, {
      page, size: PAGE, status: status === 'ALL' ? undefined : status, search: search.trim() || undefined,
    }),
    enabled: detailQ.data?.status === 'PUBLISHED' && has('ASSIGNMENT_TRACK'),
    placeholderData: (prev) => prev,
  })
  const statsQ = useQuery({
    queryKey: assignmentKeys.stats(assignmentId),
    queryFn: () => getAssignmentStats(assignmentId),
    enabled: detailQ.data?.status === 'PUBLISHED' && has('ASSIGNMENT_TRACK'),
  })
  const save = useMutation({ mutationFn: ({ studentId, status, score, feedback }: {
    studentId: string; status: TrackingStatus; score: number | null; feedback: string | null
  }) => recordCompletion(assignmentId, studentId, { status, awardedScore: score, feedback }) })

  useEffect(() => {
    if (!rosterQ.data) return
    const next: Record<string, { score: string; feedback: string }> = {}
    for (const row of rosterQ.data.content) {
      next[row.studentProfileId] = {
        score: row.awardedScore == null ? '' : String(row.awardedScore),
        feedback: row.feedback ?? '',
      }
    }
    setDraft(next)
  }, [rosterQ.data])

  if (detailQ.isError) return <ErrorState error={detailQ.error} onRetry={() => void detailQ.refetch()} />
  if (detailQ.isPending) return <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-24 w-full" />)}</div>
  const a = detailQ.data
  const badge = a.status === 'DRAFT' ? DRAFT : a.status === 'ARCHIVED' ? ARCHIVED : LIVE

  const record = async (row: RosterEntry, status: TrackingStatus) => {
    const values = draft[row.studentProfileId] ?? { score: '', feedback: '' }
    const score = values.score.trim() === '' ? null : Number(values.score)
    if (score != null && !Number.isFinite(score)) return
    await run(async () => {
      await save.mutateAsync({ studentId: row.studentProfileId, status, score, feedback: values.feedback || null })
      await refresh(assignmentKeys.all)
    }, status === 'SUBMITTED' ? `${row.firstName} marked as submitted.` : `${row.firstName} moved back to pending.`)
  }

  return (
    <>
      <PageHeader title={a.title} description={[typeLabel(a.assignmentType), audienceLabel(a.audience), a.subjectName].filter(Boolean).join(' · ')}
        actions={<Link to={`/${slug}/assignments` as never}><Button variant="secondary"><ArrowLeft className="h-4 w-4" aria-hidden />Assignments</Button></Link>} />
      <Card className="mb-5 p-4">
        <div className="flex flex-wrap items-center gap-2"><Badge tone={badge.tone}>{badge.label}</Badge>{a.dueDate && <Badge>Due {date(a.dueDate)}</Badge>}{a.allottedMarks != null && <Badge>{a.allottedMarks} marks</Badge>}</div>
        <p className="mt-2 text-xs text-ink-3">Assigned {date(a.assignedDate)} · {a.academicSessionName}{a.createdByName ? ` · Issued by ${a.createdByName}` : ''}{a.publishedAt ? ` · Published ${dateTime(a.publishedAt)}` : ''}</p>
        {a.description && <p className="mt-3 whitespace-pre-line text-sm text-ink-2">{a.description}</p>}
        {a.attachments.length > 0 && (
          <div className="mt-3 flex flex-wrap gap-2">
            {a.attachments.map((file) => <Button key={file.assetId} variant="secondary" size="sm" onClick={() => void downloadFile(`/assignments/${assignmentId}/attachments/${file.assetId}/content`, file.fileName)}>
              <Paperclip className="h-3 w-3" aria-hidden />{file.fileName}
            </Button>)}
          </div>
        )}
        {a.targets.length > 0 && (
          <p className="mt-3 text-xs text-ink-3">Targets: {a.targets.map((t) => t.targetLabel).join(', ')}</p>
        )}
      </Card>

      {statsQ.data && (
        <div className="mb-5 grid grid-cols-2 gap-3 sm:grid-cols-4">
          {[
            { label: 'Students', value: statsQ.data.total },
            { label: 'Submitted', value: statsQ.data.submitted },
            { label: 'Pending', value: statsQ.data.pending },
            { label: 'Completion', value: `${statsQ.data.completionPercentage}%` },
          ].map((s) => <Card key={s.label} className="p-4"><p className="text-xs uppercase tracking-wide text-ink-3">{s.label}</p><p className="mt-1 text-xl font-semibold text-ink">{s.value}</p></Card>)}
        </div>
      )}

      {a.status === 'DRAFT' && <EmptyState title="Still a draft" description="Publish this assignment to build the student roster and let parents see it." />}
      {a.status === 'PUBLISHED' && !has('ASSIGNMENT_TRACK') && <EmptyState title="Read-only" description="You can view this assignment, but recording completion needs tracking permission." />}
      {a.status === 'PUBLISHED' && has('ASSIGNMENT_TRACK') && (
        <>
          <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <Segmented label="Completion" value={status} onChange={(v) => { setStatus(v); setPage(0) }} options={[
              { value: 'ALL', label: 'All' }, { value: 'PENDING', label: 'Pending' }, { value: 'SUBMITTED', label: 'Submitted' },
            ]} />
            <Input aria-label="Search roster" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0) }} placeholder="Search student or admission number…" className="sm:max-w-xs" />
          </div>
          {rosterQ.isError ? <ErrorState error={rosterQ.error} onRetry={() => void rosterQ.refetch()} />
            : rosterQ.isPending ? <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-32 w-full" />)}</div>
              : (rosterQ.data?.content.length ?? 0) === 0 ? <EmptyState title="No students in this roster" description="No eligible students matched these filters." />
                : (
                  <div className="space-y-3">
                    {rosterQ.data!.content.map((row) => {
                      const values = draft[row.studentProfileId] ?? { score: '', feedback: '' }
                      const set = (patch: Partial<{ score: string; feedback: string }>) => setDraft((prev) => ({
                        ...prev, [row.studentProfileId]: { ...values, ...patch },
                      }))
                      return (
                        <Card key={row.studentProfileId} className="p-4">
                          <div className="flex flex-wrap items-start justify-between gap-2">
                            <div className="min-w-0">
                              <p className="font-medium text-ink">{row.firstName} {row.lastName}</p>
                              <p className="text-xs text-ink-3">{[row.admissionNumber, row.classSectionName].filter(Boolean).join(' · ')}</p>
                            </div>
                            <Badge tone={row.status === 'SUBMITTED' ? 'ok' : 'warn'}>{row.status === 'SUBMITTED' ? 'Submitted' : 'Pending'}</Badge>
                          </div>
                          <div className="mt-3 flex flex-wrap gap-2" role="radiogroup" aria-label={`Completion for ${row.firstName} ${row.lastName}`}>
                            <Button size="sm" variant={row.status === 'SUBMITTED' ? 'primary' : 'secondary'} aria-checked={row.status === 'SUBMITTED'} role="radio"
                              onClick={() => void record(row, 'SUBMITTED')}>Mark submitted</Button>
                            <Button size="sm" variant={row.status === 'PENDING' ? 'primary' : 'secondary'} aria-checked={row.status === 'PENDING'} role="radio"
                              onClick={() => void record(row, 'PENDING')}>Mark pending</Button>
                          </div>
                          <div className="mt-3 grid gap-3 sm:grid-cols-3">
                            <div>
                              <label className="mb-1 block text-xs text-ink-3" htmlFor={`score-${row.studentProfileId}`}>Score {a.allottedMarks != null ? `(of ${a.allottedMarks})` : '(optional)'}</label>
                              <Input id={`score-${row.studentProfileId}`} type="number" min={0} max={a.allottedMarks ?? undefined} step="0.5"
                                value={values.score} onChange={(e) => set({ score: e.target.value })} placeholder="—" />
                            </div>
                            <div className="sm:col-span-2">
                              <label className="mb-1 block text-xs text-ink-3" htmlFor={`feedback-${row.studentProfileId}`}>Feedback (optional)</label>
                              <Input id={`feedback-${row.studentProfileId}`} value={values.feedback} onChange={(e) => set({ feedback: e.target.value })} placeholder="A short remark" />
                            </div>
                          </div>
                          <div className="mt-2 flex flex-wrap items-center gap-2">
                            <Button size="sm" variant="secondary" disabled={!has('ASSIGNMENT_SCORE')}
                              onClick={() => void run(async () => {
                                const score = values.score.trim() === '' ? null : Number(values.score)
                                if (score != null && a.allottedMarks != null && score > a.allottedMarks) throw new Error(`Score cannot exceed ${a.allottedMarks}`)
                                if (score != null && score < 0) throw new Error('Score cannot be negative')
                                await save.mutateAsync({ studentId: row.studentProfileId, status: row.status, score, feedback: values.feedback || null })
                                await refresh(assignmentKeys.all)
                              }, 'Marks saved.')}>Save marks & feedback</Button>
                            {row.recordedByName && <span className="text-xs text-ink-3">Recorded by {row.recordedByName}{row.recordedAt ? ` · ${dateTime(row.recordedAt)}` : ''}</span>}
                          </div>
                        </Card>
                      )
                    })}
                    <Pagination page={page} meta={rosterQ.data!.page} size={PAGE} onPage={setPage} />
                  </div>
                )
              }
        </>
      )}
    </>
  )
}
