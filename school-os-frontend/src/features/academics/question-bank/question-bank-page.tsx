import { useEffect, useMemo, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Plus, Upload } from 'lucide-react'
import { Link, useParams } from '@tanstack/react-router'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useListSubjects, useListClasses } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { Badge, Card, Field, Input, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { Modal } from '@/components/ui/dialog'
import {
  QUESTION_TYPES,
  archiveQuestionBankQuestion,
  approveQuestionBankQuestion,
  confirmQuestionBankImport,
  createQuestionBankDifficulty,
  createQuestionBankQuestion,
  createQuestionBankRevision,
  downloadQuestionBankImportTemplate,
  getQuestionBankQuestion,
  getQuestionBankReviewQueue,
  getQuestionBankVersions,
  listQuestionBankDifficulties,
  listQuestionBankTopics,
  previewQuestionBankImport,
  rejectQuestionBankQuestion,
  restoreQuestionBankQuestion,
  searchQuestionBankQuestions,
  submitQuestionBankQuestion,
  uploadQuestionBankMedia,
  type ImportDecision,
  type ImportPreview,
  type QuestionBankQuestion,
  type QuestionMediaReference,
  type QuestionUpsertRequest,
  type QuestionType,
} from './question-bank-api'
import { questionPromptPreview, questionStatusTone, questionTypeLabel } from './question-bank-model'
import { curriculumKeys, listPublishedCurriculumSchemes } from '@/features/academics/curriculum/curriculum-api'
import { useListSessions, useListTerms } from '@/lib/api/generated/endpoints/academic-controller/academic-controller'

const PAGE_SIZE = 20

type Tab = 'browse' | 'review' | 'import' | 'classification'

function uuid() {
  return globalThis.crypto?.randomUUID?.()
    ?? '00000000-0000-4000-8000-' + Math.random().toString(16).slice(2).padStart(12, '0').slice(0, 12)
}

function promptText(prompt: unknown): string {
  if (!prompt || typeof prompt !== 'object') return ''
  const value = prompt as { blocks?: Array<Record<string, unknown>> }
  return (value.blocks ?? [])
    .map((block) => block.text ?? block.latex ?? '')
    .filter((value): value is string => typeof value === 'string')
    .join('\n')
}

function prompt(text: string): unknown {
  return {
    format: 'assessment-richtext-v1',
    blocks: [{ type: 'paragraph', text }],
  }
}

function initialDraft(type: QuestionType = 'SINGLE_CHOICE'): QuestionUpsertRequest {
  const optionA = uuid()
  const optionB = uuid()
  return {
    questionType: type,
    subjectId: '',
    classId: null,
    maxMarks: 1,
    difficulty: null,
    prompt: prompt(''),
    options: type === 'SINGLE_CHOICE' || type === 'MULTIPLE_CHOICE'
      ? [{ id: optionA, text: 'Option A' }, { id: optionB, text: 'Option B' }]
      : type === 'MATCHING'
        ? { leftItems: [{ id: uuid(), text: 'Left item' }], rightItems: [{ id: uuid(), text: 'Right item' }] }
        : type === 'ORDERING'
          ? { items: [{ id: uuid(), text: 'Item 1' }, { id: uuid(), text: 'Item 2' }] }
          : [],
    answerKey: type === 'TRUE_FALSE'
      ? { value: true }
      : type === 'SINGLE_CHOICE' || type === 'MULTIPLE_CHOICE'
        ? type === 'SINGLE_CHOICE' ? { correctOptionId: optionA } : { correctOptionIds: [optionA] }
        : type === 'ESSAY'
          ? {}
          : type === 'SHORT_ANSWER'
            ? { acceptedAnswers: [''] }
            : type === 'NUMERICAL'
              ? { value: 0, tolerance: 0 }
              : type === 'FILL_IN_THE_BLANK'
                ? { blanks: [{ id: uuid(), acceptedAnswers: [''] }] }
                : type === 'MATCHING'
                  ? { pairs: [] }
                  : type === 'ORDERING'
                    ? { correctOrder: [] }
                    : {},
    markingRules: type === 'ESSAY'
      ? { rubric: [{ name: 'Answer quality', description: '', maxMarks: 1 }] }
      : {},
    tags: [],
    topicIds: [],
    media: [],
    shareScope: 'PRIVATE',
    branchId: null,
    publishShared: false,
    curriculumContext: null,
  }
}

export function QuestionBankPage() {
  const { schoolSlug } = useParams({ strict: false }) as { schoolSlug: string }
  const { has } = usePermissions()
  const queryClient = useQueryClient()
  const [tab, setTab] = useState<Tab>('browse')
  const [search, setSearch] = useState('')
  const [type, setType] = useState<QuestionType | ''>('')
  const [difficulty, setDifficulty] = useState('')
  const [subjectId, setSubjectId] = useState('')
  const [classId, setClassId] = useState('')
  const [topicId, setTopicId] = useState('')
  const [filterSessionId, setFilterSessionId] = useState('')
  const [filterTermId, setFilterTermId] = useState('')
  const [filterRevisionId, setFilterRevisionId] = useState('')
  const [filterWeekId, setFilterWeekId] = useState('')
  const [filterItemId, setFilterItemId] = useState('')
  const [page, setPage] = useState(0)

  const canView = has('QUESTION_BANK_VIEW')
  const canCreate = has('QUESTION_BANK_CREATE')
  const canUpdate = has('QUESTION_BANK_UPDATE')
  const canShare = has('QUESTION_BANK_SHARE')
  const canReview = has('QUESTION_BANK_REVIEW')
  const canApprove = has('QUESTION_BANK_APPROVE')
  const canReject = has('QUESTION_BANK_REJECT')
  const canArchive = has('QUESTION_BANK_ARCHIVE')
  const canRestore = has('QUESTION_BANK_RESTORE')
  const canImport = has('QUESTION_BANK_IMPORT')
  const canManageDifficulties = has('QUESTION_BANK_DIFFICULTY_MANAGE')

  const [detail, setDetail] = useState<QuestionBankQuestion | null>(null)
  const [versions, setVersions] = useState<QuestionBankQuestion[]>([])
  const [editorOpen, setEditorOpen] = useState(false)
  const [draft, setDraft] = useState<QuestionUpsertRequest>(initialDraft())
  const [curriculumRevisionId, setCurriculumRevisionId] = useState('')
  const [curriculumWeekId, setCurriculumWeekId] = useState('')
  const [curriculumItemId, setCurriculumItemId] = useState('')
  const [curriculumSessionId, setCurriculumSessionId] = useState('')
  const [curriculumTermId, setCurriculumTermId] = useState('')
  const [editingQuestion, setEditingQuestion] = useState<QuestionBankQuestion | null>(null)
  const [editorError, setEditorError] = useState('')

  const [rejectTarget, setRejectTarget] = useState<QuestionBankQuestion | null>(null)
  const [rejectReason, setRejectReason] = useState('')

  const [importFile, setImportFile] = useState<File | null>(null)
  const [importPreview, setImportPreview] = useState<ImportPreview | null>(null)
  const [importDecisions, setImportDecisions] = useState<Record<number, ImportDecision['decision']>>({})
  const [importError, setImportError] = useState('')

  const [difficultyName, setDifficultyName] = useState('')

  const subjects = useListSubjects(undefined, { query: { enabled: canView } })
  const classes = useListClasses(undefined, { query: { enabled: canView } })
  const curriculumSessions = useListSessions({ includeArchived: false }, {
    query: { enabled: editorOpen || (tab === 'browse' && canView) },
  })
  const activeCurriculumSessionId = editorOpen ? curriculumSessionId : filterSessionId
  const curriculumTerms = useListTerms(activeCurriculumSessionId, { includeArchived: false }, {
    query: { enabled: (editorOpen || (tab === 'browse' && canView)) && !!activeCurriculumSessionId },
  })
  const topics = useQuery({
    queryKey: ['question-bank-topics'],
    queryFn: () => listQuestionBankTopics(),
    enabled: canView,
  })
  const legacyTopicsForSubject = (topics.data ?? []).filter((item) =>
    !item.subjectId || !subjectId || item.subjectId === subjectId)
  const difficulties = useQuery({
    queryKey: ['question-bank-difficulties'],
    queryFn: listQuestionBankDifficulties,
    enabled: canView,
  })
  const curriculum = useQuery({
    queryKey: curriculumKeys.publishedSchemes({
      sessionId: curriculumSessionId || undefined,
      termId: curriculumTermId || undefined,
      classId: draft.classId ?? undefined,
      subjectId: draft.subjectId || undefined,
    }),
    queryFn: () => listPublishedCurriculumSchemes({
      sessionId: curriculumSessionId || undefined,
      termId: curriculumTermId || undefined,
      classId: draft.classId ?? undefined,
      subjectId: draft.subjectId || undefined,
    }),
    enabled: editorOpen && !!draft.classId && !!draft.subjectId && !!curriculumSessionId && !!curriculumTermId,
    retry: false,
  })
  const curriculumScheme = curriculum.data?.find((scheme) =>
    scheme.revisionId === curriculumRevisionId && scheme.status === 'PUBLISHED')
  const curriculumWeek = curriculumScheme?.weeks.find((week) => week.id === curriculumWeekId)
  const curriculumTopic = curriculumWeek?.topics.find((topic) =>
    topic.id === curriculumItemId || topic.subtopics.some((subtopic) => subtopic.id === curriculumItemId))
  const curriculumSubtopic = curriculumTopic?.subtopics.find((subtopic) => subtopic.id === curriculumItemId)
  const browseCurriculum = useQuery({
    queryKey: curriculumKeys.publishedSchemes({
      sessionId: filterSessionId || undefined,
      termId: filterTermId || undefined,
      classId: classId || undefined,
      subjectId: subjectId || undefined,
    }),
    queryFn: () => listPublishedCurriculumSchemes({
      sessionId: filterSessionId || undefined,
      termId: filterTermId || undefined,
      classId: classId || undefined,
      subjectId: subjectId || undefined,
    }),
    enabled: tab === 'browse' && canView && !!filterSessionId && !!filterTermId,
    retry: false,
  })
  const browseScheme = browseCurriculum.data?.find((scheme) => scheme.revisionId === filterRevisionId)
  const browseWeek = browseScheme?.weeks.find((week) => week.id === filterWeekId)
  const browseTopic = browseWeek?.topics.find((topic) =>
    topic.id === filterItemId || topic.subtopics.some((subtopic) => subtopic.id === filterItemId))
  const browseSubtopic = browseTopic?.subtopics.find((subtopic) => subtopic.id === filterItemId)

  const questionsQuery = useQuery({
    queryKey: ['question-bank', 'questions', search, type, difficulty, subjectId, classId, topicId,
      filterSessionId, filterTermId, filterRevisionId, filterWeekId, filterItemId, page],
    queryFn: () => searchQuestionBankQuestions({
      q: search.trim() || undefined,
      type: type || undefined,
      difficulty: difficulty.trim() || undefined,
      subjectId: subjectId || undefined,
      classId: classId || undefined,
      topicId: topicId || undefined,
      academicSessionId: filterSessionId || undefined,
      termId: filterTermId || undefined,
      curriculumRevisionId: filterRevisionId || undefined,
      curriculumWeekId: filterWeekId || undefined,
      curriculumItemId: filterItemId || undefined,
      page,
      size: PAGE_SIZE,
    }),
    enabled: canView,
  })
  const reviewQuery = useQuery({
    queryKey: ['question-bank-review', page],
    queryFn: () => getQuestionBankReviewQueue(page, PAGE_SIZE),
    enabled: canView && canReview,
  })

  const refreshQuestions = async () => {
    await queryClient.invalidateQueries({ queryKey: ['question-bank'] })
  }

  const createMutation = useMutation({
    mutationFn: (data: QuestionUpsertRequest) => createQuestionBankQuestion(data),
    onSuccess: async () => {
      setEditorOpen(false)
      await refreshQuestions()
    },
  })
  const revisionMutation = useMutation({
    mutationFn: ({ questionId, data }: { questionId: string; data: QuestionUpsertRequest }) =>
      createQuestionBankRevision(questionId, data),
    onSuccess: async () => {
      setEditorOpen(false)
      await refreshQuestions()
    },
  })
  const submitMutation = useMutation({
    mutationFn: ({ questionId, versionId }: { questionId: string; versionId: string }) =>
      submitQuestionBankQuestion(questionId, versionId),
    onSuccess: async () => {
      await refreshQuestions()
      await queryClient.invalidateQueries({ queryKey: ['question-bank-review'] })
    },
  })
  const approveMutation = useMutation({
    mutationFn: ({ questionId, versionId }: { questionId: string; versionId: string }) =>
      approveQuestionBankQuestion(questionId, versionId),
    onSuccess: async () => {
      await refreshQuestions()
      await queryClient.invalidateQueries({ queryKey: ['question-bank-review'] })
    },
  })
  const rejectMutation = useMutation({
    mutationFn: ({ questionId, versionId, reason }: { questionId: string; versionId: string; reason: string }) =>
      rejectQuestionBankQuestion(questionId, versionId, reason),
    onSuccess: async () => {
      setRejectTarget(null)
      setRejectReason('')
      await refreshQuestions()
      await queryClient.invalidateQueries({ queryKey: ['question-bank-review'] })
    },
  })
  const archiveMutation = useMutation({
    mutationFn: (questionId: string) => archiveQuestionBankQuestion(questionId),
    onSuccess: async () => {
      setDetail(null)
      await refreshQuestions()
    },
  })
  const restoreMutation = useMutation({
    mutationFn: (questionId: string) => restoreQuestionBankQuestion(questionId),
    onSuccess: async () => {
      setDetail(null)
      await refreshQuestions()
    },
  })

  const createDifficultyMutation = useMutation({
    mutationFn: () => createQuestionBankDifficulty(difficultyName.trim()),
    onSuccess: async () => {
      setDifficultyName('')
      await difficulties.refetch()
    },
  })
  const previewImportMutation = useMutation({
    mutationFn: (file: File) => previewQuestionBankImport(file),
    onSuccess: (preview) => {
      setImportPreview(preview)
      setImportError('')
      const next: Record<number, ImportDecision['decision']> = {}
      for (const row of preview.rows) {
        if (!row.valid) continue
        const duplicates = row.possibleDuplicates ?? row.duplicates ?? []
        next[row.rowNumber] = duplicates.length > 0 ? 'CREATE_SEPARATE' : 'CREATE'
      }
      setImportDecisions(next)
    },
    onError: (error) => setImportError(error instanceof Error ? error.message : 'Import preview failed.'),
  })
  const confirmImportMutation = useMutation({
    mutationFn: () => {
      if (!importPreview) throw new Error('Preview an import first.')
      const decisions: ImportDecision[] = importPreview.rows
        .filter((row) => row.valid)
        .map((row) => ({ rowNumber: row.rowNumber, decision: importDecisions[row.rowNumber] ?? 'CREATE' }))
      return confirmQuestionBankImport(importPreview.batchId, decisions)
    },
    onSuccess: async () => {
      await refreshQuestions()
    },
  })

  const openEditor = async (question?: QuestionBankQuestion) => {
    setEditorError('')
    if (!question) {
      setEditingQuestion(null)
      setDraft(initialDraft())
      setCurriculumRevisionId('')
      setCurriculumWeekId('')
      setCurriculumItemId('')
      setCurriculumSessionId('')
      setCurriculumTermId('')
      setEditorOpen(true)
      return
    }
    try {
      const full = await getQuestionBankQuestion(question.id)
      setEditingQuestion(full)
      setDraft({
        questionType: full.questionType,
        subjectId: full.subjectId ?? '',
        classId: full.classId ?? null,
        maxMarks: typeof full.maxMarks === 'number' ? full.maxMarks : Number(full.maxMarks),
        difficulty: full.difficulty,
        prompt: full.prompt,
        options: full.options,
        answerKey: full.answerKey,
        markingRules: full.markingRules ?? {},
        tags: full.tags ?? [],
        topicIds: full.topicIds ?? [],
        media: full.media ?? [],
        shareScope: full.shareScope ?? 'PRIVATE',
        branchId: full.branchId ?? null,
        publishShared: false,
        curriculumContext: full.curriculumSchemeRevisionId && full.curriculumWeekId && full.curriculumItemId
          ? {
            revisionId: full.curriculumSchemeRevisionId,
            weekId: full.curriculumWeekId,
            itemId: full.curriculumItemId,
          }
          : null,
      })
      setCurriculumRevisionId(full.curriculumSchemeRevisionId ?? '')
      setCurriculumWeekId(full.curriculumWeekId ?? '')
      setCurriculumItemId(full.curriculumItemId ?? '')
      setCurriculumSessionId(full.academicSessionId ?? '')
      setCurriculumTermId(full.termId ?? '')
      setEditorOpen(true)
    } catch (error) {
      setEditorError(error instanceof Error ? error.message : 'Question details could not be loaded.')
      setEditorOpen(true)
    }
  }

  const openDetail = async (question: QuestionBankQuestion) => {
    try {
      const full = await getQuestionBankQuestion(question.id)
      const history = await getQuestionBankVersions(question.id)
      setDetail(full)
      setVersions(history)
    } catch (error) {
      setEditorError(error instanceof Error ? error.message : 'Question details could not be loaded.')
    }
  }

  const saveDraft = () => {
    if (!draft.subjectId) {
      setEditorError('Choose a subject.')
      return
    }
    if (!promptText(draft.prompt).trim()) {
      setEditorError('Enter question prompt text.')
      return
    }
    setEditorError('')
    if (editingQuestion) {
      revisionMutation.mutate({ questionId: editingQuestion.id, data: draft })
    } else {
      createMutation.mutate(draft)
    }
  }

  const setAnswerKey = (value: unknown) => setDraft((current) => ({ ...current, answerKey: value }))
  const setOptions = (value: unknown) => setDraft((current) => ({ ...current, options: value }))
  const setMarkingRules = (value: unknown) => setDraft((current) => ({ ...current, markingRules: value }))

  const subjectOptions = useMemo(
    () => (subjects.data ?? []).filter((subject) => subject.id).map((subject) => ({
      value: subject.id!,
      label: subject.name ?? subject.code ?? 'Subject',
    })),
    [subjects.data],
  )
  const classOptions = useMemo(
    () => (classes.data ?? []).filter((item) => item.id).map((item) => ({
      value: item.id!,
      label: item.name ?? 'Class',
    })),
    [classes.data],
  )

  const questions = questionsQuery.data?.content ?? []
  const reviewRows = reviewQuery.data?.content ?? []

  const columns: Column<QuestionBankQuestion>[] = [
    {
      header: 'Question',
      primary: true,
      cell: (question) => (
        <button className="text-left" onClick={() => void openDetail(question)}>
          <span className="block line-clamp-2 font-medium text-ink">
            {questionPromptPreview(question.prompt) || 'Rich-content question'}
          </span>
          <span className="mt-1 block text-xs text-ink-3">Version {question.versionNumber}</span>
        </button>
      ),
    },
    { header: 'Type', cell: (question) => questionTypeLabel(question.questionType) },
    { header: 'Marks', cell: (question) => String(question.maxMarks) },
    { header: 'Difficulty', cell: (question) => question.difficulty || 'Not set' },
    {
      header: 'Status',
      cell: (question) => (
        <div className="flex flex-wrap gap-1">
          <Badge tone={questionStatusTone(question.versionStatus)}>
            {question.versionStatus.toLowerCase().replaceAll('_', ' ')}
          </Badge>
          {question.archived && <Badge tone="neutral">Archived</Badge>}
          {question.shareScope && <Badge tone={question.shareScope === 'PRIVATE' ? 'neutral' : 'brand'}>
            {question.shareScope.toLowerCase()}
          </Badge>}
        </div>
      ),
    },
  ]

  const reviewColumns: Column<QuestionBankQuestion>[] = [
    {
      header: 'Submission',
      primary: true,
      cell: (question) => (
        <div>
          <p className="font-medium text-ink">{questionPromptPreview(question.prompt) || 'Question'}</p>
          <p className="mt-1 text-xs text-ink-3">Version {question.versionNumber} · submitted for review</p>
        </div>
      ),
    },
    { header: 'Type', cell: (question) => questionTypeLabel(question.questionType) },
    { header: 'Marks', cell: (question) => String(question.maxMarks) },
  ]

  const renderEditorTypeFields = () => {
    const type = draft.questionType
    if (type === 'SINGLE_CHOICE' || type === 'MULTIPLE_CHOICE') {
      const options = Array.isArray(draft.options) ? draft.options as Array<{ id: string; text: string }> : []
      const answer = draft.answerKey as Record<string, unknown> | undefined
      return (
        <div className="space-y-3">
          <p className="text-sm font-medium text-ink">Answer options</p>
          {options.map((option, index) => (
            <div key={option.id} className="grid gap-2 sm:grid-cols-[2rem_1fr_auto]">
              {type === 'SINGLE_CHOICE'
                ? <input type="radio" aria-label={`Correct option ${index + 1}`}
                    checked={(answer?.correctOptionId as string) === option.id}
                    onChange={() => setAnswerKey({ correctOptionId: option.id })} />
                : <input type="checkbox" aria-label={`Correct option ${index + 1}`}
                    checked={Array.isArray(answer?.correctOptionIds) && (answer.correctOptionIds as string[]).includes(option.id)}
                    onChange={(event) => {
                      const selected = Array.isArray(answer?.correctOptionIds) ? answer.correctOptionIds as string[] : []
                      setAnswerKey({
                        correctOptionIds: event.target.checked
                          ? [...selected, option.id]
                          : selected.filter((id) => id !== option.id),
                      })
                    }} />}
              <Input value={option.text}
                onChange={(event) => setOptions(options.map((item) => item.id === option.id
                  ? { ...item, text: event.target.value } : item))} />
              <Button variant="secondary" size="sm" disabled={options.length <= 2}
                onClick={() => setOptions(options.filter((item) => item.id !== option.id))}>Remove</Button>
            </div>
          ))}
          <Button variant="secondary" size="sm" disabled={options.length >= 20}
            onClick={() => setOptions([...options, { id: uuid(), text: `Option ${options.length + 1}` }])}>
            <Plus className="h-4 w-4" aria-hidden />Add option
          </Button>
        </div>
      )
    }
    if (type === 'TRUE_FALSE') {
      const answer = draft.answerKey as { value?: boolean } | undefined
      return (
        <Field id="question-true-false" label="Correct answer">
          {(attributes) => (
            <Select {...attributes} value={answer?.value ? 'true' : 'false'}
              onChange={(event) => setAnswerKey({ value: event.target.value === 'true' })}>
              <option value="true">True</option>
              <option value="false">False</option>
            </Select>
          )}
        </Field>
      )
    }
    if (type === 'SHORT_ANSWER') {
      const answer = draft.answerKey as { acceptedAnswers?: string[]; caseSensitive?: boolean; manualReview?: boolean } | undefined
      return (
        <div className="space-y-3">
          <Field id="question-accepted-answers" label="Accepted answers" hint="Separate answers with a new line.">
            {(attributes) => <Textarea {...attributes} rows={4}
              value={(answer?.acceptedAnswers ?? []).join('\n')}
              onChange={(event) => setAnswerKey({
                ...answer,
                acceptedAnswers: event.target.value.split('\n').filter((value) => value.trim()),
              })} />}
          </Field>
          <label className="flex items-center gap-2 text-sm text-ink">
            <input type="checkbox" checked={!!answer?.caseSensitive}
              onChange={(event) => setAnswerKey({ ...answer, caseSensitive: event.target.checked })} />
            Case-sensitive
          </label>
          <label className="flex items-center gap-2 text-sm text-ink">
            <input type="checkbox" checked={!!answer?.manualReview}
              onChange={(event) => setAnswerKey({ ...answer, manualReview: event.target.checked })} />
            Require teacher review
          </label>
        </div>
      )
    }
    if (type === 'ESSAY') {
      const rules = draft.markingRules as { rubric?: Array<{ name: string; description?: string; maxMarks: number }> } | undefined
      const rubric = rules?.rubric ?? []
      return (
        <div className="space-y-3">
          <p className="text-sm font-medium text-ink">Essay rubric</p>
          {rubric.map((criterion, index) => (
            <div key={index} className="grid gap-2 sm:grid-cols-[1fr_2fr_7rem]">
              <Input value={criterion.name} placeholder="Criterion"
                onChange={(event) => setMarkingRules({
                  rubric: rubric.map((item, itemIndex) => itemIndex === index
                    ? { ...item, name: event.target.value } : item),
                })} />
              <Input value={criterion.description ?? ''} placeholder="Marking guide"
                onChange={(event) => setMarkingRules({
                  rubric: rubric.map((item, itemIndex) => itemIndex === index
                    ? { ...item, description: event.target.value } : item),
                })} />
              <Input type="number" min={0.01} step={0.01} value={criterion.maxMarks}
                onChange={(event) => setMarkingRules({
                  rubric: rubric.map((item, itemIndex) => itemIndex === index
                    ? { ...item, maxMarks: Number(event.target.value) } : item),
                })} />
            </div>
          ))}
          <Button variant="secondary" size="sm"
            onClick={() => setMarkingRules({
              rubric: [...rubric, { name: 'Criterion', description: '', maxMarks: 1 }],
            })}>
            <Plus className="h-4 w-4" aria-hidden />Add criterion
          </Button>
        </div>
      )
    }
    if (type === 'FILL_IN_THE_BLANK') {
      const answer = draft.answerKey as { blanks?: Array<{ id: string; acceptedAnswers: string[] }> } | undefined
      const blanks = answer?.blanks ?? []
      return (
        <div className="space-y-3">
          <p className="text-sm text-ink-2">
            Use <code>{'{{blank-id}}'}</code> markers in the prompt. Each marker must match a blank ID below.
          </p>
          {blanks.map((blank, index) => (
            <div key={blank.id} className="grid gap-2 sm:grid-cols-[1fr_2fr]">
              <Input value={blank.id} readOnly />
              <Input value={(blank.acceptedAnswers ?? []).join(', ')}
                onChange={(event) => setAnswerKey({
                  blanks: blanks.map((item, itemIndex) => itemIndex === index
                    ? { ...item, acceptedAnswers: event.target.value.split(',').map((value) => value.trim()).filter(Boolean) }
                    : item),
                })} />
            </div>
          ))}
          <Button variant="secondary" size="sm" onClick={() => {
            const id = uuid()
            setAnswerKey({ blanks: [...blanks, { id, acceptedAnswers: [''] }] })
          }}>
            <Plus className="h-4 w-4" aria-hidden />Add blank
          </Button>
        </div>
      )
    }
    if (type === 'MATCHING') {
      const options = draft.options as {
        leftItems?: Array<{ id: string; text: string }>
        rightItems?: Array<{ id: string; text: string }>
      } | undefined
      const left = options?.leftItems ?? []
      const right = options?.rightItems ?? []
      const answer = draft.answerKey as { pairs?: Array<{ leftId: string; rightId: string }> } | undefined
      const pairs = answer?.pairs ?? []
      return (
        <div className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <div>
              <p className="mb-2 text-sm font-medium text-ink">Left items</p>
              {left.map((item) => (
                <Input key={item.id} className="mb-2" value={item.text}
                  onChange={(event) => setOptions({
                    leftItems: left.map((value) => value.id === item.id ? { ...value, text: event.target.value } : value),
                    rightItems: right,
                  })} />
              ))}
            </div>
            <div>
              <p className="mb-2 text-sm font-medium text-ink">Right items</p>
              {right.map((item) => (
                <Input key={item.id} className="mb-2" value={item.text}
                  onChange={(event) => setOptions({
                    leftItems: left,
                    rightItems: right.map((value) => value.id === item.id ? { ...value, text: event.target.value } : value),
                  })} />
              ))}
            </div>
          </div>
          <p className="text-sm font-medium text-ink">Correct pairs</p>
          {left.map((item) => (
            <Field key={item.id} id={`matching-${item.id}`} label={item.text}>
              {(attributes) => (
                <Select {...attributes}
                  value={pairs.find((pair) => pair.leftId === item.id)?.rightId ?? ''}
                  onChange={(event) => setAnswerKey({
                    pairs: left.map((leftItem) => leftItem.id === item.id
                      ? { leftId: leftItem.id, rightId: event.target.value }
                      : pairs.find((pair) => pair.leftId === leftItem.id))
                      .filter((pair): pair is { leftId: string; rightId: string } =>
                        !!pair && !!pair.rightId),
                  })}>
                  <option value="">Choose a match</option>
                  {right.map((rightItem) => (
                    <option key={rightItem.id} value={rightItem.id}>{rightItem.text}</option>
                  ))}
                </Select>
              )}
            </Field>
          ))}
        </div>
      )
    }
    if (type === 'ORDERING') {
      const options = draft.options as { items?: Array<{ id: string; text: string }> } | undefined
      const items = options?.items ?? []
      const answer = draft.answerKey as { correctOrder?: string[] } | undefined
      const correctOrder = answer?.correctOrder?.length
        ? answer.correctOrder
        : items.map((item) => item.id)
      return (
        <div className="space-y-3">
          {items.map((item, index) => (
            <div key={item.id} className="grid gap-2 sm:grid-cols-[1fr_8rem]">
              <Input value={item.text}
                onChange={(event) => setOptions({
                  items: items.map((value) => value.id === item.id
                    ? { ...value, text: event.target.value } : value),
                })} />
              <Field id={`order-position-${item.id}`} label={`Position ${index + 1}`}>
                {(attributes) => (
                  <Select {...attributes}
                    value={correctOrder[index] ?? item.id}
                    onChange={(event) => {
                      const next = [...correctOrder]
                      next[index] = event.target.value
                      setAnswerKey({ correctOrder: next })
                    }}>
                    {items.map((value) => <option key={value.id} value={value.id}>{value.text}</option>)}
                  </Select>
                )}
              </Field>
            </div>
          ))}
        </div>
      )
    }
    if (type === 'NUMERICAL') {
      const answer = draft.answerKey as {
        value?: number
        tolerance?: number
        unit?: string
        manualReview?: boolean
      } | undefined
      return (
        <div className="grid gap-3 sm:grid-cols-3">
          <Field id="question-numerical-value" label="Correct value">
            {(attributes) => <Input {...attributes} type="number" step="any"
              value={answer?.value ?? 0}
              onChange={(event) => setAnswerKey({ ...answer, value: Number(event.target.value) })} />}
          </Field>
          <Field id="question-numerical-tolerance" label="Tolerance">
            {(attributes) => <Input {...attributes} type="number" min={0} step="any"
              value={answer?.tolerance ?? 0}
              onChange={(event) => setAnswerKey({ ...answer, tolerance: Number(event.target.value) })} />}
          </Field>
          <Field id="question-numerical-unit" label="Unit">
            {(attributes) => <Input {...attributes} value={answer?.unit ?? ''}
              onChange={(event) => setAnswerKey({ ...answer, unit: event.target.value })} />}
          </Field>
        </div>
      )
    }
    return null
  }

  const isSharedEdit = !!editingQuestion
    && editingQuestion.shareScope !== 'PRIVATE'
    && editingQuestion.versionStatus === 'APPROVED'

  return (
    <>
      <PageHeader
        title="Question bank"
        description="Create and govern reusable, versioned assessment questions."
        actions={canCreate ? (
          <Button onClick={() => void openEditor()}>
            <Plus className="h-4 w-4" aria-hidden />New question
          </Button>
        ) : undefined}
      />

      <div className="mb-5 flex flex-wrap gap-2">
        {(['browse', 'review', 'import', 'classification'] as Tab[]).map((item) => (
          <Button key={item} size="sm" variant={tab === item ? 'primary' : 'secondary'}
            onClick={() => setTab(item)}>
            {item === 'browse' ? 'Browse'
              : item === 'review' ? 'Review queue'
                : item === 'import' ? 'Import'
                  : 'Legacy topics & difficulties'}
          </Button>
        ))}
      </div>

      {tab === 'browse' && (
        <>
          <Card className="mb-5 p-4">
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              <Field id="question-bank-search" label="Search questions">
                {(attributes) => <Input {...attributes} value={search}
                  placeholder="Search question text"
                  onChange={(event) => { setSearch(event.target.value); setPage(0) }} />}
              </Field>
              <Field id="question-bank-type" label="Question type">
                {(attributes) => (
                  <Select {...attributes} value={type}
                    onChange={(event) => { setType(QUESTION_TYPES.find((item) => item === event.target.value) ?? ''); setPage(0) }}>
                    <option value="">All types</option>
                    {QUESTION_TYPES.map((item) => <option key={item} value={item}>{questionTypeLabel(item)}</option>)}
                  </Select>
                )}
              </Field>
              <Field id="question-bank-difficulty" label="Difficulty">
                {(attributes) => <Input {...attributes} value={difficulty}
                  placeholder="Easy, Medium, Hard or custom"
                  onChange={(event) => { setDifficulty(event.target.value); setPage(0) }} />}
              </Field>
              <Field id="question-bank-subject" label="Subject">
                {(attributes) => (
                  <Select {...attributes} value={subjectId}
                    onChange={(event) => {
                      setSubjectId(event.target.value)
                      setFilterSessionId('')
                      setFilterTermId('')
                      setFilterRevisionId('')
                      setFilterWeekId('')
                      setFilterItemId('')
                      setPage(0)
                    }}>
                    <option value="">All subjects</option>
                    {subjectOptions.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
                  </Select>
                )}
              </Field>
              <Field id="question-bank-class" label="Class">
                {(attributes) => (
                  <Select {...attributes} value={classId}
                    onChange={(event) => {
                      setClassId(event.target.value)
                      setFilterSessionId('')
                      setFilterTermId('')
                      setFilterRevisionId('')
                      setFilterWeekId('')
                      setFilterItemId('')
                      setPage(0)
                    }}>
                    <option value="">All classes</option>
                    {classOptions.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
                  </Select>
                )}
              </Field>
              <Field id="question-bank-topic" label="Legacy topic">
                {(attributes) => (
                  <Select {...attributes} value={topicId}
                    onChange={(event) => { setTopicId(event.target.value); setPage(0) }}>
                    <option value="">All legacy topics</option>
                    {legacyTopicsForSubject.map((item) => <option key={item.id} value={item.id}>
                      {item.name}{item.archived ? ' (archived)' : ''}
                    </option>)}
                  </Select>
                )}
              </Field>
            </div>
            <div className="mt-4 border-t border-line pt-4">
              <p className="mb-3 text-sm font-medium text-ink">Scheme of Work filters <span className="font-normal text-ink-3">(optional)</span></p>
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
                <Field id="question-bank-curriculum-session" label="Academic session">
                  {(attributes) => <Select {...attributes} value={filterSessionId} onChange={(event) => {
                    setFilterSessionId(event.target.value)
                    setFilterTermId('')
                    setFilterRevisionId('')
                    setFilterWeekId('')
                    setFilterItemId('')
                    setPage(0)
                  }} placeholder="All sessions">
                    {(curriculumSessions.data ?? []).filter((item) => item.id)
                      .map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
                  </Select>}
                </Field>
                <Field id="question-bank-curriculum-term" label="Term">
                  {(attributes) => <Select {...attributes} value={filterTermId} disabled={!filterSessionId}
                    onChange={(event) => {
                      setFilterTermId(event.target.value)
                      setFilterRevisionId('')
                      setFilterWeekId('')
                      setFilterItemId('')
                      setPage(0)
                    }} placeholder="All terms">
                    {(curriculumTerms.data ?? []).filter((item) => item.id)
                      .map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
                  </Select>}
                </Field>
                <Field id="question-bank-curriculum-revision" label="Published scheme">
                  {(attributes) => <Select {...attributes} value={filterRevisionId}
                    disabled={!filterSessionId || !filterTermId}
                    onChange={(event) => {
                      setFilterRevisionId(event.target.value)
                      setFilterWeekId('')
                      setFilterItemId('')
                      setPage(0)
                    }} placeholder="All revisions">
                    {(browseCurriculum.data ?? []).filter((scheme) => scheme.status === 'PUBLISHED')
                      .map((scheme) => <option key={scheme.revisionId} value={scheme.revisionId}>
                        Rev. {scheme.revisionNumber} · {scheme.classId.slice(0, 8)}
                      </option>)}
                  </Select>}
                </Field>
                <Field id="question-bank-curriculum-week" label="Week">
                  {(attributes) => <Select {...attributes} value={filterWeekId} disabled={!browseScheme}
                    onChange={(event) => { setFilterWeekId(event.target.value); setFilterItemId(''); setPage(0) }}
                    placeholder="All weeks">
                    {(browseScheme?.weeks ?? []).map((week) => <option key={week.id} value={week.id}>{week.label}</option>)}
                  </Select>}
                </Field>
                <Field id="question-bank-curriculum-topic" label="Scheme of Work topic">
                  {(attributes) => <Select {...attributes}
                    value={browseSubtopic ? browseTopic?.id ?? '' : filterItemId}
                    disabled={!browseWeek}
                    onChange={(event) => { setFilterItemId(event.target.value); setPage(0) }}
                    placeholder="All topics">
                    {(browseWeek?.topics ?? []).filter((item) => item.id)
                      .map((item) => <option key={item.id} value={item.id}>{item.title}</option>)}
                  </Select>}
                </Field>
                <Field id="question-bank-curriculum-subtopic" label="Scheme of Work subtopic">
                  {(attributes) => <Select {...attributes} value={browseSubtopic?.id ?? ''}
                    disabled={!browseTopic}
                    onChange={(event) => {
                      setFilterItemId(event.target.value || browseTopic?.id || '')
                      setPage(0)
                    }} placeholder="All subtopics">
                    {(browseTopic?.subtopics ?? []).filter((item) => item.id)
                      .map((item) => <option key={item.id} value={item.id}>{item.title}</option>)}
                  </Select>}
                </Field>
              </div>
              {browseCurriculum.isError && <p role="status" className="mt-2 text-sm text-ink-3">Published curriculum filters are unavailable for this account.</p>}
            </div>
          </Card>

          {!canView ? (
            <EmptyState title="Question Bank access required"
              description="The QUESTION_BANK_VIEW permission is required." />
          ) : questionsQuery.isError ? (
            <ErrorState error={questionsQuery.error} onRetry={() => questionsQuery.refetch()} />
          ) : !questionsQuery.isPending && questions.length === 0 ? (
            <EmptyState title="No questions found"
              description="Change the filters or create a private question." />
          ) : (
            <DataTable columns={columns} rows={questions}
              rowKey={(question) => question.id}
              loading={questionsQuery.isPending} />
          )}
          <Pagination page={page} meta={questionsQuery.data?.page}
            size={PAGE_SIZE} onPage={setPage} />
        </>
      )}

      {tab === 'review' && (
        <Card className="p-4">
          <h2 className="mb-3 font-semibold text-ink">Pending shared-bank submissions</h2>
          {!canReview ? (
            <EmptyState title="Review permission required"
              description="The QUESTION_BANK_REVIEW permission is required." />
          ) : reviewQuery.isError ? (
            <ErrorState error={reviewQuery.error} onRetry={() => reviewQuery.refetch()} />
          ) : reviewRows.length === 0 ? (
            <EmptyState title="No pending submissions"
              description="No question versions are waiting for review." />
          ) : (
            <div className="divide-y divide-line">
              {reviewRows.map((question) => (
                <div key={question.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
                  <div>
                    <p className="font-medium text-ink">{questionPromptPreview(question.prompt) || 'Question'}</p>
                    <p className="text-sm text-ink-2">{questionTypeLabel(question.questionType)} · {question.maxMarks} marks · Version {question.versionNumber}</p>
                  </div>
                  <div className="flex gap-2">
                    {canApprove && <Button size="sm"
                      loading={approveMutation.isPending}
                      onClick={() => approveMutation.mutate({ questionId: question.id, versionId: question.versionId! })}>
                      Approve
                    </Button>}
                    {canReject && <Button size="sm" variant="danger"
                      onClick={() => setRejectTarget(question)}>Reject</Button>}
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>
      )}

      {tab === 'import' && (
        <Card className="p-4">
          <h2 className="font-semibold text-ink">Import questions</h2>
          <p className="mb-4 mt-1 text-sm text-ink-2">
            Preview CSV or XLSX content before confirmation. Invalid rows are never imported.
          </p>
          <div className="mb-4 flex flex-wrap gap-2">
            <Button variant="secondary" size="sm"
              onClick={() => void downloadQuestionBankImportTemplate('csv')}>Download CSV template</Button>
            <Button variant="secondary" size="sm"
              onClick={() => void downloadQuestionBankImportTemplate('xlsx')}>Download XLSX template</Button>
          </div>
          {!canImport ? (
            <EmptyState title="Import permission required"
              description="The QUESTION_BANK_IMPORT permission is required." />
          ) : (
            <div className="space-y-4">
              <Field id="question-import-file" label="CSV or XLSX file" required>
                {(attributes) => <Input {...attributes} type="file" accept=".csv,.xlsx"
                  onChange={(event) => setImportFile(event.target.files?.[0] ?? null)} />}
              </Field>
              <Button loading={previewImportMutation.isPending}
                disabled={!importFile}
                onClick={() => importFile && previewImportMutation.mutate(importFile)}>
                <Upload className="h-4 w-4" aria-hidden />Preview import
              </Button>
              {importError && <p role="alert" className="text-sm text-danger">{importError}</p>}
              {importPreview && (
                <div className="space-y-3">
                  <p className="text-sm text-ink-2">
                    {importPreview.validRows} valid · {importPreview.invalidRows} invalid
                  </p>
                  {importPreview.rows.map((row) => (
                    <Card key={row.rowNumber} className="p-3">
                      <div className="flex flex-wrap items-start justify-between gap-3">
                        <div>
                          <p className="font-medium text-ink">Row {row.rowNumber} · {row.questionType ?? 'Invalid'}</p>
                          {row.promptText && <p className="text-sm text-ink-2">{row.promptText}</p>}
                          {row.errors.map((error) => <p key={error} className="text-sm text-danger">{error}</p>)}
                          {(row.possibleDuplicates ?? row.duplicates ?? []).map((duplicate) => (
                            <p key={duplicate.questionId} className="text-sm text-warn">
                              Possible duplicate: {duplicate.promptText} ({Math.round(duplicate.similarity * 100)}%)
                            </p>
                          ))}
                        </div>
                        {row.valid && (
                          <Select value={importDecisions[row.rowNumber] ?? 'CREATE'}
                            onChange={(event) => setImportDecisions((current) => ({
                              ...current,
                              [row.rowNumber]: event.target.value as ImportDecision['decision'],
                            }))}>
                            <option value="CREATE">Create</option>
                            <option value="CREATE_SEPARATE">Create separate</option>
                            <option value="SKIP">Skip</option>
                          </Select>
                        )}
                      </div>
                    </Card>
                  ))}
                  <Button loading={confirmImportMutation.isPending}
                    disabled={confirmImportMutation.isSuccess}
                    onClick={() => confirmImportMutation.mutate()}>
                    Confirm valid rows
                  </Button>
                  {confirmImportMutation.isSuccess && (
                    <p role="status" className="text-sm text-ok">
                      Import confirmed. Created {confirmImportMutation.data.createdCount}; skipped {confirmImportMutation.data.skippedCount}.
                    </p>
                  )}
                  {confirmImportMutation.isError && (
                    <p role="alert" className="text-sm text-danger">{confirmImportMutation.error.message}</p>
                  )}
                </div>
              )}
            </div>
          )}
        </Card>
      )}

      {tab === 'classification' && (
        <div className="grid gap-4 lg:grid-cols-2">
          <Card className="p-4">
            <h2 className="mb-2 font-semibold text-ink">Legacy Question Bank topics</h2>
            <p className="text-sm text-ink-2">
              Existing standalone topics are read-only and retained for historical question compatibility.
              Create and organise current curriculum topics in Scheme of Work.
            </p>
            <Link to={`/${schoolSlug}/academics/scheme-of-work` as never}
              className="mt-3 inline-flex text-sm font-medium text-brand hover:underline">
              Open Scheme of Work
            </Link>
            <div className="mt-4 divide-y divide-line">
              {(topics.data ?? []).map((item) => (
                <div key={item.id} className="flex items-center justify-between py-2 text-sm">
                  <span className="text-ink">{item.name}</span>
                  <span className="flex gap-2">
                    <Badge tone="neutral">legacy</Badge>
                    {item.archived && <Badge tone="neutral">archived</Badge>}
                  </span>
                </div>
              ))}
              {topics.isSuccess && topics.data.length === 0 && (
                <p className="py-3 text-sm text-ink-3">No legacy topics are available in this scope.</p>
              )}
            </div>
          </Card>
          <Card className="p-4">
            <h2 className="mb-3 font-semibold text-ink">Difficulty labels</h2>
            {canManageDifficulties ? (
              <div className="space-y-3">
                <Field id="question-difficulty-name" label="Custom difficulty label">
                  {(attributes) => <Input {...attributes} value={difficultyName}
                    onChange={(event) => setDifficultyName(event.target.value)} />}
                </Field>
                <Button loading={createDifficultyMutation.isPending}
                  disabled={!difficultyName.trim()}
                  onClick={() => createDifficultyMutation.mutate()}>Create difficulty</Button>
              </div>
            ) : <p className="text-sm text-ink-2">Difficulty management permission is required.</p>}
            <div className="mt-4 flex flex-wrap gap-2">
              {(difficulties.data ?? []).map((item) => (
                <Badge key={item.id ?? item.label} tone={item.standard ? 'ok' : 'brand'}>{item.label}</Badge>
              ))}
            </div>
          </Card>
        </div>
      )}

      <Modal open={editorOpen} onOpenChange={(open) => !open && setEditorOpen(false)}
        title={editingQuestion ? 'Revise question' : 'Create question'}
        description={isSharedEdit
          ? 'This approved shared question is read-only. Saving creates a draft revision that must be approved; it does not replace the published master.'
          : 'Private questions are immediately usable by authorized owners. Sharing requires a separate approval workflow.'}
        size="lg"
        footer={<>
          <Button variant="secondary" onClick={() => setEditorOpen(false)}>Cancel</Button>
          <Button loading={createMutation.isPending || revisionMutation.isPending}
            onClick={saveDraft}>{editingQuestion ? 'Create revision' : 'Create question'}</Button>
        </>}>
        <div className="space-y-4">
          {editorError && <p role="alert" className="text-sm text-danger">{editorError}</p>}
          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="question-editor-type" label="Question type" required>
              {(attributes) => (
                <Select {...attributes} value={draft.questionType}
                  disabled={!!editingQuestion}
                  onChange={(event) => setDraft(initialDraft(event.target.value as QuestionType))}>
                  {QUESTION_TYPES.map((item) => <option key={item} value={item}>{questionTypeLabel(item)}</option>)}
                </Select>
              )}
            </Field>
            <Field id="question-editor-marks" label="Maximum marks" required>
              {(attributes) => <Input {...attributes} type="number" min={0.01} step={0.01}
                value={draft.maxMarks}
                onChange={(event) => setDraft((current) => ({ ...current, maxMarks: Number(event.target.value) }))} />}
            </Field>
            <Field id="question-editor-class" label="Class" hint="Optional. Leave unset for school-wide subject use.">
              {(attributes) => (
                <Select {...attributes} value={draft.classId ?? ''}
                  onChange={(event) => {
                    setDraft((current) => ({ ...current, classId: event.target.value || null, curriculumContext: null }))
                    setCurriculumRevisionId('')
                    setCurriculumWeekId('')
                    setCurriculumItemId('')
                    setCurriculumSessionId('')
                    setCurriculumTermId('')
                  }}>
                  <option value="">No class restriction</option>
                  {classOptions.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
                </Select>
              )}
            </Field>
            <Field id="question-editor-subject" label="Subject" required>
              {(attributes) => (
                <Select {...attributes} value={draft.subjectId}
                  onChange={(event) => {
                    setDraft((current) => ({ ...current, subjectId: event.target.value, curriculumContext: null }))
                    setCurriculumRevisionId('')
                    setCurriculumWeekId('')
                    setCurriculumItemId('')
                    setCurriculumSessionId('')
                    setCurriculumTermId('')
                  }}>
                  <option value="">Choose a subject</option>
                  {subjectOptions.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}
                </Select>
              )}
            </Field>
            <Field id="question-editor-difficulty" label="Difficulty">
              {(attributes) => (
                <Select {...attributes} value={draft.difficulty ?? ''}
                  onChange={(event) => setDraft((current) => ({ ...current, difficulty: event.target.value || null }))}>
                  <option value="">Not set</option>
                  {(difficulties.data ?? []).map((item) => <option key={item.id ?? item.label} value={item.label}>{item.label}</option>)}
                </Select>
              )}
            </Field>
            {editingQuestion && (draft.topicIds ?? []).length > 0 && (
              <Card className="p-3">
                <p className="text-sm font-medium text-ink">Legacy topic associations (read-only)</p>
                <p className="mt-1 text-xs text-ink-3">
                  These historical links are preserved. Select current topics using the Scheme of Work fields below.
                </p>
                <div className="mt-2 flex flex-wrap gap-2">
                  {(draft.topicIds ?? []).map((id) => {
                    const topic = topics.data?.find((item) => item.id === id)
                    return <Badge key={id} tone="neutral">
                      {topic?.name ?? 'Unavailable legacy topic'}{topic?.archived ? ' (archived)' : ''}
                    </Badge>
                  })}
                </div>
              </Card>
            )}
          </div>
          <Card className="space-y-3 p-3">
            <div>
              <p className="font-medium text-ink">Scheme of Work link <span className="font-normal text-ink-3">(optional)</span></p>
              <p className="mt-1 text-xs text-ink-3">
                Choose a class and subject above, then an academic session and term. Topics and subtopics come from the published Scheme of Work for that context; draft schemes are not selectable. Existing standalone topic associations stay read-only and are preserved.
              </p>
            </div>
            {!draft.classId || !draft.subjectId || !curriculumSessionId || !curriculumTermId
              ? <div className="grid gap-3 sm:grid-cols-2">
                <Field id="question-curriculum-session" label="Academic session">
                  {(attributes) => <Select {...attributes} value={curriculumSessionId} onChange={(event) => {
                    setCurriculumSessionId(event.target.value)
                    setCurriculumTermId('')
                    setCurriculumRevisionId('')
                    setCurriculumWeekId('')
                    setCurriculumItemId('')
                    setDraft((current) => ({ ...current, curriculumContext: null }))
                  }} placeholder="Choose session">
                    {(curriculumSessions.data ?? []).filter((item) => item.id)
                      .map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
                  </Select>}
                </Field>
                <Field id="question-curriculum-term" label="Term">
                  {(attributes) => <Select {...attributes} value={curriculumTermId} disabled={!curriculumSessionId}
                    onChange={(event) => {
                      setCurriculumTermId(event.target.value)
                      setCurriculumRevisionId('')
                      setCurriculumWeekId('')
                      setCurriculumItemId('')
                      setDraft((current) => ({ ...current, curriculumContext: null }))
                    }} placeholder="Choose term">
                    {(curriculumTerms.data ?? []).filter((item) => item.id)
                      .map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
                  </Select>}
                </Field>
                <p className="sm:col-span-2 text-sm text-ink-3">Choose a class, subject, academic session and term to browse published schemes.</p>
              </div>
              : curriculum.isError
                ? <p role="status" className="text-sm text-ink-3">Published scheme links are unavailable for this account; the question can still be saved without one.</p>
                : <div className="grid gap-3 sm:grid-cols-3">
                  <Field id="question-curriculum-session" label="Academic session">
                    {(attributes) => <Select {...attributes} value={curriculumSessionId} onChange={(event) => {
                      setCurriculumSessionId(event.target.value)
                      setCurriculumTermId('')
                      setCurriculumRevisionId('')
                      setCurriculumWeekId('')
                      setCurriculumItemId('')
                      setDraft((current) => ({ ...current, curriculumContext: null }))
                    }}>
                      {(curriculumSessions.data ?? []).filter((item) => item.id)
                        .map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
                    </Select>}
                  </Field>
                  <Field id="question-curriculum-term" label="Term">
                    {(attributes) => <Select {...attributes} value={curriculumTermId} onChange={(event) => {
                      setCurriculumTermId(event.target.value)
                      setCurriculumRevisionId('')
                      setCurriculumWeekId('')
                      setCurriculumItemId('')
                      setDraft((current) => ({ ...current, curriculumContext: null }))
                    }}>
                      {(curriculumTerms.data ?? []).filter((item) => item.id)
                        .map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
                    </Select>}
                  </Field>
                  <Field id="question-curriculum-revision" label="Published revision">
                    {(attributes) => <Select {...attributes} value={curriculumRevisionId} onChange={(event) => {
                      const revisionId = event.target.value
                      setCurriculumRevisionId(revisionId)
                      setCurriculumWeekId('')
                      setCurriculumItemId('')
                      setDraft((current) => ({ ...current, curriculumContext: null }))
                    }} placeholder="No scheme link">
                      {(curriculum.data ?? []).filter((scheme) => scheme.status === 'PUBLISHED')
                        .map((scheme) => <option key={scheme.revisionId} value={scheme.revisionId}>
                          Revision {scheme.revisionNumber} · term {scheme.termId.slice(0, 8)}
                        </option>)}
                    </Select>}
                  </Field>
                  <Field id="question-curriculum-week" label="Week">
                    {(attributes) => <Select {...attributes} value={curriculumWeekId} disabled={!curriculumScheme}
                      onChange={(event) => {
                        setCurriculumWeekId(event.target.value)
                        setCurriculumItemId('')
                        setDraft((current) => ({ ...current, curriculumContext: null }))
                      }} placeholder="Choose week">
                      {(curriculumScheme?.weeks ?? []).map((week) => <option key={week.id} value={week.id}>{week.label}</option>)}
                    </Select>}
                  </Field>
                  <Field id="question-curriculum-topic" label="Scheme of Work topic">
                    {(attributes) => <Select {...attributes}
                      value={curriculumSubtopic ? curriculumTopic?.id ?? '' : curriculumItemId}
                      disabled={!curriculumWeek}
                      onChange={(event) => {
                        const itemId = event.target.value
                        setCurriculumItemId(itemId)
                        setDraft((current) => ({
                          ...current,
                          curriculumContext: itemId && curriculumRevisionId && curriculumWeekId
                            ? {
                              revisionId: curriculumRevisionId,
                              weekId: curriculumWeekId,
                              itemId,
                              academicSessionId: curriculumSessionId,
                              termId: curriculumTermId,
                            }
                            : null,
                        }))
                      }} placeholder="Choose topic">
                      {(curriculumWeek?.topics ?? []).filter((item) => item.id)
                        .map((item) => <option key={item.id} value={item.id}>{item.title}</option>)}
                    </Select>}
                  </Field>
                  <Field id="question-curriculum-subtopic" label="Scheme of Work subtopic">
                    {(attributes) => <Select {...attributes} value={curriculumSubtopic?.id ?? ''}
                      disabled={!curriculumTopic}
                      onChange={(event) => {
                        const itemId = event.target.value || curriculumTopic?.id || ''
                        setCurriculumItemId(itemId)
                        setDraft((current) => ({
                          ...current,
                          curriculumContext: itemId && curriculumRevisionId && curriculumWeekId
                            ? {
                              revisionId: curriculumRevisionId,
                              weekId: curriculumWeekId,
                              itemId,
                              academicSessionId: curriculumSessionId,
                              termId: curriculumTermId,
                            }
                            : null,
                        }))
                      }} placeholder="Optional subtopic">
                      {(curriculumTopic?.subtopics ?? []).filter((item) => item.id)
                        .map((item) => <option key={item.id} value={item.id}>{item.title}</option>)}
                    </Select>}
                  </Field>
                </div>}
            {draft.classId && draft.subjectId && curriculumSessionId && curriculumTermId && curriculum.isPending && (
              <p role="status" className="text-sm text-ink-3">Loading published Scheme of Work topics…</p>
            )}
            {draft.classId && draft.subjectId && curriculumSessionId && curriculumTermId
              && curriculum.isSuccess && curriculum.data.length === 0 && (
                <div role="status" className="flex flex-wrap items-center gap-2 text-sm text-ink-2">
                  <span>
                    No published Scheme of Work is available to your account for this class, subject, session and term.
                    If you expected one, confirm it is published and available to you.
                  </span>
                  <Link to={`/${schoolSlug}/academics/scheme-of-work` as never}
                    className="font-medium text-brand hover:underline">
                    Open Scheme of Work
                  </Link>
                </div>
              )}
            {curriculumItemId && !curriculumScheme && !curriculum.isPending && (
              <p role="status" className="mt-2 text-sm text-ink-2">
                This saved curriculum link is not in the currently published scheme.
                <Button variant="ghost" size="sm" onClick={() => {
                  setCurriculumRevisionId('')
                  setCurriculumWeekId('')
                  setCurriculumItemId('')
                  setDraft((current) => ({ ...current, curriculumContext: null }))
                }}>Clear link</Button>
              </p>
            )}
          </Card>

          <Field id="question-editor-prompt" label="Question prompt" required>
            {(attributes) => <Textarea {...attributes} rows={6}
              value={promptText(draft.prompt)}
              onChange={(event) => setDraft((current) => ({ ...current, prompt: prompt(event.target.value) }))} />}
          </Field>

          {renderEditorTypeFields()}

          {['MULTIPLE_CHOICE', 'MATCHING', 'ORDERING'].includes(draft.questionType) && (
            <Card className="p-3">
              <p className="mb-2 font-medium text-ink">Explicit partial-credit awards</p>
              <p className="mb-3 text-sm text-ink-2">
                Optional. Provide exact answer JSON and the marks awarded for that answer. No proportional formula is inferred.
              </p>
              {(() => {
                const rules = draft.markingRules as {
                  partialCredit?: { enabled?: boolean; awards?: Array<{ answer: unknown; marks: number }> }
                } | undefined
                const partial = rules?.partialCredit
                return (
                  <div className="space-y-3">
                    <label className="flex items-center gap-2 text-sm text-ink">
                      <input type="checkbox" checked={!!partial?.enabled}
                        onChange={(event) => setMarkingRules({
                          ...(draft.markingRules as Record<string, unknown> ?? {}),
                          partialCredit: {
                            enabled: event.target.checked,
                            awards: partial?.awards ?? [],
                          },
                        })} />
                      Enable explicit partial credit
                    </label>
                    {partial?.enabled && (
                      <Textarea rows={8}
                        value={JSON.stringify(partial.awards ?? [], null, 2)}
                        onChange={(event) => {
                          try {
                            const awards = JSON.parse(event.target.value)
                            setMarkingRules({
                              ...(draft.markingRules as Record<string, unknown> ?? {}),
                              partialCredit: { enabled: true, awards },
                            })
                            setEditorError('')
                          } catch {
                            setEditorError('Partial-credit awards must be valid JSON.')
                          }
                        }} />
                    )}
                  </div>
                )
              })()}
            </Card>
          )}

          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="question-editor-tags" label="Tags" hint="Comma-separated, up to 30 tags.">
              {(attributes) => <Input {...attributes} value={(draft.tags ?? []).join(', ')}
                onChange={(event) => setDraft((current) => ({
                  ...current,
                  tags: event.target.value.split(',').map((value) => value.trim()).filter(Boolean),
                }))} />}
            </Field>
            {!editingQuestion && (
              <Field id="question-editor-share" label="Visibility" hint="Private questions are immediately usable by authorized owners.">
                {(attributes) => (
                  <Select {...attributes} value={draft.shareScope ?? 'PRIVATE'}
                    onChange={(event) => setDraft((current) => ({
                      ...current,
                      shareScope: event.target.value as 'PRIVATE' | 'BRANCH' | 'ORGANIZATION',
                    }))}>
                    <option value="PRIVATE">Private</option>
                    <option value="BRANCH">Request branch sharing</option>
                    <option value="ORGANIZATION">Request organization sharing</option>
                  </Select>
                )}
              </Field>
            )}
          </div>

          <Card className="p-3">
            <p className="mb-2 font-medium text-ink">Media</p>
            <Input type="file" accept="image/*,audio/*,video/*,.pdf,.txt"
              onChange={async (event) => {
                const file = event.target.files?.[0]
                if (!file) return
                try {
                  const uploaded = await uploadQuestionBankMedia(file)
                  setDraft((current) => ({
                    ...current,
                    media: [
                      ...(current.media ?? []),
                      { assetId: uploaded.id, role: 'ATTACHMENT', sortOrder: (current.media?.length ?? 0) } as QuestionMediaReference,
                    ],
                  }))
                } catch (error) {
                  setEditorError(error instanceof Error ? error.message : 'Media upload failed.')
                }
              }} />
            {(draft.media ?? []).length > 0 && (
              <p className="mt-2 text-sm text-ink-2">
                {(draft.media ?? []).length} media attachment(s) linked to this draft.
              </p>
            )}
          </Card>
        </div>
      </Modal>

      {detail && (
        <Modal open={!!detail} onOpenChange={(open) => !open && setDetail(null)}
          title="Question detail"
          description="Current version and immutable revision history."
          size="lg"
          footer={<>
            {detail.archived
              ? canRestore && <Button onClick={() => restoreMutation.mutate(detail.id)}>Restore</Button>
              : <>
                  {canArchive && <Button variant="danger"
                    onClick={() => archiveMutation.mutate(detail.id)}>Archive</Button>}
                  {(canUpdate || detail.ownerUserId) && (
                    <Button variant="secondary"
                      onClick={() => { setDetail(null); void openEditor(detail) }}>
                      {detail.shareScope === 'PRIVATE' ? 'Edit private question' : 'Create revision'}
                    </Button>
                  )}
                  {canShare && detail.versionStatus === 'DRAFT' && detail.versionId && (
                    <Button
                      loading={submitMutation.isPending}
                      onClick={() => submitMutation.mutate({ questionId: detail.id, versionId: detail.versionId! })}>
                      Submit for review
                    </Button>
                  )}
                </>}
          </>}>
          <div className="space-y-4">
            <div className="flex flex-wrap gap-2">
              <Badge tone={questionStatusTone(detail.versionStatus)}>{detail.versionStatus}</Badge>
              <Badge tone={detail.shareScope === 'PRIVATE' ? 'neutral' : 'brand'}>{detail.shareScope}</Badge>
              {detail.archived && <Badge tone="neutral">Archived</Badge>}
            </div>
            <div>
              <p className="text-xs font-medium uppercase tracking-wide text-ink-3">Prompt</p>
              <p className="mt-1 whitespace-pre-wrap text-sm text-ink">{promptText(detail.prompt)}</p>
            </div>
            <div className="grid gap-3 sm:grid-cols-3">
              <p className="text-sm text-ink-2">Type: {String(questionTypeLabel(detail.questionType))}</p>
              <p className="text-sm text-ink-2">Marks: {String(detail.maxMarks)}</p>
              <p className="text-sm text-ink-2">Difficulty: {String(detail.difficulty ?? 'Not set')}</p>
            </div>
            {detail.curriculumSchemeRevisionId && (
              <p className="text-sm text-ink-2">
                Current curriculum association: <Badge tone="brand">Scheme of Work</Badge>
              </p>
            )}
            {(detail.topicIds ?? []).length > 0 && (
              <div>
                <p className="text-xs font-medium uppercase tracking-wide text-ink-3">Legacy topic associations</p>
                <div className="mt-2 flex flex-wrap gap-2">
                  {(detail.topicIds ?? []).map((id) => {
                    const topic = topics.data?.find((item) => item.id === id)
                    return <Badge key={id} tone="neutral">
                      {topic?.name ?? 'Unavailable legacy topic'}{topic?.archived ? ' (archived)' : ''}
                    </Badge>
                  })}
                </div>
              </div>
            )}
            {detail.answerKey != null && typeof detail.answerKey === 'object' && (
              <div>
                <p className="text-xs font-medium uppercase tracking-wide text-ink-3">Answer key</p>
                <pre className="mt-1 max-h-40 overflow-auto rounded-lg border border-line bg-surface-2 p-3 text-xs text-ink">{String(JSON.stringify(detail.answerKey, null, 2) ?? '')}</pre>
              </div>
            )}
            <div>
              <p className="text-xs font-medium uppercase tracking-wide text-ink-3">Version history</p>
              <div className="mt-2 divide-y divide-line">
                {versions.map((item) => (
                  <div key={item.versionId ?? `${item.id}-${item.versionNumber}`} className="py-2 text-sm">
                    <span className="font-medium text-ink">Version {item.versionNumber}</span>
                    <span className="ml-2 text-ink-3">{item.versionStatus}</span>
                    {item.reviewNote && <span className="ml-2 text-ink-3">· {item.reviewNote}</span>}
                    {item.curriculumSchemeRevisionId && (
                      <span className="ml-2 text-brand">· Scheme of Work</span>
                    )}
                    {(item.topicIds ?? []).length > 0 && (
                      <span className="ml-2 text-ink-3">
                        · Legacy topics: {(item.topicIds ?? []).map((id) =>
                          topics.data?.find((topic) => topic.id === id)?.name ?? 'Unavailable').join(', ')}
                      </span>
                    )}
                  </div>
                ))}
              </div>
            </div>
          </div>
        </Modal>
      )}

      {rejectTarget && (
        <Modal open={!!rejectTarget} onOpenChange={(open) => !open && setRejectTarget(null)}
          title="Reject question submission"
          footer={<>
            <Button variant="secondary" onClick={() => setRejectTarget(null)}>Cancel</Button>
            <Button variant="danger"
              disabled={rejectReason.trim().length < 1}
              loading={rejectMutation.isPending}
              onClick={() => rejectMutation.mutate({
                questionId: rejectTarget.id,
                versionId: rejectTarget.versionId!,
                reason: rejectReason.trim(),
              })}>Reject</Button>
          </>}>
          <Field id="question-reject-reason" label="Reason" required>
            {(attributes) => <Textarea {...attributes} rows={4} value={rejectReason}
              onChange={(event) => setRejectReason(event.target.value)} />}
          </Field>
        </Modal>
      )}
    </>
  )
}
