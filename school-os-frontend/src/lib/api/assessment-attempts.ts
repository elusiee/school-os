import { apiRequest } from './mutator'

export interface AssessmentAttempt {
  attemptId: string
  sessionId: string
  candidateId: string
  attemptNumber: number
  status: 'IN_PROGRESS' | 'SUBMITTED' | 'AUTO_SUBMITTED' | 'ABANDONED' | 'RESET'
  startedAt: string
  deadlineAt: string
  serverNow: string
  paperJson: string
}

export interface AssessmentAttemptResume {
  attempt: AssessmentAttempt
  answers: AssessmentAttemptAnswer[]
}

export interface AssessmentAttemptAnswer {
  attemptId: string
  questionNumber: number
  questionVersionId: string
  answer: Record<string, unknown>
  syncVersion: number
  updatedAt: string
}

export interface AssessmentAttemptResult {
  resultId: string
  attemptId: string
  status: 'DRAFT' | 'PENDING_MODERATION' | 'APPROVED' | 'PUBLISHED' | 'CORRECTED'
  awardedMarks: number
  maximumMarks: number
  submittedAt: string
  approvedAt?: string | null
  publishedAt?: string | null
}

export interface AssessmentAttemptAnswerRequest {
  questionNumber: number
  questionVersionId: string
  answer: Record<string, unknown>
  syncVersion: number
  clientUpdatedAt: string
}

export function startAssessmentAttempt(sessionId: string): Promise<AssessmentAttempt> {
  return apiRequest({
    url: `/public/assessment-attempts/sessions/${sessionId}/start`,
    method: 'POST',
    withCredentials: true,
  })
}

export function resumeAssessmentAttempt(): Promise<AssessmentAttemptResume> {
  return apiRequest({
    url: '/public/assessment-attempts/resume',
    method: 'GET',
    withCredentials: true,
  })
}

export function saveAssessmentAttemptAnswer(
  attemptId: string,
  data: AssessmentAttemptAnswerRequest,
): Promise<AssessmentAttemptAnswer> {
  return apiRequest({
    url: `/public/assessment-attempts/${attemptId}/answers`,
    method: 'PUT',
    data,
    withCredentials: true,
  })
}

export function submitAssessmentAttempt(attemptId: string): Promise<AssessmentAttemptResult> {
  return apiRequest({
    url: `/public/assessment-attempts/${attemptId}/submit`,
    method: 'POST',
    withCredentials: true,
  })
}
