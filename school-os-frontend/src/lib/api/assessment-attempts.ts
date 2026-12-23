import { apiRequest } from './mutator'

export interface AssessmentAttempt {
  attemptId: string
  sessionId: string
  candidateId: string
  attemptNumber: number
  attemptsUsed: number
  maxAttempts: number
  attemptsRemaining: number
  status: 'IN_PROGRESS' | 'SUBMITTED' | 'AUTO_SUBMITTED' | 'ABANDONED' | 'RESET'
  isPractice: boolean
  navigationMode: 'FREE' | 'SEQUENTIAL'
  currentQuestionNumber: number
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

export interface AssessmentAttemptEvent {
  id: string
  attemptId: string
  eventType: string
  details: Record<string, unknown>
  occurredAt: string
}

export function startAssessmentAttempt(sessionId: string): Promise<AssessmentAttempt> {
  return apiRequest({
    url: `/public/assessment-attempts/sessions/${sessionId}/start`,
    method: 'POST',
    withCredentials: true,
  })
}

export function startPracticeAssessmentAttempt(sessionId: string): Promise<AssessmentAttempt> {
  return apiRequest({
    url: `/public/assessment-attempts/practice/sessions/${sessionId}/start`,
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

export function navigateAssessmentAttempt(
  attemptId: string, questionNumber: number,
): Promise<AssessmentAttempt> {
  return apiRequest({
    url: `/public/assessment-attempts/${attemptId}/navigation`,
    method: 'PUT',
    data: { questionNumber },
    withCredentials: true,
  })
}

export function recordAssessmentAttemptEvent(attemptId: string, eventType: string): Promise<void> {
  return apiRequest({
    url: `/public/assessment-attempts/${attemptId}/events`,
    method: 'POST',
    data: { eventType },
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
