import axios from 'axios'
import { config } from '@/lib/config'
import { useCareersAuth } from './careers-auth-store'

const BASE = `${config.apiBaseUrl}/api/v1/careers`

function authHeaders() {
  const token = useCareersAuth.getState().accessToken
  return token ? { Authorization: `Bearer ${token}` } : {}
}

export type CareerApplication = {
  id: string
  vacancyId: string
  vacancyTitle: string | null
  schoolName: string | null
  schoolSlug: string | null
  branchName: string | null
  status: string
  coverLetter: string | null
  phoneSnapshot: string | null
  submittedAt: string
  withdrawnAt: string | null
  updatedAt: string
}

export type CareerApplicationDocument = {
  id: string
  documentType: string
  originalFileName: string
  contentType: string
  fileSizeBytes: number
  uploadedAt: string
}

export type Paged<T> = { items: T[]; page: number; size: number; totalItems: number; totalPages: number }

export type CandidateInterview = {
  id: string
  applicationId: string | null
  vacancyTitle: string | null
  schoolName: string | null
  mode: string
  status: string
  friendlyStatus: string
  scheduledStartAt: string
  scheduledEndAt: string
  timezone: string
  location: string | null
  meetingUrl: string | null
  meetingDetails: string | null
  instructionsForCandidate: string | null
  candidateConfirmedAt: string | null
}

export const careersApplicationsApi = {
  submit: (body: { vacancyId: string; coverLetter?: string; phone?: string; profileDocumentId?: string }) =>
    axios.post<CareerApplication>(`${BASE}/me/applications`, body, { headers: authHeaders() }).then(r => r.data),
  mine: (page = 0, size = 20) =>
    axios.get<Paged<CareerApplication>>(`${BASE}/me/applications`, { params: { page, size }, headers: authHeaders() }).then(r => r.data),
  get: (id: string) => axios.get<CareerApplication>(`${BASE}/me/applications/${id}`, { headers: authHeaders() }).then(r => r.data),
  withdraw: (id: string) => axios.post<CareerApplication>(`${BASE}/me/applications/${id}/withdraw`, {}, { headers: authHeaders() }).then(r => r.data),
  documents: (id: string) => axios.get<CareerApplicationDocument[]>(`${BASE}/me/applications/${id}/documents`, { headers: authHeaders() }).then(r => r.data),
  uploadDocument: (id: string, file: File, documentType = 'SUPPORTING_DOCUMENT') => {
    const form = new FormData()
    form.append('file', file)
    form.append('documentType', documentType)
    return axios.post<CareerApplicationDocument>(`${BASE}/me/applications/${id}/documents`, form, { headers: { ...authHeaders(), 'Content-Type': 'multipart/form-data' } }).then(r => r.data)
  },
  downloadDocument: async (applicationId: string, documentId: string) => {
    const res = await axios.get(`${BASE}/me/applications/${applicationId}/documents/${documentId}/download`, {
      headers: authHeaders(),
      responseType: 'blob',
    })
    return res.data as Blob
  },
  listMyInterviews: () => axios.get<CandidateInterview[]>(`${BASE}/me/interviews`, { headers: authHeaders() }).then(r => r.data),
  confirmMyInterview: (interviewId: string) => axios.post<CandidateInterview>(`${BASE}/me/interviews/${interviewId}/confirm`, {}, { headers: authHeaders() }).then(r => r.data),
}
