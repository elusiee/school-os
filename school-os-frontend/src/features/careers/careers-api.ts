import axios from 'axios'
import { config } from '@/lib/config'
import { normalizeError } from '@/lib/api/errors'

const careersApi = axios.create({
  baseURL: `${config.apiBaseUrl}/api/v1/careers`,
  timeout: 30_000,
})

careersApi.interceptors.response.use((r) => r, (e) => Promise.reject(normalizeError(e)))

export interface CareerCandidateProfile {
  candidateId: string
  email: string
  firstName: string
  lastName: string
  emailVerified: boolean
  phone?: string | null
  headline?: string | null
  location?: string | null
  bio?: string | null
}

export interface CareerAuthResponse {
  accessToken: string
  refreshToken: string
  expiresInSeconds: number
  candidate: CareerCandidateProfile
}

export interface CareerMessageResponse { message: string }

export type CareerCandidateDocument = {
  id: string
  documentType: string
  originalFileName: string
  contentType: string
  fileSizeBytes: number
  uploadedAt: string
}

export async function careersRegister(body: { email: string; password: string; firstName: string; lastName: string; phone?: string }) {
  return (await careersApi.post<CareerMessageResponse>('/auth/register', body)).data
}
export async function careersVerifyEmail(token: string) {
  return (await careersApi.post<CareerMessageResponse>('/auth/verify-email', { token })).data
}
export async function careersLogin(body: { email: string; password: string }) {
  return (await careersApi.post<CareerAuthResponse>('/auth/login', body)).data
}
export async function careersRefresh(refreshToken: string) {
  return (await careersApi.post<CareerAuthResponse>('/auth/refresh', { refreshToken })).data
}
export async function careersLogout(refreshToken?: string) {
  await careersApi.post('/auth/logout', refreshToken ? { refreshToken } : {})
}
export async function careersForgotPassword(email: string) {
  return (await careersApi.post<CareerMessageResponse>('/auth/forgot-password', { email })).data
}
export async function careersResetPassword(body: { token: string; newPassword: string }) {
  return (await careersApi.post<CareerMessageResponse>('/auth/reset-password', body)).data
}
export async function careersMe(accessToken: string) {
  return (await careersApi.get<CareerCandidateProfile>('/me', { headers: { Authorization: `Bearer ${accessToken}` } })).data
}
export async function careersUpdateMe(accessToken: string, body: { phone?: string | null; headline?: string | null; location?: string | null; bio?: string | null }) {
  return (await careersApi.put<CareerCandidateProfile>('/me', body, { headers: { Authorization: `Bearer ${accessToken}` } })).data
}
export async function careersListDocuments(accessToken: string) {
  return (await careersApi.get<CareerCandidateDocument[]>('/me/documents', { headers: { Authorization: `Bearer ${accessToken}` } })).data
}
export async function careersUploadDocument(accessToken: string, file: File, documentType = 'CV') {
  const form = new FormData()
  form.append('file', file)
  if (documentType) form.append('documentType', documentType)
  return (await careersApi.post<CareerCandidateDocument>('/me/documents', form, {
    headers: { Authorization: `Bearer ${accessToken}`, 'Content-Type': 'multipart/form-data' },
  })).data
}
export async function careersDownloadDocumentBlob(accessToken: string, documentId: string) {
  const res = await careersApi.get(`/me/documents/${documentId}/download`, {
    headers: { Authorization: `Bearer ${accessToken}` },
    responseType: 'blob',
  })
  return res.data as Blob
}
