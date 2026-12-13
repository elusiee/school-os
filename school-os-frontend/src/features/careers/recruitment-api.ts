import { api } from '@/lib/api/client'

export type SchoolVacancy = {
  id: string; organizationId: string; schoolName?: string; schoolSlug?: string; branchId?: string | null; branchName?: string | null;
  title: string; department?: string | null; jobCategory?: string | null; employmentType: string; workMode?: string | null; location?: string | null;
  summary?: string | null; description: string; requirements?: string | null; responsibilities?: string | null;
  status: string; publishedAt?: string | null; closesAt?: string | null; createdAt?: string; updatedAt?: string;
}
export type Paged<T> = { items: T[]; page: number; size: number; totalItems: number; totalPages: number }
export type SchoolApplicationSummary = {
  id: string; vacancyId: string; vacancyTitle: string; candidateId: string; candidateName: string; candidateEmail: string;
  status: string; submittedAt: string; updatedAt: string;
}
export type SchoolApplicationDetail = SchoolApplicationSummary & {
  candidateFirstName: string; candidateLastName: string; candidatePhone?: string | null; coverLetter?: string | null;
  phoneSnapshot?: string | null; withdrawnAt?: string | null;
  documents: { id: string; documentType: string; originalFileName: string; contentType: string; fileSizeBytes: number; uploadedAt: string }[];
  statusHistory: { id: string; fromStatus?: string | null; toStatus: string; changedBy?: string | null; note?: string | null; changedAt: string }[];
}
export type Note = { id: string; authorId?: string | null; note: string; createdAt: string }
export type Review = { id: string; reviewerId?: string | null; recommendation?: string | null; feedback: string; createdAt: string }

export type InterviewItem = {
  id: string
  applicationId: string
  applicationCandidateName?: string | null
  vacancyTitle?: string | null
  mode: 'PHYSICAL' | 'PHONE' | 'ONLINE' | string
  status: string
  scheduledStartAt: string
  scheduledEndAt: string
  timezone: string
  location?: string | null
  meetingUrl?: string | null
  meetingDetails?: string | null
  instructionsForCandidate?: string | null
  internalNotes?: string | null
  cancelledAt?: string | null
  cancellationMessageForCandidate?: string | null
  completedAt?: string | null
  attendanceOutcome?: string | null
  candidateConfirmedAt?: string | null
  reminderSentAt?: string | null
  supersededByInterviewId?: string | null
  supersedesInterviewId?: string | null
  interviewerUserIds: string[]
  history?: { id: string; fromStatus?: string | null; toStatus: string; changedBy?: string | null; note?: string | null; changedAt: string }[]
}

export const recruitmentApi = {
  listVacancies: (params: Record<string, unknown>) =>
    api.get<Paged<SchoolVacancy>>('/careers/recruitment/vacancies', { params }).then((r) => r.data),
  getVacancy: (id: string) => api.get<SchoolVacancy>(`/careers/recruitment/vacancies/${id}`).then((r) => r.data),
  createVacancy: (body: Record<string, unknown>) => api.post<SchoolVacancy>('/careers/recruitment/vacancies', body).then((r) => r.data),
  updateVacancy: (id: string, body: Record<string, unknown>) => api.put<SchoolVacancy>(`/careers/recruitment/vacancies/${id}`, body).then((r) => r.data),
  publishVacancy: (id: string) => api.post<SchoolVacancy>(`/careers/recruitment/vacancies/${id}/publish`).then((r) => r.data),
  closeVacancy: (id: string) => api.post<SchoolVacancy>(`/careers/recruitment/vacancies/${id}/close`).then((r) => r.data),
  archiveVacancy: (id: string) => api.post<SchoolVacancy>(`/careers/recruitment/vacancies/${id}/archive`).then((r) => r.data),
  listApplications: (params: Record<string, unknown>) =>
    api.get<Paged<SchoolApplicationSummary>>('/careers/recruitment/applications', { params }).then((r) => r.data),
  getApplication: (id: string) => api.get<SchoolApplicationDetail>(`/careers/recruitment/applications/${id}`).then((r) => r.data),
  updateStatus: (id: string, body: { status: string; note?: string }) =>
    api.post<SchoolApplicationDetail>(`/careers/recruitment/applications/${id}/status`, body).then((r) => r.data),
  listNotes: (id: string) => api.get<Note[]>(`/careers/recruitment/applications/${id}/notes`).then((r) => r.data),
  addNote: (id: string, note: string) => api.post<Note>(`/careers/recruitment/applications/${id}/notes`, { note }).then((r) => r.data),
  listReviews: (id: string) => api.get<Review[]>(`/careers/recruitment/applications/${id}/reviews`).then((r) => r.data),
  addReview: (id: string, body: { recommendation?: string; feedback: string }) =>
    api.post<Review>(`/careers/recruitment/applications/${id}/reviews`, body).then((r) => r.data),
  downloadDocumentUrl: (applicationId: string, documentId: string) =>
    `/careers/recruitment/applications/${applicationId}/documents/${documentId}/download`,
  listInterviews: (applicationId: string) =>
    api.get<InterviewItem[]>(`/careers/recruitment/applications/${applicationId}/interviews`).then((r) => r.data),
  listSchoolInterviews: (params?: { from?: string; to?: string }) =>
    api.get<InterviewItem[]>('/careers/recruitment/interviews', { params }).then((r) => r.data),
  createInterview: (applicationId: string, body: Record<string, unknown>) =>
    api.post<InterviewItem>(`/careers/recruitment/applications/${applicationId}/interviews`, body).then((r) => r.data),
  getInterview: (id: string) => api.get<InterviewItem>(`/careers/recruitment/interviews/${id}`).then((r) => r.data),
  sendInterviewInvitation: (id: string) => api.post<InterviewItem>(`/careers/recruitment/interviews/${id}/send-invitation`).then((r) => r.data),
  rescheduleInterview: (id: string, body: Record<string, unknown>) => api.post<InterviewItem>(`/careers/recruitment/interviews/${id}/reschedule`, body).then((r) => r.data),
  cancelInterview: (id: string, body?: { internalReason?: string; messageForCandidate?: string }) => api.post<InterviewItem>(`/careers/recruitment/interviews/${id}/cancel`, body ?? {}).then((r) => r.data),
  completeInterview: (id: string, body: { outcome: string; note?: string }) => api.post<InterviewItem>(`/careers/recruitment/interviews/${id}/complete`, body).then((r) => r.data),
}
