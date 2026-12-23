import { useEffect, useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Search, Trash2 } from 'lucide-react'
import {
  getAssessmentPaper, listAssessmentPaperDifficulties, listAssessmentPaperTemplates,
  listAssessmentPaperTopics, previewAssessmentPaper, saveAssessmentPaper,
  searchAssessmentPaperQuestions, validateAssessmentPaper,
  type AssessmentPaperBuildMode, type AssessmentPaperPoolRequest,
  type AssessmentPaperRequest, type AssessmentPaperSectionRequest, type AssessmentNavigationMode,
} from '@/lib/api/assessment-papers'
import { ApiError } from '@/lib/api/errors'
import { useListClasses } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useListSubjects } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState, ErrorState } from '@/components/ui/states'
import { Modal } from '@/components/ui/dialog'
import { useRun } from '@/features/shared/actions'
import { curriculumKeys, listPublishedCurriculumSchemes } from '@/features/academics/curriculum/curriculum-api'

const QUESTION_TYPES = [
  'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'TRUE_FALSE', 'SHORT_ANSWER', 'ESSAY',
  'FILL_IN_THE_BLANK', 'MATCHING', 'ORDERING', 'NUMERICAL',
] as const

const emptyPaper = (): AssessmentPaperRequest => ({
  buildMode: 'MANUAL',
  durationMinutes: 60,
  maxAttempts: 1,
  navigationMode: 'FREE',
  totalMarks: 100,
  sections: [],
})

function modeFor(sections: AssessmentPaperSectionRequest[]): AssessmentPaperBuildMode {
  const strategies = sections.flatMap((section) => section.pools.map((pool) => pool.selectionStrategy))
  const hasFixed = strategies.includes('FIXED')
  const hasBlueprint = strategies.includes('BLUEPRINT')
  return hasFixed && hasBlueprint ? 'HYBRID' : hasBlueprint ? 'BLUEPRINT' : 'MANUAL'
}

function fromResponse(paper: Awaited<ReturnType<typeof getAssessmentPaper>>): AssessmentPaperRequest {
  return {
    buildMode: paper.buildMode,
    templateId: paper.templateId ?? null,
    instructions: paper.instructions ?? '',
    durationMinutes: paper.durationMinutes,
    maxAttempts: paper.maxAttempts ?? 1,
    navigationMode: paper.navigationMode ?? 'FREE',
    totalMarks: paper.totalMarks,
    sections: paper.sections.map((section) => ({
      subjectId: section.subjectId,
      classId: section.classId ?? null,
      title: section.title,
      instructions: section.instructions ?? '',
      timeGuidanceMinutes: section.timeGuidanceMinutes ?? null,
      sectionOrder: section.sectionOrder,
      requiredAnswerCount: section.requiredAnswerCount ?? null,
      pools: section.pools.map((pool) => ({
        label: pool.label,
        poolOrder: pool.poolOrder,
        selectionStrategy: pool.selectionStrategy,
        selectionCount: pool.selectionCount,
        blueprint: pool.blueprint ?? null,
        questionVersionIds: pool.fixedQuestions.map((question) => question.versionId),
        shuffleQuestions: pool.shuffleQuestions,
        shuffleOptions: pool.shuffleOptions,
      })),
    })),
  }
}

function promptLabel(prompt?: { blocks?: Array<{ text?: string; latex?: string }> }) {
  return (prompt?.blocks ?? []).map((block) => block.text ?? block.latex ?? '').filter(Boolean).join(' ').slice(0, 180)
}

export function AssessmentPaperBuilder({ assessmentId, versionId, canEdit, academicSessionId, termId }: {
  assessmentId: string
  versionId: string
  canEdit: boolean
  academicSessionId: string
  termId: string
}) {
  const run = useRun()
  const queryClient = useQueryClient()
  const [draft, setDraft] = useState(emptyPaper)
  const [picker, setPicker] = useState<{ sectionIndex: number; poolIndex: number } | null>(null)
  const [validation, setValidation] = useState<Awaited<ReturnType<typeof validateAssessmentPaper>> | null>(null)
  const [preview, setPreview] = useState<Awaited<ReturnType<typeof previewAssessmentPaper>> | null>(null)
  const paperKey = ['assessment-paper', assessmentId, versionId]
  const paper = useQuery({
    queryKey: paperKey,
    queryFn: () => getAssessmentPaper(assessmentId, versionId),
    retry: false,
  })
  const subjects = useListSubjects({ includeArchived: false }, { query: { staleTime: 60_000 } })
  const classes = useListClasses(undefined, { query: { staleTime: 60_000 } })
  const topics = useQuery({ queryKey: ['assessment-paper-topics'], queryFn: listAssessmentPaperTopics, staleTime: 60_000 })
  const difficulties = useQuery({ queryKey: ['assessment-paper-difficulties'], queryFn: listAssessmentPaperDifficulties, staleTime: 60_000 })
  const templates = useQuery({ queryKey: ['assessment-paper-templates'], queryFn: listAssessmentPaperTemplates, staleTime: 60_000 })
  const missingPaper = paper.error instanceof ApiError && paper.error.status === 404

  useEffect(() => {
    if (paper.data) setDraft(fromResponse(paper.data))
    else if (missingPaper) setDraft(emptyPaper())
    setValidation(null)
    setPreview(null)
  }, [paper.data, missingPaper, versionId])

  const save = useMutation({
    mutationFn: () => saveAssessmentPaper(assessmentId, versionId, draft),
    onSuccess: async (saved) => {
      setDraft(fromResponse(saved))
      await queryClient.invalidateQueries({ queryKey: paperKey })
    },
  })
  const validate = useMutation({
    mutationFn: () => validateAssessmentPaper(assessmentId, versionId, draft),
    onSuccess: setValidation,
  })
  const previewPaper = useMutation({
    mutationFn: () => previewAssessmentPaper(assessmentId, versionId, draft),
    onSuccess: setPreview,
  })

  const updateSection = (sectionIndex: number, patch: Partial<AssessmentPaperSectionRequest>) => {
    setDraft((current) => ({ ...current, sections: current.sections.map((section, index) => index === sectionIndex ? { ...section, ...patch } : section) }))
  }
  const updatePool = (sectionIndex: number, poolIndex: number, patch: Partial<AssessmentPaperPoolRequest>) => {
    setDraft((current) => {
      const sections = current.sections.map((section, index) => index === sectionIndex
        ? { ...section, pools: section.pools.map((pool, index) => index === poolIndex ? { ...pool, ...patch } : pool) }
        : section)
      return { ...current, sections, buildMode: modeFor(sections) }
    })
  }
  const addSection = () => {
    const subjectId = subjects.data?.find((subject) => subject.id)?.id
    if (!subjectId) return
    setDraft((current) => ({
      ...current,
      sections: [...current.sections, {
        subjectId,
        title: `Section ${current.sections.length + 1}`,
        sectionOrder: current.sections.length + 1,
        pools: [],
      }],
    }))
  }
  const addPool = (sectionIndex: number) => {
    const section = draft.sections[sectionIndex]
    const pool: AssessmentPaperPoolRequest = {
      label: `Pool ${section.pools.length + 1}`,
      poolOrder: section.pools.length + 1,
      selectionStrategy: 'FIXED',
      selectionCount: 1,
      questionVersionIds: [],
      shuffleQuestions: false,
      shuffleOptions: false,
    }
    updateSection(sectionIndex, { pools: [...section.pools, pool] })
  }
  const deleteSection = (sectionIndex: number) => {
    setDraft((current) => {
      const sections = current.sections.filter((_, index) => index !== sectionIndex)
        .map((section, index) => ({ ...section, sectionOrder: index + 1 }))
      return { ...current, sections, buildMode: modeFor(sections) }
    })
  }
  const submit = async (mutation: typeof save | typeof validate | typeof previewPaper, success: string) => {
    await run(async () => { await mutation.mutateAsync() }, success)
  }

  if (paper.isPending) return <Card className="mt-5 p-4"><Skeleton className="h-32" /></Card>
  if (paper.isError && !missingPaper) return <div className="mt-5"><ErrorState error={paper.error} onRetry={() => paper.refetch()} /></div>
  if (!canEdit && missingPaper) return null

  return (
    <Card className="mt-5 space-y-4 p-4">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="font-semibold text-ink">Examination paper</h2>
          <p className="mt-1 text-sm text-ink-2">Configure sections and fixed or blueprint question pools. Published versions remain immutable.</p>
        </div>
        <Badge tone="neutral">{draft.buildMode}</Badge>
      </div>

      <div className="grid gap-4 sm:grid-cols-2">
        <Field id="paper-duration" label="Duration (minutes)" required>
          {(a) => <Input {...a} type="number" min={1} max={1440} disabled={!canEdit}
            value={draft.durationMinutes} onChange={(event) => setDraft((current) => ({ ...current, durationMinutes: Number(event.target.value) }))} />}
        </Field>
        <Field id="paper-max-attempts" label="Maximum attempts" required
          hint="Defaults to one. Additional attempts require an authorized staff reset.">
          {(a) => <Input {...a} type="number" min={1} step={1} disabled={!canEdit}
            value={draft.maxAttempts} onChange={(event) => setDraft((current) => ({ ...current, maxAttempts: Number(event.target.value) }))} />}
        </Field>
        <Field id="paper-total-marks" label="Total marks" required>
          {(a) => <Input {...a} type="number" min={0.01} step="0.01" disabled={!canEdit}
            value={draft.totalMarks} onChange={(event) => setDraft((current) => ({ ...current, totalMarks: Number(event.target.value) }))} />}
        </Field>
        <Field id="paper-navigation-mode" label="Question navigation" required
          hint="Free navigation preserves the existing default. Sequential mode prevents returning to earlier questions.">
          {(a) => <Select {...a} disabled={!canEdit} value={draft.navigationMode}
            onChange={(event) => setDraft((current) => ({
              ...current, navigationMode: event.target.value as AssessmentNavigationMode,
            }))}>
            <option value="FREE">Free navigation</option>
            <option value="SEQUENTIAL">Sequential only</option>
          </Select>}
        </Field>
      </div>
      <Field id="paper-instructions" label="Candidate instructions">
        {(a) => <Textarea {...a} rows={3} maxLength={4000} disabled={!canEdit}
          value={draft.instructions ?? ''} onChange={(event) => setDraft((current) => ({ ...current, instructions: event.target.value }))} />}
      </Field>
      <Field id="paper-template" label="Paper template" hint="Applying a template replaces the current draft configuration.">
        {(a) => <Select {...a} disabled={!canEdit || templates.isPending} value={draft.templateId ?? ''}
          onChange={(event) => {
            const selected = templates.data?.find((template) => template.id === event.target.value)
            if (!selected) {
              setDraft((current) => ({ ...current, templateId: null }))
              return
            }
            setDraft({ ...selected.template, maxAttempts: selected.template.maxAttempts ?? 1, templateId: selected.id })
          }}>
          <option value="">No template</option>
          {(templates.data ?? []).map((template) => <option key={template.id} value={template.id}>{template.name}{template.defaultTemplate ? ' · default' : ''}</option>)}
        </Select>}
      </Field>
      {subjects.isError && <ErrorState error={subjects.error} onRetry={() => subjects.refetch()} />}
      {classes.isError && <ErrorState error={classes.error} onRetry={() => classes.refetch()} />}
      {topics.isError && <ErrorState error={topics.error} onRetry={() => topics.refetch()} />}
      {difficulties.isError && <ErrorState error={difficulties.error} onRetry={() => difficulties.refetch()} />}
      {templates.isError && <ErrorState error={templates.error} onRetry={() => templates.refetch()} />}

      {draft.sections.length === 0 && <EmptyState title="No paper sections" description="Add a section, choose its subject and configure at least one question pool." />}
      <div className="space-y-4">
        {draft.sections.map((section, sectionIndex) => (
          <section key={`${section.sectionOrder}-${section.subjectId}`} className="rounded-xl border border-line p-4">
            <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
              <h3 className="font-semibold text-ink">Section {section.sectionOrder}</h3>
              {canEdit && <Button variant="ghost" size="sm" onClick={() => deleteSection(sectionIndex)} aria-label={`Remove section ${section.sectionOrder}`}><Trash2 className="h-4 w-4" aria-hidden />Remove</Button>}
            </div>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field id={`paper-section-subject-${sectionIndex}`} label="Subject" required>
                {(a) => <Select {...a} disabled={!canEdit} value={section.subjectId}
                  onChange={(event) => {
                    updateSection(sectionIndex, {
                      subjectId: event.target.value,
                      pools: section.pools.map((pool) => ({
                        ...pool,
                        blueprint: pool.blueprint ? {
                          ...pool.blueprint,
                          curriculumRevisionId: null,
                          curriculumWeekId: null,
                          curriculumItemId: null,
                        } : null,
                      })),
                    })
                  }}>
                  {(subjects.data ?? []).filter((subject) => subject.id).map((subject) => <option key={subject.id} value={subject.id}>{subject.name ?? 'Subject'}</option>)}
                </Select>}
              </Field>
              <Field id={`paper-section-class-${sectionIndex}`} label="Class" hint="Optional. Leave unset for all classes in the subject.">
                {(a) => <Select {...a} disabled={!canEdit} value={section.classId ?? ''}
                  onChange={(event) => updateSection(sectionIndex, {
                    classId: event.target.value || null,
                    pools: section.pools.map((pool) => ({
                      ...pool,
                      blueprint: pool.blueprint ? {
                        ...pool.blueprint,
                        curriculumRevisionId: null,
                        curriculumWeekId: null,
                        curriculumItemId: null,
                      } : null,
                    })),
                  })}>
                  <option value="">All classes</option>
                  {(classes.data ?? []).filter((value) => value.id).map((value) => <option key={value.id} value={value.id}>{value.name ?? 'Class'}</option>)}
                </Select>}
              </Field>
              <Field id={`paper-section-title-${sectionIndex}`} label="Section title" required>
                {(a) => <Input {...a} maxLength={160} disabled={!canEdit} value={section.title}
                  onChange={(event) => updateSection(sectionIndex, { title: event.target.value })} />}
              </Field>
              <Field id={`paper-section-time-${sectionIndex}`} label="Time guidance (minutes)" hint="Optional.">
                {(a) => <Input {...a} type="number" min={1} disabled={!canEdit} value={section.timeGuidanceMinutes ?? ''}
                  onChange={(event) => updateSection(sectionIndex, { timeGuidanceMinutes: event.target.value ? Number(event.target.value) : null })} />}
              </Field>
            </div>
            <div className="mt-4">
              <Field id={`paper-section-instructions-${sectionIndex}`} label="Section instructions">
                {(a) => <Textarea {...a} rows={2} maxLength={2000} disabled={!canEdit} value={section.instructions ?? ''}
                  onChange={(event) => updateSection(sectionIndex, { instructions: event.target.value })} />}
              </Field>
            </div>
            <div className="mt-4 space-y-3">
              {section.pools.map((pool, poolIndex) => (
                <PaperPoolEditor key={`${pool.poolOrder}-${poolIndex}`} pool={pool} sectionIndex={sectionIndex}
                  poolIndex={poolIndex} subjectId={section.subjectId} sectionClassId={section.classId ?? null}
                  academicSessionId={academicSessionId} termId={termId}
                  classes={classes.data ?? []}
                  topics={topics.data ?? []} difficulties={difficulties.data ?? []} canEdit={canEdit}
                  onChange={(patch) => updatePool(sectionIndex, poolIndex, patch)}
                  onRemove={() => updateSection(sectionIndex, { pools: section.pools.filter((_, index) => index !== poolIndex) })}
                  onPickQuestions={() => setPicker({ sectionIndex, poolIndex })} />
              ))}
              {canEdit && <Button variant="secondary" size="sm" onClick={() => addPool(sectionIndex)}><Plus className="h-4 w-4" aria-hidden />Add question pool</Button>}
            </div>
          </section>
        ))}
      </div>

      {canEdit && <Button variant="secondary" onClick={addSection} disabled={!subjects.data?.some((subject) => subject.id)}>
        <Plus className="h-4 w-4" aria-hidden />Add section
      </Button>}

      {(paper.isError && missingPaper) && <p className="text-sm text-ink-2">This draft has no saved paper configuration yet.</p>}
      {canEdit && <div className="flex flex-wrap gap-2 border-t border-line pt-4">
        <Button variant="secondary" loading={validate.isPending} onClick={() => submit(validate, 'Paper validation finished.')}>Validate paper</Button>
        <Button variant="secondary" loading={previewPaper.isPending} onClick={() => submit(previewPaper, 'Paper preview generated.')}>Preview paper</Button>
        <Button loading={save.isPending} onClick={() => submit(save, 'Paper configuration saved.')}>Save paper</Button>
      </div>}
      {validation && <div className="space-y-2 rounded-lg border border-line bg-surface-2 p-3">
        <p className="text-sm font-medium text-ink">{validation.valid ? 'Paper is valid' : 'Paper needs changes'} · calculated {validation.calculatedTotalMarks} marks</p>
        {[...validation.errors, ...validation.warnings].map((issue, index) => <p key={`${issue.code}-${index}`} className={`text-sm ${index < validation.errors.length ? 'text-danger' : 'text-ink-2'}`}>{issue.message}</p>)}
      </div>}
      {preview && <div className="rounded-lg border border-line p-3">
        <p className="text-sm font-medium text-ink">Preview · {preview.sections.length} sections · {preview.totalMarks} marks</p>
        <ul className="mt-2 space-y-1 text-sm text-ink-2">
          {preview.sections.map((section) => <li key={section.id}>{section.title}: {section.pools.reduce((count, pool) => count + pool.fixedQuestions.length, 0)} questions resolved</li>)}
        </ul>
      </div>}

      <QuestionPicker open={!!picker} onOpenChange={(open) => !open && setPicker(null)}
        subjectId={picker ? draft.sections[picker.sectionIndex]?.subjectId ?? '' : ''}
        selectedIds={picker ? draft.sections[picker.sectionIndex]?.pools[picker.poolIndex]?.questionVersionIds ?? [] : []}
        onChange={(ids) => {
          if (!picker) return
          const pool = draft.sections[picker.sectionIndex]?.pools[picker.poolIndex]
          if (!pool) return
          updatePool(picker.sectionIndex, picker.poolIndex, {
            questionVersionIds: ids,
            selectionCount: ids.length || 1,
          })
        }} />
    </Card>
  )
}

function PaperPoolEditor({ pool, sectionIndex, poolIndex, subjectId, sectionClassId, academicSessionId, termId, classes, topics, difficulties, canEdit, onChange, onRemove, onPickQuestions }: {
  pool: AssessmentPaperPoolRequest
  sectionIndex: number
  poolIndex: number
  subjectId: string
  sectionClassId: string | null
  academicSessionId: string
  termId: string
  classes: Array<{ id?: string; name?: string }>
  topics: Array<{ id: string; name: string; subjectId?: string | null; archived?: boolean }>
  difficulties: Array<{ id?: string | null; label: string }>
  canEdit: boolean
  onChange: (patch: Partial<AssessmentPaperPoolRequest>) => void
  onRemove: () => void
  onPickQuestions: () => void
}) {
  const blueprint = pool.blueprint ?? {}
  const curriculumClassId = blueprint.classId || sectionClassId
  const curriculumFilters = {
    sessionId: academicSessionId || undefined,
    termId: termId || undefined,
    classId: curriculumClassId ?? undefined,
    subjectId,
  }
  const curriculum = useQuery({
    queryKey: curriculumKeys.publishedSchemes(curriculumFilters),
    queryFn: () => listPublishedCurriculumSchemes(curriculumFilters),
    enabled: pool.selectionStrategy === 'BLUEPRINT'
      && !!academicSessionId && !!termId && !!curriculumClassId && !!subjectId,
    retry: false,
  })
  const curriculumScheme = curriculum.data?.find((scheme) =>
    scheme.revisionId === blueprint.curriculumRevisionId && scheme.status === 'PUBLISHED')
  const curriculumWeek = curriculumScheme?.weeks.find((week) => week.id === blueprint.curriculumWeekId)
  const curriculumItems = curriculumWeek?.topics.flatMap((topic) => [
    { id: topic.id ?? '', title: topic.title },
    ...topic.subtopics.map((subtopic) => ({ id: subtopic.id ?? '', title: `— ${subtopic.title}` })),
  ]).filter((item) => item.id) ?? []
  return (
    <div className="space-y-3 rounded-lg border border-line bg-surface-2 p-3">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <h4 className="text-sm font-semibold text-ink">Pool {pool.poolOrder}</h4>
        {canEdit && <Button variant="ghost" size="sm" onClick={onRemove} aria-label={`Remove pool ${pool.poolOrder}`}><Trash2 className="h-4 w-4" aria-hidden />Remove</Button>}
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field id={`paper-pool-label-${sectionIndex}-${poolIndex}`} label="Pool label" required>
          {(a) => <Input {...a} maxLength={160} disabled={!canEdit} value={pool.label} onChange={(event) => onChange({ label: event.target.value })} />}
        </Field>
        <Field id={`paper-pool-strategy-${sectionIndex}-${poolIndex}`} label="Selection strategy">
          {(a) => <Select {...a} disabled={!canEdit} value={pool.selectionStrategy}
            onChange={(event) => onChange({
              selectionStrategy: event.target.value as AssessmentPaperPoolRequest['selectionStrategy'],
              blueprint: event.target.value === 'BLUEPRINT' ? blueprint : null,
              questionVersionIds: event.target.value === 'FIXED' ? pool.questionVersionIds ?? [] : [],
            })}>
            <option value="FIXED">Fixed questions</option>
            <option value="BLUEPRINT">Question blueprint</option>
          </Select>}
        </Field>
        <Field id={`paper-pool-count-${sectionIndex}-${poolIndex}`} label="Questions to select" required>
          {(a) => <Input {...a} type="number" min={1} max={100} disabled={!canEdit || pool.selectionStrategy === 'FIXED'} value={pool.selectionCount}
            onChange={(event) => onChange({ selectionCount: Number(event.target.value) })} />}
        </Field>
        <div className="flex flex-wrap gap-4 pt-6">
          <label className="flex items-center gap-2 text-sm text-ink-2"><input type="checkbox" checked={pool.shuffleQuestions} disabled={!canEdit}
            onChange={(event) => onChange({ shuffleQuestions: event.target.checked })} />Shuffle questions</label>
          <label className="flex items-center gap-2 text-sm text-ink-2"><input type="checkbox" checked={pool.shuffleOptions} disabled={!canEdit}
            onChange={(event) => onChange({ shuffleOptions: event.target.checked })} />Shuffle options</label>
        </div>
      </div>

      {pool.selectionStrategy === 'FIXED' ? (
        <div className="flex flex-wrap items-center gap-3">
          <p className="text-sm text-ink-2">{pool.questionVersionIds?.length ?? 0} fixed question version(s) selected.</p>
          {canEdit && <Button variant="secondary" size="sm" onClick={onPickQuestions}><Search className="h-4 w-4" aria-hidden />Choose questions</Button>}
        </div>
      ) : (
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id={`paper-blueprint-class-${sectionIndex}-${poolIndex}`} label="Blueprint class" hint="Optional.">
            {(a) => <Select {...a} disabled={!canEdit} value={blueprint.classId ?? ''}
              onChange={(event) => onChange({ blueprint: {
                ...blueprint,
                classId: event.target.value || null,
                curriculumRevisionId: null,
                curriculumWeekId: null,
                curriculumItemId: null,
              } })}>
              <option value="">Any class</option>
              {classes.filter((value) => value.id).map((value) => <option key={value.id} value={value.id}>{value.name ?? 'Class'}</option>)}
            </Select>}
          </Field>
          <Field id={`paper-blueprint-type-${sectionIndex}-${poolIndex}`} label="Question type" hint="Optional.">
            {(a) => <Select {...a} disabled={!canEdit} value={blueprint.questionType ?? ''}
              onChange={(event) => onChange({ blueprint: { ...blueprint, questionType: event.target.value || null } })}>
              <option value="">Any type</option>
              {QUESTION_TYPES.map((type) => <option key={type} value={type}>{type.replaceAll('_', ' ')}</option>)}
            </Select>}
          </Field>
          <div className="sm:col-span-2 rounded-lg border border-line p-3">
            <p className="mb-1 text-sm font-medium text-ink">Scheme of Work filters <span className="font-normal text-ink-3">(optional)</span></p>
            <p className="mb-3 text-xs text-ink-3">Only published revisions for the selected blueprint class and subject are available. Legacy topic filters remain supported.</p>
            {!curriculumClassId
              ? <p className="text-sm text-ink-3">Choose a class for this section or blueprint to browse published schemes.</p>
              : curriculum.isError
                ? <p role="status" className="text-sm text-ink-3">Published scheme filters are unavailable for this account.</p>
                : <div className="grid gap-3 sm:grid-cols-3">
                  <Field id={`paper-blueprint-curriculum-revision-${sectionIndex}-${poolIndex}`} label="Published revision">
                    {(a) => <Select {...a} disabled={!canEdit} value={blueprint.curriculumRevisionId ?? ''}
                      onChange={(event) => onChange({ blueprint: {
                        ...blueprint,
                        curriculumRevisionId: event.target.value || null,
                        curriculumWeekId: null,
                        curriculumItemId: null,
                      } })}>
                      <option value="">No scheme filter</option>
                      {(curriculum.data ?? []).filter((scheme) => scheme.status === 'PUBLISHED')
                        .map((scheme) => <option key={scheme.revisionId} value={scheme.revisionId}>
                          Revision {scheme.revisionNumber} · term {scheme.termId.slice(0, 8)}
                        </option>)}
                    </Select>}
                  </Field>
                  <Field id={`paper-blueprint-curriculum-week-${sectionIndex}-${poolIndex}`} label="Week">
                    {(a) => <Select {...a} disabled={!canEdit || !curriculumScheme} value={blueprint.curriculumWeekId ?? ''}
                      onChange={(event) => onChange({ blueprint: {
                        ...blueprint,
                        curriculumWeekId: event.target.value || null,
                        curriculumItemId: null,
                      } })}>
                      <option value="">Any week</option>
                      {(curriculumScheme?.weeks ?? []).map((week) => <option key={week.id} value={week.id}>{week.label}</option>)}
                    </Select>}
                  </Field>
                  <Field id={`paper-blueprint-curriculum-item-${sectionIndex}-${poolIndex}`} label="Topic or subtopic">
                    {(a) => <Select {...a} disabled={!canEdit || !curriculumWeek} value={blueprint.curriculumItemId ?? ''}
                      onChange={(event) => onChange({ blueprint: { ...blueprint, curriculumItemId: event.target.value || null } })}>
                      <option value="">Any item</option>
                      {curriculumItems.map((item) => <option key={item.id} value={item.id}>{item.title}</option>)}
                    </Select>}
                  </Field>
                </div>}
          </div>
          <Field id={`paper-blueprint-difficulty-${sectionIndex}-${poolIndex}`} label="Difficulty" hint="Optional.">
            {(a) => <Select {...a} disabled={!canEdit} value={blueprint.difficulty ?? ''}
              onChange={(event) => onChange({ blueprint: { ...blueprint, difficulty: event.target.value || null } })}>
              <option value="">Any difficulty</option>
              {difficulties.map((difficulty) => <option key={difficulty.id ?? difficulty.label} value={difficulty.label}>{difficulty.label}</option>)}
            </Select>}
          </Field>
          <div className="grid grid-cols-2 gap-3">
            <Field id={`paper-blueprint-min-${sectionIndex}-${poolIndex}`} label="Minimum marks">
              {(a) => <Input {...a} type="number" min={0.01} step="0.01" disabled={!canEdit} value={blueprint.minimumMarks ?? ''}
                onChange={(event) => onChange({ blueprint: { ...blueprint, minimumMarks: event.target.value ? Number(event.target.value) : null } })} />}
            </Field>
            <Field id={`paper-blueprint-max-${sectionIndex}-${poolIndex}`} label="Maximum marks">
              {(a) => <Input {...a} type="number" min={0.01} step="0.01" disabled={!canEdit} value={blueprint.maximumMarks ?? ''}
                onChange={(event) => onChange({ blueprint: { ...blueprint, maximumMarks: event.target.value ? Number(event.target.value) : null } })} />}
            </Field>
          </div>
          <div className="sm:col-span-2">
            <p className="mb-1 text-xs font-medium text-ink-2">Legacy Question Bank topic filters</p>
            <p className="mb-2 text-xs text-ink-3">
              Retained for questions and blueprints using historical standalone topics. Use Scheme of Work filters for current curriculum.
            </p>
            <div className="flex flex-wrap gap-3">
              {topics.filter((topic) => !topic.subjectId || topic.subjectId === subjectId).map((topic) => {
                const selected = blueprint.topicIds?.includes(topic.id) ?? false
                return <label key={topic.id} className="flex items-center gap-2 text-sm text-ink-2">
                  <input type="checkbox" checked={selected}
                    disabled={!canEdit || (topic.archived === true && !selected)}
                    onChange={(event) => onChange({ blueprint: {
                      ...blueprint,
                      topicIds: event.target.checked
                        ? [...(blueprint.topicIds ?? []), topic.id]
                        : (blueprint.topicIds ?? []).filter((id) => id !== topic.id),
                    } })} />
                  {topic.name}{topic.archived ? ' (archived legacy)' : ' (legacy)'}
                </label>
              })}
              {topics.length === 0 && <p className="text-sm text-ink-3">No legacy Question Bank topics are available.</p>}
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

function QuestionPicker({ open, onOpenChange, subjectId, selectedIds, onChange }: {
  open: boolean
  onOpenChange: (open: boolean) => void
  subjectId: string
  selectedIds: string[]
  onChange: (ids: string[]) => void
}) {
  const [search, setSearch] = useState('')
  const questions = useQuery({
    queryKey: ['assessment-paper-question-picker', subjectId, search],
    queryFn: () => searchAssessmentPaperQuestions(subjectId, search),
    enabled: open && !!subjectId,
  })
  const approvedQuestions = useMemo(
    () => (questions.data?.content ?? []).filter((question) => question.versionStatus === 'APPROVED' && question.versionId),
    [questions.data],
  )
  return (
    <Modal open={open} onOpenChange={onOpenChange} title="Choose approved questions"
      description="Only approved question versions for this section subject can be added to a fixed pool."
      footer={<Button variant="secondary" onClick={() => onOpenChange(false)}>Done</Button>}>
      <Field id="paper-question-search" label="Search questions">
        {(a) => <Input {...a} value={search} maxLength={120} onChange={(event) => setSearch(event.target.value)} placeholder="Search prompt or tags" />}
      </Field>
      {questions.isError ? <ErrorState error={questions.error} onRetry={() => questions.refetch()} />
        : questions.isPending ? <Skeleton className="h-28" />
        : approvedQuestions.length === 0 ? <EmptyState title="No approved questions found" description="Create or approve questions for this subject before building the paper." />
        : <ul className="mt-3 max-h-80 divide-y divide-line overflow-y-auto rounded-lg border border-line">
          {approvedQuestions.map((question) => {
            const checked = selectedIds.includes(question.versionId)
            return <li key={question.versionId} className="flex items-start gap-3 p-3">
              <input type="checkbox" checked={checked} onChange={(event) => onChange(
                event.target.checked ? [...selectedIds, question.versionId] : selectedIds.filter((id) => id !== question.versionId),
              )} aria-label={`Select ${promptLabel(question.prompt) || question.questionType}`} />
              <div className="min-w-0">
                <p className="text-sm font-medium text-ink">{promptLabel(question.prompt) || question.questionType}</p>
                <p className="mt-1 text-xs text-ink-3">{question.questionType.replaceAll('_', ' ')} · {question.maxMarks} marks{question.difficulty ? ` · ${question.difficulty}` : ''}</p>
              </div>
            </li>
          })}
        </ul>}
    </Modal>
  )
}
