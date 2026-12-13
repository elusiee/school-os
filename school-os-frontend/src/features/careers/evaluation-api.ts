import { api } from '@/lib/api/client'

export type EvalCriterion = { id: string; label: string; description?: string | null; displayOrder: number; required: boolean; weight?: number | null }
export type EvalTemplateVersion = { id: string; templateId: string; versionNumber: number; status: string; scoringScaleMin: number; scoringScaleMax: number; lockedAt?: string | null; criteria: EvalCriterion[] }
export type EvalTemplate = { id: string; name: string; description?: string | null; status: string; branchId?: string | null; createdAt: string; updatedAt: string; versions: EvalTemplateVersion[] }
export type EvalScore = { criterionId: string; criterionLabel: string; displayOrder: number; score: number; comment?: string | null; required?: boolean; weight?: number | null }
export type EvalResponse = { id: string; interviewId: string; assessorUserId: string; status: string; overallComment?: string | null; overallScoreComputed?: number | null; overallScoreMethod?: string | null; submittedAt?: string | null; templateVersionId: string; scores: EvalScore[] }
export type EvalSummary = { interviewId: string; assignedCount: number; submittedCount: number; submittedEvaluations: EvalResponse[]; myEvaluation?: EvalResponse | null }

export const evaluationApi = {
  listTemplates: () => api.get<EvalTemplate[]>('/careers/recruitment/evaluation-templates').then(r => r.data),
  createTemplate: (body: { name: string; description?: string }) => api.post<EvalTemplate>('/careers/recruitment/evaluation-templates', body).then(r => r.data),
  createVersion: (templateId: string, body: { scoringScaleMin: number; scoringScaleMax: number; criteria: { label: string; description?: string; required: boolean; weight?: number | null }[] }) =>
    api.post<EvalTemplateVersion>(`/careers/recruitment/evaluation-templates/${templateId}/versions`, body).then(r => r.data),
  assignToInterview: (interviewId: string, templateVersionId: string) =>
    api.post(`/careers/recruitment/interviews/${interviewId}/evaluation-assignment`, { templateVersionId }).then(r => r.data),
  summary: (interviewId: string) => api.get<EvalSummary>(`/careers/recruitment/interviews/${interviewId}/evaluations`).then(r => r.data),
  saveDraft: (interviewId: string, scores: { criterionId: string; score: number; comment?: string }[]) =>
    api.put<EvalResponse>(`/careers/recruitment/interviews/${interviewId}/evaluations/me`, { scores }).then(r => r.data),
  submit: (interviewId: string, overallComment: string) =>
    api.post<EvalResponse>(`/careers/recruitment/interviews/${interviewId}/evaluations/me/submit`, { overallComment }).then(r => r.data),
}
