import { api } from '@/lib/api/client'

export const QUESTION_TYPES = [
  'SINGLE_CHOICE',
  'MULTIPLE_CHOICE',
  'TRUE_FALSE',
  'SHORT_ANSWER',
  'ESSAY',
  'FILL_IN_THE_BLANK',
  'MATCHING',
  'ORDERING',
  'NUMERICAL',
] as const

export type QuestionType = (typeof QUESTION_TYPES)[number]

export interface QuestionBankQuestion {
  id: string
  ownerUserId?: string
  originalAuthorId?: string
  shareScope?: 'PRIVATE' | 'BRANCH' | 'ORGANIZATION'
  branchId?: string | null
  subjectId?: string
  classId?: string | null
  topicIds?: string[]
  questionType: QuestionType
  maxMarks: number | string
  difficulty: string | null
  prompt: unknown
  options?: unknown
  markingRules?: unknown
  tags: string[]
  media?: QuestionMediaReference[]
  versionNumber: number
  versionId?: string
  versionStatus: string
  archived: boolean
  answerKey?: unknown
  submittedBy?: string | null
  submittedAt?: string | null
  reviewedBy?: string | null
  reviewedAt?: string | null
  reviewNote?: string | null
  academicSessionId?: string | null
  termId?: string | null
  curriculumSchemeRevisionId?: string | null
  curriculumWeekId?: string | null
  curriculumItemId?: string | null
}

export interface QuestionMediaReference {
  assetId: string
  role: 'INLINE' | 'ATTACHMENT' | 'AUDIO' | 'VIDEO'
  sortOrder: number
}

export interface QuestionUpsertRequest {
  questionType: QuestionType
  subjectId: string
  classId?: string | null
  maxMarks: number
  difficulty?: string | null
  prompt: unknown
  options?: unknown
  answerKey?: unknown
  markingRules?: unknown
  tags?: string[]
  topicIds?: string[]
  media?: QuestionMediaReference[]
  shareScope?: 'PRIVATE' | 'BRANCH' | 'ORGANIZATION'
  branchId?: string | null
  publishShared?: boolean
  curriculumContext?: {
    revisionId: string
    weekId: string
    itemId: string
    academicSessionId?: string
    termId?: string
  } | null
}

export interface QuestionTopic {
  id: string
  branchId?: string | null
  subjectId?: string | null
  name: string
  kind: 'CURRICULUM' | 'CUSTOM'
  createdAt?: string
  archived: boolean
}

export interface QuestionDifficulty {
  id: string | null
  label: string
  standard: boolean
}

export interface DuplicateCandidate {
  questionId: string
  versionNumber: number
  similarity: number
  exactMatch: boolean
  promptText: string
}

export interface ImportPreviewRow {
  rowNumber: number
  valid: boolean
  questionType?: QuestionType | null
  promptText: string
  errors: string[]
  possibleDuplicates?: DuplicateCandidate[]
  duplicates?: DuplicateCandidate[]
}

export interface ImportPreview {
  batchId: string
  fileSha256: string
  validRows: number
  invalidRows: number
  rows: ImportPreviewRow[]
}

export interface ImportDecision {
  rowNumber: number
  decision: 'CREATE' | 'CREATE_SEPARATE' | 'SKIP'
}

export interface QuestionBankPage {
  content: QuestionBankQuestion[]
  page?: {
    size?: number
    number?: number
    totalElements?: number
    totalPages?: number
  }
}

export interface QuestionBankSearch {
  q?: string
  type?: QuestionType
  difficulty?: string
  subjectId?: string
  classId?: string
  topicId?: string
  academicSessionId?: string
  termId?: string
  curriculumRevisionId?: string
  curriculumWeekId?: string
  curriculumItemId?: string
  page: number
  size: number
}

export async function searchQuestionBankQuestions(filters: QuestionBankSearch) {
  const params: Record<string, string | number> = {
    page: filters.page,
    size: filters.size,
  }
  if (filters.q) params.q = filters.q
  if (filters.type) params.type = filters.type
  if (filters.difficulty) params.difficulty = filters.difficulty
  if (filters.subjectId) params.subjectId = filters.subjectId
  if (filters.classId) params.classId = filters.classId
  if (filters.topicId) params.topicId = filters.topicId
  if (filters.academicSessionId) params.academicSessionId = filters.academicSessionId
  if (filters.termId) params.termId = filters.termId
  if (filters.curriculumRevisionId) params.curriculumRevisionId = filters.curriculumRevisionId
  if (filters.curriculumWeekId) params.curriculumWeekId = filters.curriculumWeekId
  if (filters.curriculumItemId) params.curriculumItemId = filters.curriculumItemId

  const response = await api.get<QuestionBankPage>('/question-bank/questions', { params })
  return response.data
}

export async function getQuestionBankQuestion(questionId: string) {
  const response = await api.get<QuestionBankQuestion>(`/question-bank/questions/${questionId}`)
  return response.data
}

export async function getQuestionBankVersions(questionId: string) {
  const response = await api.get<QuestionBankQuestion[]>(`/question-bank/questions/${questionId}/versions`)
  return response.data
}

export async function createQuestionBankQuestion(data: QuestionUpsertRequest) {
  const response = await api.post<QuestionBankQuestion>('/question-bank/questions', data)
  return response.data
}

export async function createQuestionBankRevision(questionId: string, data: QuestionUpsertRequest) {
  const response = await api.post<QuestionBankQuestion>(
    `/question-bank/questions/${questionId}/versions`, data,
  )
  return response.data
}

export async function submitQuestionBankQuestion(questionId: string, versionId: string) {
  const response = await api.post<QuestionBankQuestion>(
    `/question-bank/questions/${questionId}/versions/${versionId}/submit`,
  )
  return response.data
}

export async function getQuestionBankReviewQueue(page = 0, size = 20) {
  const response = await api.get<QuestionBankPage>('/question-bank/review-queue', {
    params: { page, size },
  })
  return response.data
}

export async function approveQuestionBankQuestion(questionId: string, versionId: string) {
  const response = await api.post<QuestionBankQuestion>(
    `/question-bank/questions/${questionId}/versions/${versionId}/approve`,
  )
  return response.data
}

export async function rejectQuestionBankQuestion(
  questionId: string, versionId: string, reason: string,
) {
  const response = await api.post<QuestionBankQuestion>(
    `/question-bank/questions/${questionId}/versions/${versionId}/reject`,
    { reason },
  )
  return response.data
}

export async function archiveQuestionBankQuestion(questionId: string) {
  const response = await api.post<QuestionBankQuestion>(`/question-bank/questions/${questionId}/archive`)
  return response.data
}

export async function restoreQuestionBankQuestion(questionId: string) {
  const response = await api.post<QuestionBankQuestion>(`/question-bank/questions/${questionId}/restore`)
  return response.data
}

export async function reassignQuestionBankQuestion(questionId: string, newOwnerUserId: string) {
  const response = await api.post<QuestionBankQuestion>(
    `/question-bank/questions/${questionId}/reassign`, { newOwnerUserId },
  )
  return response.data
}

export async function listQuestionBankTopics(subjectId?: string) {
  const response = await api.get<QuestionTopic[]>('/question-bank/topics', {
    params: subjectId ? { subjectId } : undefined,
  })
  return response.data
}

export async function listQuestionBankDifficulties() {
  const response = await api.get<QuestionDifficulty[]>('/question-bank/difficulties')
  return response.data
}

export async function createQuestionBankDifficulty(label: string) {
  const response = await api.post<QuestionDifficulty>('/question-bank/difficulties', { label })
  return response.data
}

export async function archiveQuestionBankDifficulty(difficultyId: string) {
  const response = await api.post<QuestionDifficulty>(
    `/question-bank/difficulties/${difficultyId}/archive`,
  )
  return response.data
}

export async function uploadQuestionBankMedia(file: File, name?: string) {
  const form = new FormData()
  form.append('file', file)
  if (name) form.append('name', name)
  const response = await api.post<{ id: string; name: string; contentType: string }>(
    '/question-bank/media', form, { headers: { 'Content-Type': 'multipart/form-data' } },
  )
  return response.data
}

export async function previewQuestionBankImport(file: File) {
  const form = new FormData()
  form.append('file', file)
  const response = await api.post<ImportPreview>('/question-bank/imports', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return response.data
}

export async function getQuestionBankImportPreview(batchId: string) {
  const response = await api.get<ImportPreview>(`/question-bank/imports/${batchId}`)
  return response.data
}

export async function confirmQuestionBankImport(batchId: string, decisions: ImportDecision[]) {
  const response = await api.post<{ batchId: string; createdCount: number; skippedCount: number; createdQuestionIds: string[] }>(
    `/question-bank/imports/${batchId}/confirm`, { decisions },
  )
  return response.data
}

export async function downloadQuestionBankImportTemplate(format: 'csv' | 'xlsx') {
  const response = await api.get<Blob>(`/question-bank/imports/templates/${format}`, {
    responseType: 'blob',
  })
  const url = URL.createObjectURL(response.data)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = `question-bank-import-template.${format}`
  anchor.click()
  URL.revokeObjectURL(url)
}
