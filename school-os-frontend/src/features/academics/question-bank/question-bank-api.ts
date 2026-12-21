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
  questionType: QuestionType
  maxMarks: number | string
  difficulty: string | null
  prompt: unknown
  tags: string[]
  versionNumber: number
  versionStatus: string
  archived: boolean
  answerKey?: unknown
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

  const response = await api.get<QuestionBankPage>('/question-bank/questions', { params })
  return response.data
}
