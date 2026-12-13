import { api } from '@/lib/api/client'

export interface DiscoveryStartResponse {
  message: string
  expiresIn: number
}

export interface DiscoveryVerifyResponse {
  discoveryToken: string
  expiresIn: number
}

export interface DiscoveredSchool {
  schoolId: string
  schoolName: string
  schoolSlug: string
  logoUrl: string
  selectionToken: string
}

export interface DiscoverySchoolsResponse {
  schools: DiscoveredSchool[]
}

export interface DiscoverySelectResponse {
  schoolSlug: string
  schoolName: string
}

export async function startSchoolDiscovery(email: string, recaptchaToken?: string) {
  const res = await api.post<DiscoveryStartResponse>('/auth/school-discovery/start', {
    email,
    ...(recaptchaToken ? { recaptchaToken } : {}),
  })
  return res.data
}

export async function verifySchoolDiscoveryCode(email: string, code: string) {
  const res = await api.post<DiscoveryVerifyResponse>('/auth/school-discovery/verify', { email, code })
  return res.data
}

export async function listDiscoveredSchools(email: string, discoveryToken: string) {
  const res = await api.post<DiscoverySchoolsResponse>(
    '/auth/school-discovery/schools',
    { email },
    { headers: { 'X-Discovery-Token': discoveryToken } },
  )
  return res.data
}

export async function selectDiscoveredSchool(email: string, schoolId: string, selectionToken: string) {
  const res = await api.post<DiscoverySelectResponse>('/auth/school-discovery/select', {
    email,
    schoolId,
    selectionToken,
  })
  return res.data
}
