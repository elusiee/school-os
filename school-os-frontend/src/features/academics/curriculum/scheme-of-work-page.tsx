import { useMemo, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { ArrowDown, ArrowUp, BookOpen, Check, Plus, Send, Sparkles } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, Field, Input, Textarea, Badge, Skeleton } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useListSessions, useListTerms } from '@/lib/api/generated/endpoints/academic-controller/academic-controller'
import { useListClasses, useListSubjects } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import {
  archiveCurriculumScheme,
  createCurriculumScheme,
  curriculumKeys,
  getCurriculumProgressHistory,
  getCurriculumProgress,
  listCurriculumSchemes,
  listCurriculumTeachingSections,
  publishCurriculumScheme,
  startCurriculumRevision,
  updateCurriculumDraft,
  updateCurriculumProgress,
  type CurriculumScheme,
  type CurriculumWeek,
} from './curriculum-api'
import { CURRICULUM_PROGRESS_LABELS, CURRICULUM_PROGRESS_STATUSES, type CurriculumProgressStatus } from './curriculum-types'

const emptyWeek = (order: number): CurriculumWeek => ({ label: `Week ${order}`, description: '', topics: [] })
const emptyTopic = () => ({ title: '', description: '', teachingNotes: '', subtopics: [] })
const moveItem = <T,>(items: T[], index: number, targetIndex: number) => {
  if (targetIndex < 0 || targetIndex >= items.length) return items
  const next = [...items]
  const [item] = next.splice(index, 1)
  next.splice(targetIndex, 0, item)
  return next
}

function SchemeEditor({
  existing,
  onCancel,
  onSaved,
}: {
  existing: CurriculumScheme | null
  onCancel: () => void
  onSaved: () => void
}) {
  const run = useRun()
  const queryClient = useQueryClient()
  const sessions = useListSessions({ includeArchived: false })
  const classes = useListClasses({ includeArchived: false })
  const subjects = useListSubjects({ includeArchived: false })
  const [sessionId, setSessionId] = useState(existing?.academicSessionId ?? '')
  const terms = useListTerms(sessionId, { includeArchived: false }, { query: { enabled: !!sessionId } })
  const [termId, setTermId] = useState(existing?.termId ?? '')
  const [classId, setClassId] = useState(existing?.classId ?? '')
  const [subjectId, setSubjectId] = useState(existing?.subjectId ?? '')
  const [weeks, setWeeks] = useState<CurriculumWeek[]>(existing?.weeks ?? [emptyWeek(1)])
  const [saving, setSaving] = useState(false)
  const [validationError, setValidationError] = useState('')

  const save = async () => {
    setValidationError('')
    if (!existing && (!sessionId || !termId || !classId || !subjectId)) {
      setValidationError('Choose the academic session, term, class and subject before saving.')
      return
    }
    if (weeks.length === 0) {
      setValidationError('Add at least one week to the draft.')
      return
    }
    const invalidWeek = weeks.find((week) => !week.label.trim())
    if (invalidWeek) {
      setValidationError('Every week needs a label.')
      return
    }
    const invalidTopic = weeks.find((week) => week.topics.find((topic) => !topic.title.trim()))
    if (invalidTopic) {
      setValidationError('Every topic needs a title. Remove blank topics or complete their titles.')
      return
    }
    const invalidSubtopic = weeks.find((week) => week.topics.find((topic) =>
      topic.subtopics.find((subtopic) => !subtopic.title.trim())))
    if (invalidSubtopic) {
      setValidationError('Every subtopic needs a title. Remove blank subtopics or complete their titles.')
      return
    }
    setSaving(true)
    const success = await run(async () => {
      if (existing) {
        await updateCurriculumDraft(existing.id, { weeks: toRequestWeeks(weeks) })
      } else {
        await createCurriculumScheme({ academicSessionId: sessionId, termId, classId, subjectId, weeks: toRequestWeeks(weeks) })
      }
      await queryClient.invalidateQueries({ queryKey: curriculumKeys.schemesBase() })
    }, existing ? 'Draft saved.' : 'Scheme created as a draft.')
    setSaving(false)
    if (success) onSaved()
  }

  const updateWeek = (weekIndex: number, patch: Partial<CurriculumWeek>) =>
    setWeeks((current) => current.map((week, index) => index === weekIndex ? { ...week, ...patch } : week))

  const updateTopic = (weekIndex: number, topicIndex: number, patch: Partial<CurriculumWeek['topics'][number]>) =>
    setWeeks((current) => current.map((week, index) => index === weekIndex
      ? { ...week, topics: week.topics.map((topic, topicPosition) => topicPosition === topicIndex ? { ...topic, ...patch } : topic) }
      : week))

  return (
    <Card className="space-y-5 p-5">
      <div>
        <h2 className="font-semibold text-ink">{existing ? `Edit revision ${existing.revisionNumber}` : 'New scheme draft'}</h2>
        <p className="mt-1 text-sm text-ink-3">Weeks and labels are configurable. Nothing is published until you publish this revision.</p>
      </div>
      {!existing && (
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="curriculum-session" label="Academic session" required>
            {(attrs) => <Select {...attrs} value={sessionId} onChange={(event) => { setSessionId(event.target.value); setTermId('') }} placeholder="Choose a session">
              {(sessions.data ?? []).map((session) => <option key={session.id} value={session.id}>{session.name}</option>)}
            </Select>}
          </Field>
          <Field id="curriculum-term" label="Term" required>
            {(attrs) => <Select {...attrs} value={termId} onChange={(event) => setTermId(event.target.value)} disabled={!sessionId} placeholder="Choose a term">
              {(terms.data ?? []).map((term) => <option key={term.id} value={term.id}>{term.name}</option>)}
            </Select>}
          </Field>
          <Field id="curriculum-class" label="Class" required>
            {(attrs) => <Select {...attrs} value={classId} onChange={(event) => setClassId(event.target.value)} placeholder="Choose a class">
              {(classes.data ?? []).filter((item) => item.isActive !== false).map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
            </Select>}
          </Field>
          <Field id="curriculum-subject" label="Subject" required>
            {(attrs) => <Select {...attrs} value={subjectId} onChange={(event) => setSubjectId(event.target.value)} placeholder="Choose a subject">
              {(subjects.data ?? []).filter((item) => item.isActive !== false).map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
            </Select>}
          </Field>
        </div>
      )}
      <div className="space-y-4">
        {weeks.map((week, weekIndex) => (
          <section key={weekIndex} className="space-y-3 rounded-xl border border-line bg-surface-2/40 p-4" aria-label={`Week ${weekIndex + 1}`}>
            <div className="flex items-start gap-3">
              <Field id={`week-label-${weekIndex}`} label="Week label" required>
                {(attrs) => <Input {...attrs} value={week.label} onChange={(event) => updateWeek(weekIndex, { label: event.target.value })} />}
              </Field>
              <div className="mt-7 flex gap-1">
                <Button type="button" variant="ghost" size="icon" aria-label={`Move week ${weekIndex + 1} up`} disabled={weekIndex === 0} onClick={() =>
                  setWeeks((current) => moveItem(current, weekIndex, weekIndex - 1))}><ArrowUp className="h-4 w-4" /></Button>
                <Button type="button" variant="ghost" size="icon" aria-label={`Move week ${weekIndex + 1} down`} disabled={weekIndex === weeks.length - 1} onClick={() =>
                  setWeeks((current) => moveItem(current, weekIndex, weekIndex + 1))}><ArrowDown className="h-4 w-4" /></Button>
              </div>
              <Button className="mt-7" variant="secondary" size="sm" onClick={() => setWeeks((current) => current.filter((_, index) => index !== weekIndex))} disabled={weeks.length === 1}>Remove week</Button>
            </div>
            <Field id={`week-description-${weekIndex}`} label="Week description">
              {(attrs) => <Textarea {...attrs} value={week.description ?? ''} onChange={(event) => updateWeek(weekIndex, { description: event.target.value })} rows={2} />}
            </Field>
            {week.topics.map((topic, topicIndex) => (
              <div key={topicIndex} className="space-y-3 rounded-lg border border-line bg-surface p-3">
                <div className="grid gap-3 sm:grid-cols-[1fr_auto]">
                  <Field id={`topic-title-${weekIndex}-${topicIndex}`} label="Topic" required>
                    {(attrs) => <Input {...attrs} value={topic.title} onChange={(event) => updateTopic(weekIndex, topicIndex, { title: event.target.value })} />}
                  </Field>
                  <div className="flex items-end gap-1">
                    <Button type="button" variant="ghost" size="icon" aria-label={`Move topic ${topicIndex + 1} up`} disabled={topicIndex === 0} onClick={() =>
                      updateWeek(weekIndex, { topics: moveItem(week.topics, topicIndex, topicIndex - 1) })}><ArrowUp className="h-4 w-4" /></Button>
                    <Button type="button" variant="ghost" size="icon" aria-label={`Move topic ${topicIndex + 1} down`} disabled={topicIndex === week.topics.length - 1} onClick={() =>
                      updateWeek(weekIndex, { topics: moveItem(week.topics, topicIndex, topicIndex + 1) })}><ArrowDown className="h-4 w-4" /></Button>
                    <Button variant="ghost" size="sm" onClick={() => updateWeek(weekIndex, {
                      topics: week.topics.filter((_, index) => index !== topicIndex),
                    })}>Remove topic</Button>
                  </div>
                </div>
                <Field id={`topic-description-${weekIndex}-${topicIndex}`} label="Description">
                  {(attrs) => <Textarea {...attrs} value={topic.description ?? ''} onChange={(event) => updateTopic(weekIndex, topicIndex, { description: event.target.value })} rows={2} />}
                </Field>
                <Field id={`topic-notes-${weekIndex}-${topicIndex}`} label="Private teaching notes" hint="These notes are for staff and are not shown in the parent portal.">
                  {(attrs) => <Textarea {...attrs} value={topic.teachingNotes ?? ''} onChange={(event) => updateTopic(weekIndex, topicIndex, { teachingNotes: event.target.value })} rows={2} />}
                </Field>
                <div className="space-y-2 border-l-2 border-line pl-3">
                  {topic.subtopics.map((subtopic, subtopicIndex) => (
                    <div key={subtopicIndex} className="flex gap-2">
                      <Input aria-label={`Subtopic ${subtopicIndex + 1}`} value={subtopic.title} onChange={(event) => {
                        const subtopics = topic.subtopics.map((item, index) => index === subtopicIndex ? { ...item, title: event.target.value } : item)
                        updateTopic(weekIndex, topicIndex, { subtopics })
                      }} placeholder="Subtopic" />
                      <Button type="button" variant="ghost" size="icon" aria-label={`Move subtopic ${subtopicIndex + 1} up`} disabled={subtopicIndex === 0} onClick={() =>
                        updateTopic(weekIndex, topicIndex, { subtopics: moveItem(topic.subtopics, subtopicIndex, subtopicIndex - 1) })}><ArrowUp className="h-4 w-4" /></Button>
                      <Button type="button" variant="ghost" size="icon" aria-label={`Move subtopic ${subtopicIndex + 1} down`} disabled={subtopicIndex === topic.subtopics.length - 1} onClick={() =>
                        updateTopic(weekIndex, topicIndex, { subtopics: moveItem(topic.subtopics, subtopicIndex, subtopicIndex + 1) })}><ArrowDown className="h-4 w-4" /></Button>
                      <Button variant="ghost" size="sm" onClick={() => updateTopic(weekIndex, topicIndex, {
                        subtopics: topic.subtopics.filter((_, index) => index !== subtopicIndex),
                      })}>Remove</Button>
                    </div>
                  ))}
                  <Button variant="secondary" size="sm" onClick={() => updateTopic(weekIndex, topicIndex, {
                    subtopics: [...topic.subtopics, { title: '' }],
                  })}><Plus className="h-4 w-4" aria-hidden />Add subtopic</Button>
                </div>
              </div>
            ))}
            <Button variant="secondary" size="sm" onClick={() => updateWeek(weekIndex, { topics: [...week.topics, emptyTopic()] })}>
              <Plus className="h-4 w-4" aria-hidden />Add topic
            </Button>
          </section>
        ))}
        <Button variant="secondary" onClick={() => setWeeks((current) => [...current, emptyWeek(current.length + 1)])}>
          <Plus className="h-4 w-4" aria-hidden />Add week
        </Button>
      </div>
      {validationError && (
        <p role="alert" className="rounded-lg border border-danger/30 bg-danger/5 px-3 py-2 text-sm text-danger">
          {validationError}
        </p>
      )}
      <div className="flex flex-wrap justify-end gap-2 border-t border-line pt-4">
        <Button variant="secondary" onClick={onCancel}>Cancel</Button>
        <Button onClick={() => void save()} loading={saving}><Check className="h-4 w-4" aria-hidden />Save draft</Button>
      </div>
    </Card>
  )
}

function toRequestWeeks(weeks: CurriculumWeek[]): CurriculumWeek[] {
  return weeks.map((week) => ({
    label: week.label,
    description: week.description ?? '',
    topics: week.topics.map((topic) => ({
      title: topic.title,
      description: topic.description ?? '',
      teachingNotes: topic.teachingNotes ?? '',
      subtopics: topic.subtopics.map((subtopic) => ({
        title: subtopic.title,
        description: subtopic.description ?? '',
        teachingNotes: subtopic.teachingNotes ?? '',
      })),
    })),
  }))
}

export function SchemeOfWorkPage() {
  const { has, hasSchoolWide } = usePermissions()
  const run = useRun()
  const queryClient = useQueryClient()
  const canManage = hasSchoolWide('SCHEME_OF_WORK_MANAGE')
  const canPublish = hasSchoolWide('SCHEME_OF_WORK_PUBLISH')
  const canUpdateProgress = has('CURRICULUM_PROGRESS_UPDATE')
  const canViewProgress = has('CURRICULUM_PROGRESS_VIEW')
  const canViewHistory = has('CURRICULUM_PROGRESS_HISTORY_VIEW')
  const [editing, setEditing] = useState<CurriculumScheme | null | undefined>(undefined)
  const [selectedSchemeId, setSelectedSchemeId] = useState('')
  const [selectedSectionId, setSelectedSectionId] = useState('')
  const [historyItemId, setHistoryItemId] = useState('')
  const [progressDrafts, setProgressDrafts] = useState<Record<string, { status: CurriculumProgressStatus; note: string }>>({})
  const [savingProgressItemId, setSavingProgressItemId] = useState('')
  const [filterSessionId, setFilterSessionId] = useState('')
  const [filterTermId, setFilterTermId] = useState('')
  const [filterClassId, setFilterClassId] = useState('')
  const [filterSubjectId, setFilterSubjectId] = useState('')
  const sessions = useListSessions({ includeArchived: false })
  const classes = useListClasses({ includeArchived: false })
  const subjects = useListSubjects({ includeArchived: false })
  const filterTerms = useListTerms(filterSessionId, { includeArchived: false }, { query: { enabled: !!filterSessionId } })
  const schemeFilters = useMemo(() => ({
    sessionId: filterSessionId || undefined,
    termId: filterTermId || undefined,
    classId: filterClassId || undefined,
    subjectId: filterSubjectId || undefined,
  }), [filterSessionId, filterTermId, filterClassId, filterSubjectId])
  const schemes = useQuery({
    queryKey: curriculumKeys.schemes(schemeFilters),
    queryFn: () => listCurriculumSchemes(schemeFilters),
  })
  const rows = schemes.data ?? []
  const selected = rows.find((scheme) => scheme.id === selectedSchemeId) ?? null
  const labelFor = (scheme: CurriculumScheme) => {
    const sessionName = sessions.data?.find((item) => item.id === scheme.academicSessionId)?.name
    const className = classes.data?.find((item) => item.id === scheme.classId)?.name
    const subjectName = subjects.data?.find((item) => item.id === scheme.subjectId)?.name
    return [sessionName, className, subjectName, `Term ${scheme.termId.slice(0, 8)}`].filter(Boolean).join(' · ')
  }
  const teachingSections = useQuery({
    queryKey: curriculumKeys.teachingSections(selected?.id ?? ''),
    queryFn: () => listCurriculumTeachingSections(selected!.id),
    enabled: !!selected && selected.status === 'PUBLISHED' && (canViewProgress || canUpdateProgress),
  })
  const progress = useQuery({
    queryKey: curriculumKeys.progress(selected?.id ?? '', selectedSectionId),
    queryFn: () => getCurriculumProgress(selected!.id, selectedSectionId),
    enabled: !!selected && !!selectedSectionId && (canViewProgress || canUpdateProgress) && selected.status === 'PUBLISHED',
  })
  const progressHistory = useQuery({
    queryKey: curriculumKeys.progressHistory(selected?.id ?? '', selectedSectionId, historyItemId),
    queryFn: () => getCurriculumProgressHistory(selected!.id, selectedSectionId, historyItemId),
    enabled: !!selected && !!selectedSectionId && !!historyItemId && canViewHistory,
  })

  const refresh = async () => {
    await queryClient.invalidateQueries({ queryKey: curriculumKeys.schemesBase() })
    if (selected) await queryClient.invalidateQueries({ queryKey: curriculumKeys.progress(selected.id, selectedSectionId) })
  }

  const startRevision = async (scheme: CurriculumScheme) => {
    const success = await run(async () => {
      await startCurriculumRevision(scheme.id)
      await refresh()
    }, 'A new editable revision is ready.')
    if (success) {
      const next = await queryClient.fetchQuery({
        queryKey: curriculumKeys.schemes(schemeFilters),
        queryFn: () => listCurriculumSchemes(schemeFilters),
      })
      setEditing(next.find((item) => item.id === scheme.id) ?? null)
    }
  }

  return (
    <>
      <PageHeader
        title="Scheme of Work"
        description="Plan curriculum by session, term, class and subject. Published revisions are read-only; edits start a new revision."
        actions={canManage ? <Button onClick={() => setEditing(null)}><Plus className="h-4 w-4" aria-hidden />New scheme</Button> : undefined}
      />
      {editing === undefined && (
        <Card className="mb-5 p-4">
          <div className="mb-3">
            <h2 className="font-semibold text-ink">Find a scheme</h2>
            <p className="mt-1 text-sm text-ink-3">Filter by the school-wide academic context.</p>
          </div>
          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5">
            <Field id="scheme-filter-session" label="Academic session">
              {(attrs) => <Select {...attrs} value={filterSessionId} onChange={(event) => {
                setFilterSessionId(event.target.value)
                setFilterTermId('')
                setSelectedSchemeId('')
                setSelectedSectionId('')
              }} placeholder="All sessions">
                {(sessions.data ?? []).map((session) => <option key={session.id} value={session.id}>{session.name}</option>)}
              </Select>}
            </Field>
            <Field id="scheme-filter-term" label="Term">
              {(attrs) => <Select {...attrs} value={filterTermId} disabled={!filterSessionId} onChange={(event) => {
                setFilterTermId(event.target.value)
                setSelectedSchemeId('')
                setSelectedSectionId('')
              }} placeholder="All terms">
                {(filterTerms.data ?? []).map((term) => <option key={term.id} value={term.id}>{term.name}</option>)}
              </Select>}
            </Field>
            <Field id="scheme-filter-class" label="Class">
              {(attrs) => <Select {...attrs} value={filterClassId} onChange={(event) => {
                setFilterClassId(event.target.value)
                setSelectedSchemeId('')
                setSelectedSectionId('')
              }} placeholder="All classes">
                {(classes.data ?? []).filter((item) => item.isActive !== false).map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
              </Select>}
            </Field>
            <Field id="scheme-filter-subject" label="Subject">
              {(attrs) => <Select {...attrs} value={filterSubjectId} onChange={(event) => {
                setFilterSubjectId(event.target.value)
                setSelectedSchemeId('')
                setSelectedSectionId('')
              }} placeholder="All subjects">
                {(subjects.data ?? []).filter((item) => item.isActive !== false).map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
              </Select>}
            </Field>
            <div className="flex items-end">
              <Button variant="secondary" onClick={() => {
                setFilterSessionId('')
                setFilterTermId('')
                setFilterClassId('')
                setFilterSubjectId('')
                setSelectedSchemeId('')
                setSelectedSectionId('')
              }}>Clear filters</Button>
            </div>
          </div>
        </Card>
      )}
      {editing !== undefined && canManage && (
        <SchemeEditor
          key={editing?.id ?? 'new'}
          existing={editing}
          onCancel={() => setEditing(undefined)}
          onSaved={() => { setEditing(undefined); void refresh() }}
        />
      )}
      {schemes.isError ? <ErrorState error={schemes.error} onRetry={() => void schemes.refetch()} />
        : schemes.isPending ? <div className="space-y-3">{[0, 1].map((i) => <Skeleton key={i} className="h-24 w-full" />)}</div>
        : rows.length === 0 ? <EmptyState title="No schemes available" description={canManage ? 'Create a draft and add the topics your school has approved.' : 'Published schemes for your assigned subjects will appear here.'} />
        : (
          <div className="grid gap-5 xl:grid-cols-[minmax(0,1.4fr)_minmax(18rem,0.8fr)]">
            <div className="space-y-3">
              {rows.map((scheme) => (
                <Card key={scheme.id} className={`p-4 ${selectedSchemeId === scheme.id ? 'border-brand ring-1 ring-brand' : ''}`}>
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <button className="min-w-0 flex-1 text-left" onClick={() => {
                      setSelectedSchemeId(scheme.id)
                      setSelectedSectionId('')
                      setHistoryItemId('')
                      setProgressDrafts({})
                    }}>
                      <p className="font-medium text-ink">Revision {scheme.revisionNumber}</p>
                      <p className="mt-1 text-xs text-ink-3">{labelFor(scheme)}</p>
                    </button>
                    <Badge tone={scheme.status === 'PUBLISHED' ? 'ok' : scheme.status === 'DRAFT' ? 'warn' : 'neutral'}>{scheme.status.toLowerCase()}</Badge>
                  </div>
                  <div className="mt-3 flex flex-wrap gap-2">
                    {canManage && scheme.status === 'DRAFT' && <Button size="sm" variant="secondary" onClick={() => setEditing(scheme)}>Edit draft</Button>}
                    {canManage && scheme.status === 'PUBLISHED' && <Button size="sm" variant="secondary" onClick={() => void startRevision(scheme)}><Sparkles className="h-4 w-4" aria-hidden />New revision</Button>}
                    {canPublish && scheme.status === 'DRAFT' && <Button size="sm" onClick={() => void run(async () => {
                      await publishCurriculumScheme(scheme.id)
                      await refresh()
                    }, 'Scheme published.') }><Send className="h-4 w-4" aria-hidden />Publish</Button>}
                    {canManage && <Button size="sm" variant="ghost" onClick={() => void run(async () => {
                      await archiveCurriculumScheme(scheme.id)
                      if (selectedSchemeId === scheme.id) setSelectedSchemeId('')
                      await refresh()
                    }, 'Scheme archived.')}>Archive</Button>}
                  </div>
                  <div className="mt-4 border-t border-line pt-3">
                    {scheme.weeks.map((week) => (
                      <div key={week.id ?? week.order} className="mb-3 last:mb-0">
                        <h3 className="text-sm font-semibold text-ink">{week.label}</h3>
                        {week.topics.map((topic) => <p key={topic.id ?? topic.order} className="mt-1 text-sm text-ink-2">• {topic.title}</p>)}
                      </div>
                    ))}
                  </div>
                </Card>
              ))}
            </div>
            {selected && selected.status === 'PUBLISHED' && (canViewProgress || canUpdateProgress) && (
              <Card className="h-fit space-y-4 p-4">
                <div>
                  <h2 className="font-semibold text-ink">Teaching progress</h2>
                  <p className="mt-1 text-sm text-ink-3">Progress is recorded for the exact section and subject you teach.</p>
                </div>
                {teachingSections.isError
                  ? <ErrorState error={teachingSections.error} onRetry={() => void teachingSections.refetch()} />
                  : teachingSections.isPending
                    ? <Skeleton className="h-10 w-full" />
                    : teachingSections.data?.length === 0
                      ? <EmptyState title="No assigned sections" description="No active section assignment matches this scheme's class, session and subject." />
                      : <>
                        <Field id="curriculum-section" label="Class section">
                          {(attrs) => <Select {...attrs} value={selectedSectionId} onChange={(event) => {
                            setSelectedSectionId(event.target.value)
                            setHistoryItemId('')
                            setProgressDrafts({})
                          }} placeholder="Choose an assigned section">
                            {(teachingSections.data ?? []).map((section) => <option key={section.id} value={section.id}>{section.name}</option>)}
                          </Select>}
                        </Field>
                        {progress.isError ? <ErrorState error={progress.error} onRetry={() => void progress.refetch()} />
                          : progress.isPending && selectedSectionId ? <Skeleton className="h-24 w-full" />
                          : selectedSectionId && <div className="space-y-4">
                    {selected.weeks.flatMap((week) => week.topics.flatMap((topic) => [
                      { id: topic.id, title: `${week.label}: ${topic.title}` },
                      ...topic.subtopics.map((subtopic) => ({ id: subtopic.id, title: `— ${subtopic.title}` })),
                    ])).map((item) => {
                      const row = progress.data?.find((current) => current.itemId === item.id)
                      if (!row || !item.id) return null
                      const draft = progressDrafts[item.id] ?? { status: row.status, note: row.note ?? '' }
                      return <div key={item.id} className="space-y-3 border-t border-line pt-3">
                        <div className="flex flex-wrap items-start justify-between gap-3">
                          <div className="min-w-0 flex-1">
                            <p className="text-sm font-medium text-ink">{item.title}</p>
                            {row.updatedAt && <p className="mt-1 text-xs text-ink-3">Last updated {new Date(row.updatedAt).toLocaleString()}</p>}
                          </div>
                          <Field id={`progress-status-${item.id}`} label="Delivery status">
                            {(attrs) => <Select {...attrs} disabled={!canUpdateProgress}
                              value={draft.status}
                              onChange={(event) => setProgressDrafts((current) => ({
                                ...current,
                                [item.id!]: { ...draft, status: event.target.value as CurriculumProgressStatus },
                              }))}>
                              {CURRICULUM_PROGRESS_STATUSES.map((status) => <option key={status} value={status}>{CURRICULUM_PROGRESS_LABELS[status]}</option>)}
                            </Select>}
                          </Field>
                        </div>
                        {canUpdateProgress && (
                          <Field id={`progress-note-${item.id}`} label="Progress note" hint="Optional, up to 1,000 characters. Each saved change is retained in history.">
                            {(attrs) => <Textarea {...attrs} rows={2} maxLength={1000} value={draft.note}
                              onChange={(event) => setProgressDrafts((current) => ({
                                ...current,
                                [item.id!]: { ...draft, note: event.target.value },
                              }))} />}
                          </Field>
                        )}
                        <div className="flex flex-wrap justify-end gap-2">
                          {canViewHistory && <Button type="button" size="sm" variant="secondary"
                            onClick={() => setHistoryItemId((current) => current === item.id ? '' : item.id!)}>
                            {historyItemId === item.id ? 'Hide history' : 'View history'}
                          </Button>}
                          {canUpdateProgress && <Button type="button" size="sm" loading={savingProgressItemId === item.id}
                            disabled={savingProgressItemId !== '' || (draft.status === row.status && draft.note === (row.note ?? ''))}
                            onClick={() => {
                              setSavingProgressItemId(item.id!)
                              void run(async () => {
                                await updateCurriculumProgress(selected.id, selectedSectionId, row.itemId, {
                                  status: draft.status,
                                  expectedVersion: row.version,
                                  note: draft.note || undefined,
                                })
                                setProgressDrafts((current) => {
                                  const next = { ...current }
                                  delete next[item.id!]
                                  return next
                                })
                                await queryClient.invalidateQueries({ queryKey: curriculumKeys.progress(selected.id, selectedSectionId) })
                              }, 'Teaching progress updated.').finally(() => setSavingProgressItemId(''))
                            }}>Save progress</Button>}
                        </div>
                        {canViewHistory && historyItemId === item.id && (
                          progressHistory.isError ? <ErrorState error={progressHistory.error} onRetry={() => void progressHistory.refetch()} />
                            : progressHistory.isPending ? <Skeleton className="h-16 w-full" />
                            : (progressHistory.data ?? []).length === 0
                              ? <p className="text-sm text-ink-3">No changes have been recorded yet.</p>
                              : <ol className="space-y-2 rounded-lg bg-surface-2/50 p-3" aria-label={`Progress history for ${item.title}`}>
                                {progressHistory.data?.map((entry, index) => (
                                  <li key={`${entry.createdAt}-${index}`} className="border-b border-line pb-2 last:border-0 last:pb-0">
                                    <p className="text-sm text-ink">
                                      {CURRICULUM_PROGRESS_LABELS[entry.previousStatus]} → {CURRICULUM_PROGRESS_LABELS[entry.newStatus]}
                                    </p>
                                    <p className="mt-1 text-xs text-ink-3">
                                      {new Date(entry.createdAt).toLocaleString()} · {entry.changedBy}
                                    </p>
                                    {entry.note && <p className="mt-1 whitespace-pre-wrap text-sm text-ink-2">{entry.note}</p>}
                                  </li>
                                ))}
                              </ol>
                        )}
                      </div>
                    })}
                  </div>}
                      </>}
              </Card>
            )}
          </div>
        )}
    </>
  )
}
