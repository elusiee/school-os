import { useEffect, useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useSearch } from '@tanstack/react-router'
import { Paperclip } from 'lucide-react'
import { useLocale } from '@/features/settings/brand-context'
import { Button } from '@/components/ui/button'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { Select, Segmented } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { downloadFile } from '@/lib/download'
import { fullName } from '@/lib/format'
import { useGetMyChildSummariesCrossBranch, useGetMyChildrenCrossBranch } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import type { ParentChildSummaryResponse } from '@/lib/api/generated/model'
import { assignmentKeys, listParentAssignments, typeLabel, type ParentAssignment } from '@/lib/api/assignments'

export function ChildAssignmentsPage() {
  const { date, dateTime } = useLocale()
  const search = useSearch({ strict: false }) as { child?: string }
  const summaries = useGetMyChildSummariesCrossBranch({ query: { retry: false } })
  const fallback = useGetMyChildrenCrossBranch({ query: { retry: false, enabled: summaries.isError } })
  const children = useMemo(() => (summaries.data ?? (summaries.isError ? fallback.data : undefined) ?? []) as ParentChildSummaryResponse[], [summaries.data, summaries.isError, fallback.data])
  const [childId, setChildId] = useState('')
  const [filter, setFilter] = useState<'ALL' | 'PENDING' | 'SUBMITTED'>('ALL')
  const [openId, setOpenId] = useState<string | null>(null)

  useEffect(() => {
    if (childId) return
    const requested = children.find((c) => c.studentProfileId === search.child)
    const initial = requested ?? children[0]
    if (initial?.studentProfileId) setChildId(initial.studentProfileId)
  }, [children, search.child, childId])

  const q = useQuery({
    queryKey: assignmentKeys.parent(childId),
    queryFn: () => listParentAssignments(childId),
    enabled: !!childId,
    retry: false,
  })
  const child = children.find((c) => c.studentProfileId === childId)
  const rows = (q.data ?? []).filter((a) => filter === 'ALL' || a.completionStatus === filter)

  return (
    <>
      <PageHeader title="Assignments" description="Homework, classwork and projects published for your children. You can see the record, but only teachers can change it." />
      {children.length === 0 ? (
        <EmptyState title="No linked children" description="Once a child is linked to your account, their assignments will appear here." />
      ) : (
        <>
          <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="sm:max-w-sm sm:flex-1">
              <label className="mb-1 block text-sm font-medium text-ink" htmlFor="assignment-child">Child</label>
              <Select id="assignment-child" value={childId} onChange={(e) => { setChildId(e.target.value); setOpenId(null) }}>
                {children.map((c) => <option key={c.studentProfileId} value={c.studentProfileId}>{fullName(c)}{c.classSectionName ? ` · ${c.classSectionName}` : ''}</option>)}
              </Select>
            </div>
            <Segmented label="Status" value={filter} onChange={setFilter} options={[
              { value: 'ALL', label: 'All' }, { value: 'PENDING', label: 'Pending' }, { value: 'SUBMITTED', label: 'Submitted' },
            ]} />
          </div>
          {child && <p className="mb-3 text-xs text-ink-3">{child.branchName ? `${child.branchName} · ` : ''}{child.relationship ?? 'Linked child'}</p>}
          {q.isError ? <ErrorState error={q.error} onRetry={() => void q.refetch()} />
            : q.isPending ? <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-24 w-full" />)}</div>
              : rows.length === 0 ? <EmptyState title="Nothing here yet" description={filter === 'ALL' ? 'No assignments have been published for this child.' : `No ${filter.toLowerCase()} assignments for this child.`} />
                : (
                  <div className="space-y-3">
                    {rows.map((a) => <AssignmentCard key={a.id} assignment={a} childId={childId} expanded={openId === a.id}
                      onToggle={() => setOpenId(openId === a.id ? null : a.id)} date={date} dateTime={dateTime} />)}
                  </div>
                )}
        </>
      )}
    </>
  )
}

function AssignmentCard({ assignment: a, childId, expanded, onToggle, date, dateTime }: {
  assignment: ParentAssignment
  childId: string
  expanded: boolean
  onToggle: () => void
  date: (value: string) => string
  dateTime: (value: string) => string
}) {
  const submitted = a.completionStatus === 'SUBMITTED'
  return (
    <Card className="p-4">
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="min-w-0 flex-1">
          <button type="button" onClick={onToggle} className="text-left font-medium text-ink hover:underline">{a.title}</button>
          <div className="mt-1 flex flex-wrap gap-2">
            <Badge>{typeLabel(a.assignmentType)}</Badge>
            {a.subjectName && <Badge>{a.subjectName}</Badge>}
            <Badge tone={submitted ? 'ok' : 'warn'}>{submitted ? 'Submitted' : 'Pending'}</Badge>
          </div>
          <p className="mt-2 text-xs text-ink-3">Assigned {date(a.assignedDate)}{a.dueDate ? ` · Due ${date(a.dueDate)}` : ''}{a.issuerName ? ` · ${a.issuerName}` : ''}</p>
        </div>
        <Button variant="secondary" size="sm" onClick={onToggle}>{expanded ? 'Hide details' : 'Details'}</Button>
      </div>
      {expanded && (
        <div className="mt-3 border-t border-line pt-3">
          {a.description && <p className="whitespace-pre-line text-sm text-ink-2">{a.description}</p>}
          <div className="mt-3 grid gap-3 sm:grid-cols-2">
            <div className="rounded-lg bg-surface-2 p-3">
              <p className="text-xs uppercase tracking-wide text-ink-3">Marks</p>
              <p className="mt-1 text-sm text-ink">{a.awardedScore != null ? `${a.awardedScore}${a.allottedMarks != null ? ` / ${a.allottedMarks}` : ''}` : 'Not recorded'}</p>
            </div>
            <div className="rounded-lg bg-surface-2 p-3">
              <p className="text-xs uppercase tracking-wide text-ink-3">Teacher feedback</p>
              <p className="mt-1 text-sm text-ink">{a.feedback || 'No feedback recorded.'}</p>
            </div>
          </div>
          {a.recordedAt && <p className="mt-2 text-xs text-ink-3">Status recorded {dateTime(a.recordedAt)}</p>}
          {a.attachments.length > 0 && (
            <div className="mt-3 flex flex-wrap gap-2">
              {a.attachments.map((file) => <Button key={file.assetId} variant="secondary" size="sm"
                onClick={() => void downloadFile(`/parents/me/assignments/${a.id}/attachments/${file.assetId}/content?childStudentProfileId=${encodeURIComponent(childId)}`, file.fileName)}>
                <Paperclip className="h-3 w-3" aria-hidden />{file.fileName}
              </Button>)}
            </div>
          )}
        </div>
      )}
    </Card>
  )
}
