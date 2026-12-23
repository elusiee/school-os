import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { QuestionBankPage } from './question-bank-page'
import {
  createQuestionBankQuestion,
  createQuestionBankRevision,
  getQuestionBankQuestion,
  getQuestionBankVersions,
  listQuestionBankDifficulties,
  listQuestionBankTopics,
  searchQuestionBankQuestions,
  submitQuestionBankQuestion,
  getQuestionBankReviewQueue,
  approveQuestionBankQuestion,
  previewQuestionBankImport,
  confirmQuestionBankImport,
} from './question-bank-api'
import { listPublishedCurriculumSchemes } from '@/features/academics/curriculum/curriculum-api'

vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({
    has: (permission: string) => [
      'QUESTION_BANK_VIEW', 'QUESTION_BANK_CREATE', 'QUESTION_BANK_UPDATE',
      'QUESTION_BANK_SHARE', 'QUESTION_BANK_REVIEW', 'QUESTION_BANK_APPROVE',
      'QUESTION_BANK_REJECT', 'QUESTION_BANK_ARCHIVE', 'QUESTION_BANK_RESTORE',
      'QUESTION_BANK_IMPORT', 'QUESTION_BANK_TOPIC_MANAGE',
      'QUESTION_BANK_DIFFICULTY_MANAGE', 'QUESTION_BANK_ANSWER_KEY_VIEW',
    ].includes(permission),
  }),
}))
vi.mock('@tanstack/react-router', () => ({
  Link: (props: { children: React.ReactNode; to: string }) => <a href={props.to}>{props.children}</a>,
  useParams: () => ({ schoolSlug: 'greenfield-academy' }),
}))

vi.mock('@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller', () => ({
  useListSubjects: () => ({
    data: [{ id: 'subject-1', name: 'Mathematics', code: 'MTH' }],
    isPending: false,
  }),
  useListClasses: () => ({
    data: [{ id: 'class-1', name: 'JSS 1', isActive: true }],
    isPending: false,
  }),
}))
vi.mock('@/lib/api/generated/endpoints/academic-controller/academic-controller', () => ({
  useListSessions: () => ({ data: [{ id: 'session-1', name: '2026/2027' }], isError: false, isPending: false }),
  useListTerms: () => ({ data: [{ id: 'term-1', name: 'Term 1' }], isError: false, isPending: false }),
}))

vi.mock('./question-bank-api', () => ({
  QUESTION_TYPES: [
    'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'TRUE_FALSE', 'SHORT_ANSWER',
    'ESSAY', 'FILL_IN_THE_BLANK', 'MATCHING', 'ORDERING', 'NUMERICAL',
  ],
  searchQuestionBankQuestions: vi.fn(),
  getQuestionBankQuestion: vi.fn(),
  getQuestionBankVersions: vi.fn(),
  createQuestionBankQuestion: vi.fn(),
  createQuestionBankRevision: vi.fn(),
  submitQuestionBankQuestion: vi.fn(),
  getQuestionBankReviewQueue: vi.fn(),
  approveQuestionBankQuestion: vi.fn(),
  rejectQuestionBankQuestion: vi.fn(),
  archiveQuestionBankQuestion: vi.fn(),
  restoreQuestionBankQuestion: vi.fn(),
  reassignQuestionBankQuestion: vi.fn(),
  listQuestionBankTopics: vi.fn(),
  listQuestionBankDifficulties: vi.fn(),
  createQuestionBankDifficulty: vi.fn(),
  archiveQuestionBankDifficulty: vi.fn(),
  uploadQuestionBankMedia: vi.fn(),
  previewQuestionBankImport: vi.fn(),
  getQuestionBankImportPreview: vi.fn(),
  confirmQuestionBankImport: vi.fn(),
  downloadQuestionBankImportTemplate: vi.fn(),
}))
vi.mock('@/features/academics/curriculum/curriculum-api', () => ({
  curriculumKeys: {
    schemes: (filters: Record<string, string | undefined> = {}) => ['curriculum-schemes', filters],
    publishedSchemes: (filters: Record<string, string | undefined> = {}) =>
      ['curriculum-schemes', 'published', filters],
  },
  listPublishedCurriculumSchemes: vi.fn(),
}))

const search = vi.mocked(searchQuestionBankQuestions)
const create = vi.mocked(createQuestionBankQuestion)
const revision = vi.mocked(createQuestionBankRevision)
const getQuestion = vi.mocked(getQuestionBankQuestion)
const getVersions = vi.mocked(getQuestionBankVersions)
const submit = vi.mocked(submitQuestionBankQuestion)
const reviewQueue = vi.mocked(getQuestionBankReviewQueue)
const approve = vi.mocked(approveQuestionBankQuestion)
const previewImport = vi.mocked(previewQuestionBankImport)
const confirmImport = vi.mocked(confirmQuestionBankImport)
const topics = vi.mocked(listQuestionBankTopics)
const difficulties = vi.mocked(listQuestionBankDifficulties)
const curriculumSchemes = vi.mocked(listPublishedCurriculumSchemes)

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><QuestionBankPage /></QueryClientProvider>)
}

describe('QuestionBankPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    search.mockResolvedValue({
      content: [{
        id: 'question-1',
        questionType: 'SINGLE_CHOICE',
        maxMarks: 2,
        difficulty: 'EASY',
        prompt: {
          format: 'assessment-richtext-v1',
          blocks: [{ type: 'paragraph', text: 'What is the capital of Ghana?' }],
        },
        options: [{ id: 'option-1', text: 'Accra' }],
        tags: [],
        versionNumber: 1,
        versionStatus: 'APPROVED',
        shareScope: 'PRIVATE',
        archived: false,
        answerKey: { correctOptionId: 'secret-answer' },
      }],
      page: { number: 0, size: 20, totalElements: 1, totalPages: 1 },
    })
    topics.mockResolvedValue([])
    curriculumSchemes.mockResolvedValue([{
      id: 'scheme-1',
      revisionId: 'revision-1',
      revisionNumber: 2,
      status: 'PUBLISHED',
      academicSessionId: 'session-1',
      termId: 'term-1',
      classId: 'class-1',
      subjectId: 'subject-1',
      weeks: [{
        id: 'week-1',
        label: 'Week 1',
        topics: [{ id: 'topic-1', title: 'Algebra', subtopics: [{ id: 'subtopic-1', title: 'Expressions' }] }],
      }],
    }])
    difficulties.mockResolvedValue([
      { id: null, label: 'Easy', standard: true },
      { id: null, label: 'Medium', standard: true },
      { id: null, label: 'Hard', standard: true },
    ])
    reviewQueue.mockResolvedValue({ content: [], page: { number: 0, size: 20, totalElements: 0, totalPages: 0 } })
  })

  it('loads a scoped question list and does not expose answer-key text in the list', async () => {
    renderPage()

    expect(await screen.findAllByText('What is the capital of Ghana?')).toHaveLength(2)
    expect(screen.queryByText(/secret-answer/)).not.toBeInTheDocument()
  })

  it('keeps standalone topics read-only and directs topic management to Scheme of Work', async () => {
    topics.mockResolvedValue([
      { id: 'legacy-topic', name: 'Legacy algebra', kind: 'CUSTOM', archived: false },
      { id: 'archived-topic', name: 'Archived geometry', kind: 'CURRICULUM', archived: true },
    ])
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Legacy topics & difficulties' }))

    expect(await screen.findByText('Legacy algebra')).toBeInTheDocument()
    expect(screen.getByText('Archived geometry')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open Scheme of Work' }))
      .toHaveAttribute('href', '/greenfield-academy/academics/scheme-of-work')
    expect(screen.queryByRole('button', { name: 'Create topic' })).not.toBeInTheDocument()
  })

  it('filters question search to the selected published curriculum item', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.selectOptions(screen.getByRole('combobox', { name: 'Academic session' }), 'session-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Term' }), 'term-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Published scheme' }), 'revision-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Week' }), 'week-1')
    await user.selectOptions(screen.getAllByRole('combobox', { name: 'Scheme of Work topic' }).at(-1)!, 'topic-1')

    await waitFor(() => expect(search).toHaveBeenLastCalledWith(expect.objectContaining({
      academicSessionId: 'session-1',
      termId: 'term-1',
      curriculumRevisionId: 'revision-1',
      curriculumWeekId: 'week-1',
      curriculumItemId: 'topic-1',
    })))
  })

  it('creates a private question through the authoring workflow', async () => {
    create.mockResolvedValue({
      id: 'question-private',
      questionType: 'SINGLE_CHOICE',
      maxMarks: 2,
      difficulty: null,
      prompt: { format: 'assessment-richtext-v1', blocks: [{ type: 'paragraph', text: 'Private question' }] },
      tags: [],
      versionNumber: 1,
      versionStatus: 'APPROVED',
      shareScope: 'PRIVATE',
      archived: false,
    })

    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'New question' }))
    await user.selectOptions(screen.getByRole('combobox', { name: /Subject/ }), 'subject-1')
    await user.clear(screen.getByRole('spinbutton', { name: /Maximum marks/ }))
    await user.type(screen.getByRole('spinbutton', { name: /Maximum marks/ }), '2')
    await user.type(screen.getByRole('textbox', { name: /Question prompt/ }), 'Private question')
    await user.click(screen.getByRole('button', { name: 'Create question' }))

    await waitFor(() => expect(create).toHaveBeenCalledWith(expect.objectContaining({
      questionType: 'SINGLE_CHOICE',
      subjectId: 'subject-1',
      maxMarks: 2,
      shareScope: 'PRIVATE',
    })))
  })

  it('saves an optional published Scheme of Work item association', async () => {
    create.mockResolvedValue({
      id: 'question-linked',
      questionType: 'SINGLE_CHOICE',
      maxMarks: 2,
      difficulty: null,
      prompt: { format: 'assessment-richtext-v1', blocks: [{ type: 'paragraph', text: 'Linked question' }] },
      tags: [],
      versionNumber: 1,
      versionStatus: 'APPROVED',
      shareScope: 'PRIVATE',
      archived: false,
    })
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'New question' }))
    await user.selectOptions(screen.getByRole('combobox', { name: /Subject/ }), 'subject-1')
    await user.selectOptions(screen.getByRole('combobox', { name: /Class/ }), 'class-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Academic session' }), 'session-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Term' }), 'term-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Published revision' }), 'revision-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Week' }), 'week-1')
    await user.selectOptions(screen.getAllByRole('combobox', { name: 'Scheme of Work topic' }).at(-1)!, 'topic-1')
    await user.selectOptions(screen.getAllByRole('combobox', { name: 'Scheme of Work subtopic' }).at(-1)!, 'subtopic-1')
    await user.type(screen.getByRole('textbox', { name: /Question prompt/ }), 'Linked question')
    await user.click(screen.getByRole('button', { name: 'Create question' }))

    await waitFor(() => expect(create).toHaveBeenCalledWith(expect.objectContaining({
      subjectId: 'subject-1',
      classId: 'class-1',
      curriculumContext: {
        revisionId: 'revision-1',
        weekId: 'week-1',
        itemId: 'subtopic-1',
        academicSessionId: 'session-1',
        termId: 'term-1',
      },
    })))
    expect(curriculumSchemes).toHaveBeenCalledWith({
      sessionId: 'session-1',
      termId: 'term-1',
      classId: 'class-1',
      subjectId: 'subject-1',
    })
  })

  it('explains when no published Scheme of Work is available for the selected context', async () => {
    curriculumSchemes.mockResolvedValue([])
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'New question' }))
    await user.selectOptions(screen.getByRole('combobox', { name: /Class/ }), 'class-1')
    await user.selectOptions(screen.getByRole('combobox', { name: /Subject/ }), 'subject-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Academic session' }), 'session-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Term' }), 'term-1')

    expect(await screen.findByText(/No published Scheme of Work is available to your account/))
      .toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open Scheme of Work' }))
      .toHaveAttribute('href', '/greenfield-academy/academics/scheme-of-work')
  })

  it('clears session, term, and curriculum descendants when the selected class changes', async () => {
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'New question' }))
    await user.selectOptions(screen.getByRole('combobox', { name: /Class/ }), 'class-1')
    await user.selectOptions(screen.getByRole('combobox', { name: /Subject/ }), 'subject-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Academic session' }), 'session-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Term' }), 'term-1')
    await user.selectOptions(await screen.findByRole('combobox', { name: 'Published revision' }), 'revision-1')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Week' }), 'week-1')
    await user.selectOptions(screen.getAllByRole('combobox', { name: 'Scheme of Work topic' }).at(-1)!, 'topic-1')

    await user.selectOptions(screen.getByRole('combobox', { name: /Class/ }), '')

    expect(screen.getByRole('combobox', { name: 'Academic session' })).toHaveValue('')
    expect(screen.getByRole('combobox', { name: 'Term' })).toHaveValue('')
    expect(screen.queryByRole('combobox', { name: 'Published revision' })).not.toBeInTheDocument()
    expect(screen.queryByRole('combobox', { name: 'Week' })).not.toBeInTheDocument()
  })

  it('keeps an unassociated legacy question unassociated when creating a revision', async () => {
    getQuestion.mockResolvedValue({
      id: 'question-1',
      ownerUserId: 'teacher-1',
      questionType: 'SINGLE_CHOICE',
      subjectId: 'subject-1',
      classId: null,
      maxMarks: 2,
      difficulty: 'EASY',
      prompt: {
        format: 'assessment-richtext-v1',
        blocks: [{ type: 'paragraph', text: 'What is the capital of Ghana?' }],
      },
      options: [{ id: 'option-1', text: 'Accra' }],
      tags: [],
      topicIds: [],
      versionNumber: 1,
      versionStatus: 'APPROVED',
      shareScope: 'PRIVATE',
      archived: false,
    })
    getVersions.mockResolvedValue([])
    revision.mockResolvedValue({
      id: 'question-1',
      questionType: 'SINGLE_CHOICE',
      maxMarks: 2,
      difficulty: 'EASY',
      prompt: { format: 'assessment-richtext-v1', blocks: [{ type: 'paragraph', text: 'Legacy revision' }] },
      tags: [],
      versionNumber: 2,
      versionStatus: 'APPROVED',
      shareScope: 'PRIVATE',
      archived: false,
    })
    const user = userEvent.setup()
    renderPage()

    await user.click((await screen.findAllByRole('button', { name: /What is the capital of Ghana/ }))[0])
    await user.click(await screen.findByRole('button', { name: 'Edit private question' }))
    await user.type(screen.getByRole('textbox', { name: /Question prompt/ }), ' updated')
    await user.click(screen.getByRole('button', { name: 'Create revision' }))

    await waitFor(() => expect(revision).toHaveBeenCalledWith(
      'question-1',
      expect.objectContaining({ curriculumContext: null }),
    ))
  })

  it('shows and preserves existing legacy topic associations as read-only during revision', async () => {
    topics.mockResolvedValue([
      { id: 'legacy-topic', name: 'Legacy algebra', kind: 'CUSTOM', archived: false },
    ])
    getQuestion.mockResolvedValue({
      id: 'question-1',
      ownerUserId: 'teacher-1',
      questionType: 'SINGLE_CHOICE',
      subjectId: 'subject-1',
      classId: null,
      maxMarks: 2,
      difficulty: 'EASY',
      prompt: {
        format: 'assessment-richtext-v1',
        blocks: [{ type: 'paragraph', text: 'What is the capital of Ghana?' }],
      },
      options: [{ id: 'option-1', text: 'Accra' }],
      tags: [],
      topicIds: ['legacy-topic'],
      versionNumber: 1,
      versionStatus: 'APPROVED',
      shareScope: 'PRIVATE',
      archived: false,
    })
    getVersions.mockResolvedValue([])
    revision.mockResolvedValue({
      id: 'question-1',
      questionType: 'SINGLE_CHOICE',
      maxMarks: 2,
      difficulty: 'EASY',
      prompt: { format: 'assessment-richtext-v1', blocks: [{ type: 'paragraph', text: 'Updated' }] },
      tags: [],
      topicIds: ['legacy-topic'],
      versionNumber: 2,
      versionStatus: 'APPROVED',
      shareScope: 'PRIVATE',
      archived: false,
    })
    const user = userEvent.setup()
    renderPage()

    await user.click((await screen.findAllByRole('button', { name: /What is the capital of Ghana/ }))[0])
    await user.click(await screen.findByRole('button', { name: 'Edit private question' }))

    expect(await screen.findByText('Legacy topic associations (read-only)')).toBeInTheDocument()
    expect(screen.getAllByText('Legacy algebra')).toHaveLength(2)
    expect(screen.queryByRole('combobox', { name: 'Legacy topic' })).not.toBeInTheDocument()
    await user.type(screen.getByRole('textbox', { name: /Question prompt/ }), ' updated')
    await user.click(screen.getByRole('button', { name: 'Create revision' }))

    await waitFor(() => expect(revision).toHaveBeenCalledWith(
      'question-1',
      expect.objectContaining({ topicIds: ['legacy-topic'] }),
    ))
  })

  it('allows a shared submission to be reviewed and approved', async () => {
    submit.mockResolvedValue({
      id: 'question-1',
      questionType: 'SINGLE_CHOICE',
      maxMarks: 2,
      difficulty: null,
      prompt: { format: 'assessment-richtext-v1', blocks: [{ type: 'paragraph', text: 'Review me' }] },
      tags: [],
      versionNumber: 1,
      versionStatus: 'SUBMITTED',
      shareScope: 'PRIVATE',
      archived: false,
    })
    approve.mockResolvedValue({
      id: 'question-1',
      questionType: 'SINGLE_CHOICE',
      maxMarks: 2,
      difficulty: null,
      prompt: { format: 'assessment-richtext-v1', blocks: [{ type: 'paragraph', text: 'Review me' }] },
      tags: [],
      versionNumber: 1,
      versionStatus: 'APPROVED',
      shareScope: 'ORGANIZATION',
      archived: false,
    })
    reviewQueue.mockResolvedValue({
      content: [{
        id: 'question-1',
        versionId: 'version-1',
        questionType: 'SINGLE_CHOICE',
        maxMarks: 2,
        difficulty: null,
        prompt: { format: 'assessment-richtext-v1', blocks: [{ type: 'paragraph', text: 'Review me' }] },
        tags: [],
        versionNumber: 1,
        versionStatus: 'SUBMITTED',
        shareScope: 'PRIVATE',
        archived: false,
      }],
      page: { number: 0, size: 20, totalElements: 1, totalPages: 1 },
    })

    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'Review queue' }))

    expect(await screen.findByText('Review me')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Approve' }))
    await waitFor(() => expect(approve).toHaveBeenCalledWith('question-1', 'version-1'))
  })

  it('previews and confirms a CSV/XLSX import without importing invalid rows', async () => {
    previewImport.mockResolvedValue({
      batchId: 'batch-1',
      fileSha256: 'abc',
      validRows: 1,
      invalidRows: 1,
      rows: [
        {
          rowNumber: 2,
          valid: true,
          questionType: 'TRUE_FALSE',
          promptText: 'The capital of Ghana is Accra.',
          errors: [],
          possibleDuplicates: [],
        },
        {
          rowNumber: 3,
          valid: false,
          questionType: undefined,
          promptText: '',
          errors: ['subjectId is required'],
          possibleDuplicates: [],
        },
      ],
    })
    confirmImport.mockResolvedValue({
      batchId: 'batch-1',
      createdCount: 1,
      skippedCount: 0,
      createdQuestionIds: ['question-imported'],
    })
    const user = userEvent.setup()
    renderPage()

    await user.click(await screen.findByRole('button', { name: 'Import' }))
    const file = new File(['questionType,subjectId,maxMarks,promptJson'], 'questions.csv', {
      type: 'text/csv',
    })
    await user.upload(screen.getByLabelText(/CSV or XLSX file/), file)
    await user.click(screen.getByRole('button', { name: 'Preview import' }))
    expect(await screen.findByText(/1 valid · 1 invalid/)).toBeInTheDocument()
    expect(screen.getByText('subjectId is required')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Confirm valid rows' }))
    await waitFor(() => expect(confirmImport).toHaveBeenCalledWith('batch-1', [
      { rowNumber: 2, decision: 'CREATE' },
    ]))
  })

  it('exposes all nine question type choices in the editor', async () => {
    const user = userEvent.setup()
    renderPage()
    await user.click(await screen.findByRole('button', { name: 'New question' }))

    const typeSelect = screen.getByRole('combobox', { name: /Question type/ })
    for (const label of [
      'Single Choice', 'Multiple Choice', 'True False', 'Short Answer',
      'Essay', 'Fill In The Blank', 'Matching', 'Ordering', 'Numerical',
    ]) {
      expect(screen.getByRole('option', { name: label })).toBeInTheDocument()
    }
    expect(typeSelect).toBeInTheDocument()
  })
})
