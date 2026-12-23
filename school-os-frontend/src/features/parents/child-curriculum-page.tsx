import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { BookOpen } from 'lucide-react'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { useGetMyChildrenCrossBranch } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import type { ChildSummaryResponse } from '@/lib/api/generated/model'
import { curriculumKeys, getParentCurriculumSchemes } from '@/features/academics/curriculum/curriculum-api'
import { CURRICULUM_PROGRESS_LABELS, type CurriculumProgressStatus } from '@/features/academics/curriculum/curriculum-types'

function progressTone(status: CurriculumProgressStatus): 'neutral' | 'brand' | 'ok' | 'warn' {
  if (status === 'COMPLETED') return 'ok'
  if (status === 'IN_PROGRESS') return 'brand'
  if (status === 'PENDING') return 'warn'
  return 'neutral'
}

function formatUpdatedAt(value: string): string {
  const date = new Date(value)
  return Number.isNaN(date.getTime())
    ? value
    : new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(date)
}

export function ChildCurriculumPage() {
  const childrenQuery = useGetMyChildrenCrossBranch({ query: { retry: false } })
  const children = (childrenQuery.data ?? []) as ChildSummaryResponse[]
  const [selectedId, setSelectedId] = useState('')
  const child = children.find((item) => item.studentProfileId === selectedId) ?? children[0]
  const studentId = child?.studentProfileId ?? ''
  const curriculumQuery = useQuery({
    queryKey: curriculumKeys.parentSchemes(studentId),
    queryFn: () => getParentCurriculumSchemes(studentId),
    enabled: !!studentId,
    retry: false,
    staleTime: 30_000,
  })

  if (childrenQuery.isError) {
    return (
      <>
        <PageHeader title="Children's learning" description="Published learning plans and teaching progress for your linked children." />
        <ErrorState error={childrenQuery.error} onRetry={() => void childrenQuery.refetch()} />
      </>
    )
  }

  return (
    <>
      <PageHeader
        title="Children's learning"
        description="See published subject plans and the progress recorded by your child's teachers."
      />
      {childrenQuery.isPending ? <Skeleton className="h-16 w-full" />
        : children.length === 0 ? <EmptyState title="No linked children" description="Ask the school office to link your account to your child's record." />
          : (
            <div className="space-y-5">
              <div className="max-w-md">
                <label htmlFor="curriculum-child" className="mb-1.5 block text-sm font-medium text-ink">Child</label>
                <Select
                  id="curriculum-child"
                  value={child?.studentProfileId ?? ''}
                  onChange={(event) => setSelectedId(event.target.value)}
                >
                  {children.map((item) => <option key={item.studentProfileId} value={item.studentProfileId}>
                    {[item.firstName, item.lastName].filter(Boolean).join(' ')}
                    {item.classSectionName ? ` · ${item.classSectionName}` : ''}
                  </option>)}
                </Select>
              </div>
              {curriculumQuery.isError
                ? <ErrorState error={curriculumQuery.error} onRetry={() => void curriculumQuery.refetch()} />
                : curriculumQuery.isPending ? (
                  <div className="space-y-3"><Skeleton className="h-28 w-full" /><Skeleton className="h-28 w-full" /></div>
                )
                  : curriculumQuery.isSuccess ? (
                    <>
                      <Card className="p-4">
                        <h2 className="text-sm font-semibold text-ink">School details</h2>
                        <dl className="mt-3 grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
                          <div><dt className="text-xs text-ink-3">Academic year</dt><dd className="mt-1 font-medium text-ink">{curriculumQuery.data.academicSessionName || 'Not available'}</dd></div>
                          <div><dt className="text-xs text-ink-3">Term</dt><dd className="mt-1 font-medium text-ink">{curriculumQuery.data.termName || 'Not available'}</dd></div>
                          <div><dt className="text-xs text-ink-3">Class</dt><dd className="mt-1 font-medium text-ink">{curriculumQuery.data.className || 'Not assigned'}</dd></div>
                          <div><dt className="text-xs text-ink-3">Section</dt><dd className="mt-1 font-medium text-ink">{curriculumQuery.data.sectionName || child?.classSectionName || 'Not assigned'}</dd></div>
                        </dl>
                      </Card>
                      {curriculumQuery.data.schemes.length === 0
                        ? <EmptyState title="No published learning plans yet" description="There are no published subject plans for this child's current term." />
                        : (
                          <div className="grid gap-4 lg:grid-cols-2">
                            {curriculumQuery.data.schemes.map((scheme) => (
                              <Card key={`${scheme.subjectName}-${scheme.termName ?? ''}`} className="overflow-hidden">
                                <div className="flex items-start gap-3 border-b border-line p-4">
                                  <span className="rounded-lg bg-brand-soft p-2 text-brand"><BookOpen className="h-4 w-4" aria-hidden /></span>
                                  <div className="min-w-0 flex-1">
                                    <h2 className="font-semibold text-ink">{scheme.subjectName}</h2>
                                    <p className="mt-1 text-sm text-ink-2">{scheme.termName ? `${scheme.termName} · ` : ''}Published learning plan</p>
                                    {scheme.publishedAt && <p className="mt-1 text-xs text-ink-3">Published {formatUpdatedAt(scheme.publishedAt)}</p>}
                                  </div>
                                </div>
                                <div className="space-y-4 p-4">
                                  <section className="rounded-lg bg-surface-2 p-3" aria-label={`${scheme.subjectName} coverage`}>
                                    <h3 className="text-sm font-semibold text-ink">Learning progress</h3>
                                    {scheme.coverage.totalItems === 0
                                      ? <p className="mt-1 text-sm text-ink-2">No learning items are listed in this plan yet.</p>
                                      : <>
                                        <p className="mt-1 text-sm text-ink-2">{scheme.coverage.completedItems} of {scheme.coverage.totalItems} learning items completed</p>
                                        <dl className="mt-2 grid grid-cols-2 gap-x-3 gap-y-1 text-xs text-ink-2 sm:grid-cols-4">
                                          <div><dt>Not started</dt><dd className="font-semibold text-ink">{scheme.coverage.notStartedItems}</dd></div>
                                          <div><dt>In progress</dt><dd className="font-semibold text-ink">{scheme.coverage.inProgressItems}</dd></div>
                                          <div><dt>Pending</dt><dd className="font-semibold text-ink">{scheme.coverage.pendingItems}</dd></div>
                                          <div><dt>Completed</dt><dd className="font-semibold text-ink">{scheme.coverage.completedItems}</dd></div>
                                        </dl>
                                      </>}
                                    {scheme.lastUpdatedAt && <p className="mt-2 text-xs text-ink-3">Last teaching update: {formatUpdatedAt(scheme.lastUpdatedAt)}</p>}
                                  </section>
                                  {scheme.weeks.map((week) => (
                                    <section key={`${week.order}-${week.label}`}>
                                      <h3 className="text-sm font-semibold text-ink">{week.label}</h3>
                                      {week.description && <p className="mt-1 text-sm text-ink-3">{week.description}</p>}
                                      <div className="mt-2 space-y-3">
                                        {week.topics.map((topic) => (
                                          <div key={`${week.order}-${topic.order}-${topic.title}`} className="rounded-lg bg-surface-2 p-3">
                                            <div className="flex flex-wrap items-center justify-between gap-2">
                                              <p className="text-sm font-medium text-ink">{topic.title}</p>
                                              <Badge tone={progressTone(topic.progress)}>
                                                {CURRICULUM_PROGRESS_LABELS[topic.progress]}
                                              </Badge>
                                            </div>
                                            {topic.description && <p className="mt-1 text-xs text-ink-2">{topic.description}</p>}
                                            {topic.lastUpdatedAt && <p className="mt-1 text-xs text-ink-3">Updated {formatUpdatedAt(topic.lastUpdatedAt)}</p>}
                                            {topic.subtopics.length > 0 && (
                                              <ul className="mt-2 space-y-2 border-l border-line pl-3">
                                                {topic.subtopics.map((subtopic) => (
                                                  <li key={`${week.order}-${topic.order}-${subtopic.order}-${subtopic.title}`} className="flex items-center justify-between gap-2 text-xs">
                                                    <span className="text-ink-2">
                                                      {subtopic.title}
                                                      {subtopic.lastUpdatedAt && <span className="mt-0.5 block text-ink-3">Updated {formatUpdatedAt(subtopic.lastUpdatedAt)}</span>}
                                                    </span>
                                                    <Badge tone={progressTone(subtopic.progress)}>
                                                      {CURRICULUM_PROGRESS_LABELS[subtopic.progress]}
                                                    </Badge>
                                                  </li>
                                                ))}
                                              </ul>
                                            )}
                                          </div>
                                        ))}
                                      </div>
                                    </section>
                                  ))}
                                </div>
                              </Card>
                            ))}
                          </div>
                        )}
                    </>
                  )
                    : null}
            </div>
          )}
    </>
  )
}
