import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { QuestionBankPage } from './question-bank-page'
import {
  createQuestionBankQuestion,
  createQuestionBankRevision,
  listQuestionBankDifficulties,
  listQuestionBankTopics,
  searchQuestionBankQuestions,
  submitQuestionBankQuestion,
  getQuestionBankReviewQueue,
  approveQuestionBankQuestion,
  previewQuestionBankImport,
  confirmQuestionBankImport,
} from './question-bank-api'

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
  createQuestionBankTopic: vi.fn(),
  archiveQuestionBankTopic: vi.fn(),
  listQuestionBankDifficulties: vi.fn(),
  createQuestionBankDifficulty: vi.fn(),
  archiveQuestionBankDifficulty: vi.fn(),
  uploadQuestionBankMedia: vi.fn(),
  previewQuestionBankImport: vi.fn(),
  getQuestionBankImportPreview: vi.fn(),
  confirmQuestionBankImport: vi.fn(),
  downloadQuestionBankImportTemplate: vi.fn(),
}))

const search = vi.mocked(searchQuestionBankQuestions)
const create = vi.mocked(createQuestionBankQuestion)
const revision = vi.mocked(createQuestionBankRevision)
const submit = vi.mocked(submitQuestionBankQuestion)
const reviewQueue = vi.mocked(getQuestionBankReviewQueue)
const approve = vi.mocked(approveQuestionBankQuestion)
const previewImport = vi.mocked(previewQuestionBankImport)
const confirmImport = vi.mocked(confirmQuestionBankImport)
const topics = vi.mocked(listQuestionBankTopics)
const difficulties = vi.mocked(listQuestionBankDifficulties)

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
