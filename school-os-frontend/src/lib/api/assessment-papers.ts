import { apiRequest } from './mutator'

export type AssessmentPaperBuildMode = 'MANUAL' | 'BLUEPRINT' | 'HYBRID'
export type AssessmentPaperSelectionStrategy = 'FIXED' | 'BLUEPRINT'
export type AssessmentNavigationMode = 'FREE' | 'SEQUENTIAL'

export interface AssessmentPaperBlueprint {
  classId?: string | null
  topicIds?: string[]
  difficulty?: string | null
  questionType?: string | null
  minimumMarks?: number | null
  maximumMarks?: number | null
  curriculumRevisionId?: string | null
  curriculumWeekId?: string | null
  curriculumItemId?: string | null
}

export interface AssessmentPaperPoolRequest {
  label: string
  poolOrder: number
  selectionStrategy: AssessmentPaperSelectionStrategy
  selectionCount: number
  blueprint?: AssessmentPaperBlueprint | null
  questionVersionIds?: string[]
  shuffleQuestions: boolean
  shuffleOptions: boolean
}

export interface AssessmentPaperSectionRequest {
  subjectId: string
  classId?: string | null
  title: string
  instructions?: string | null
  timeGuidanceMinutes?: number | null
  sectionOrder: number
  requiredAnswerCount?: number | null
  pools: AssessmentPaperPoolRequest[]
}

export interface AssessmentPaperRequest {
  buildMode: AssessmentPaperBuildMode
  templateId?: string | null
  instructions?: string | null
  durationMinutes: number
  maxAttempts: number
  navigationMode: AssessmentNavigationMode
  totalMarks: number
  sections: AssessmentPaperSectionRequest[]
}

export interface AssessmentPaperResponse {
  versionId: string
  buildMode: AssessmentPaperBuildMode
  templateId?: string | null
  instructions?: string | null
  durationMinutes: number
  maxAttempts: number
  navigationMode: AssessmentNavigationMode
  totalMarks: number
  sections: Array<{
    id: string
    subjectId: string
    classId?: string | null
    title: string
    instructions?: string | null
    timeGuidanceMinutes?: number | null
    sectionOrder: number
    requiredAnswerCount?: number | null
    pools: Array<{
      id: string
      label: string
      poolOrder: number
      selectionStrategy: AssessmentPaperSelectionStrategy
      selectionCount: number
      blueprint?: AssessmentPaperBlueprint | null
      shuffleQuestions: boolean
      shuffleOptions: boolean
      fixedQuestions: Array<{ versionId: string; questionType: string; marks: number }>
    }>
  }>
}

export interface AssessmentPaperValidation {
  valid: boolean
  calculatedTotalMarks: number
  errors: Array<{ code: string; message: string; field?: string | null }>
  warnings: Array<{ code: string; message: string; field?: string | null }>
  checkedAt: string
}

export interface AssessmentPaperQuestion {
  id: string
  versionId: string
  versionNumber: number
  versionStatus: string
  questionType: string
  subjectId: string
  maxMarks: number
  difficulty?: string | null
  prompt?: { blocks?: Array<{ text?: string; latex?: string }> }
  options?: unknown
}

export interface AssessmentPaperTemplate {
  id: string
  name: string
  template: AssessmentPaperRequest
  defaultTemplate: boolean
}

interface Page<T> {
  content: T[]
  totalElements: number
}

export function getAssessmentPaper(assessmentId: string, versionId: string): Promise<AssessmentPaperResponse> {
  return apiRequest({
    url: `/assessments/${assessmentId}/versions/${versionId}/paper`,
    method: 'GET',
  })
}

export function saveAssessmentPaper(
  assessmentId: string, versionId: string, data: AssessmentPaperRequest,
): Promise<AssessmentPaperResponse> {
  return apiRequest({
    url: `/assessments/${assessmentId}/versions/${versionId}/paper`,
    method: 'PUT',
    data,
  })
}

export function validateAssessmentPaper(
  assessmentId: string, versionId: string, data: AssessmentPaperRequest,
): Promise<AssessmentPaperValidation> {
  return apiRequest({
    url: `/assessments/${assessmentId}/versions/${versionId}/paper/validate`,
    method: 'POST',
    data,
  })
}

export function previewAssessmentPaper(
  assessmentId: string, versionId: string, data: AssessmentPaperRequest,
): Promise<AssessmentPaperResponse> {
  return apiRequest({
    url: `/assessments/${assessmentId}/versions/${versionId}/paper/preview`,
    method: 'POST',
    data,
  })
}

export function searchAssessmentPaperQuestions(
  subjectId: string, search: string,
): Promise<Page<AssessmentPaperQuestion>> {
  return apiRequest({
    url: '/question-bank/questions',
    method: 'GET',
    params: { subjectId, q: search || undefined, page: 0, size: 100 },
  })
}

export function listAssessmentPaperTopics(): Promise<Array<{
  id: string
  name: string
  subjectId?: string | null
  archived?: boolean
}>> {
  return apiRequest({ url: '/question-bank/topics', method: 'GET' })
}

export function listAssessmentPaperDifficulties(): Promise<Array<{ id?: string | null; label: string }>> {
  return apiRequest({ url: '/question-bank/difficulties', method: 'GET' })
}

export function listAssessmentPaperTemplates(): Promise<AssessmentPaperTemplate[]> {
  return apiRequest({ url: '/assessment-paper-templates', method: 'GET' })
}
