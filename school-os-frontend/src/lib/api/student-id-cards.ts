import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { apiRequest } from './mutator'

export interface StudentIdCardConfig {
  layout: 'CLASSIC' | 'COMPACT'
  primaryColor: string
  accentColor: string
  showBranch: boolean
  showClass: boolean
  returnInstructions: string
}

export interface StudentIdCardIssue {
  studentProfileId: string
  token: string
  cardVersion: number
  issuedAt: string
  studentName: string
  admissionNumber: string
  branchName?: string | null
  classSectionName?: string | null
  profilePhotoUrl?: string | null
  schoolName: string
  schoolAddress?: string | null
  schoolPhone?: string | null
  schoolEmail?: string | null
  schoolLogoAssetId?: string | null
  classTeacherName?: string | null
  teacherSignatureMode?: 'DEFAULT' | 'CUSTOM' | null
  teacherSignatureAssetId?: string | null
  headTeacherName?: string | null
  headTeacherTitle?: string | null
  headTeacherSignatureMode?: 'DEFAULT' | 'CUSTOM' | null
  headTeacherSignatureAssetId?: string | null
  schoolStampAssetId?: string | null
  config: StudentIdCardConfig
}

export interface StudentIdCardStatus {
  active: boolean
  cardVersion?: number | null
  issuedAt?: string | null
}

export interface StudentIdCardScan {
  studentProfileId: string
  firstName: string
  lastName: string
  admissionNumber: string
  branchName?: string | null
  classSectionName?: string | null
  profilePhotoUrl?: string | null
  currentlyOnCampus: boolean
  pickupVerificationRequired: boolean
}

export const DEFAULT_STUDENT_ID_CARD_CONFIG: StudentIdCardConfig = {
  layout: 'CLASSIC',
  primaryColor: '#164E63',
  accentColor: '#38BDF8',
  showBranch: true,
  showClass: true,
  returnInstructions: 'If found, please return this card to the school office.',
}

const CARD_KEYS = {
  status: (studentId: string) => ['student-id-card', 'status', studentId] as const,
  settings: ['student-id-card', 'settings'] as const,
  photo: (studentId: string) => ['student-profile-photo', studentId] as const,
}

export const getStudentIdCardStatus = (studentId: string) =>
  apiRequest<StudentIdCardStatus>({ url: `/gate/student-cards/students/${encodeURIComponent(studentId)}`, method: 'GET' })

export const issueStudentIdCard = (studentId: string) =>
  apiRequest<StudentIdCardIssue>({ url: `/gate/student-cards/students/${encodeURIComponent(studentId)}/issue`, method: 'POST' })

export const viewStudentIdCard = (studentId: string) =>
  apiRequest<StudentIdCardIssue>({ url: `/gate/student-cards/students/${encodeURIComponent(studentId)}/view`, method: 'GET' })

export const getStudentIdCardAsset = (studentId: string, assetId: string) =>
  apiRequest<Blob>({
    url: `/gate/student-cards/students/${encodeURIComponent(studentId)}/assets/${encodeURIComponent(assetId)}`,
    method: 'GET',
    responseType: 'blob',
  })

export const revokeStudentIdCard = (studentId: string) =>
  apiRequest<{ revoked: boolean }>({ url: `/gate/student-cards/students/${encodeURIComponent(studentId)}/revoke`, method: 'POST' })

export const scanStudentIdCard = (token: string) =>
  apiRequest<StudentIdCardScan>({ url: '/gate/student-cards/scan', method: 'POST', data: { token } })

export const getStudentIdCardConfig = () =>
  apiRequest<StudentIdCardConfig>({ url: '/gate/student-cards/settings', method: 'GET' })

export const updateStudentIdCardConfig = (data: StudentIdCardConfig) =>
  apiRequest<StudentIdCardConfig>({ url: '/gate/student-cards/settings', method: 'PUT', data })

export const getStudentProfilePhoto = (studentId: string) =>
  apiRequest<Blob>({ url: `/students/${encodeURIComponent(studentId)}/photo`, method: 'GET', responseType: 'blob' })

export const uploadStudentProfilePhoto = (studentId: string, file: File) => {
  const data = new FormData()
  data.append('file', file)
  return apiRequest<unknown>({ url: `/students/${encodeURIComponent(studentId)}/photo`, method: 'POST', data })
}

export const removeStudentProfilePhoto = (studentId: string) =>
  apiRequest<unknown>({ url: `/students/${encodeURIComponent(studentId)}/photo`, method: 'DELETE' })

export const useGetStudentIdCardStatus = (studentId: string, enabled = true) =>
  useQuery({ queryKey: CARD_KEYS.status(studentId), queryFn: () => getStudentIdCardStatus(studentId), enabled: enabled && !!studentId })

export const useIssueStudentIdCard = (studentId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: () => issueStudentIdCard(studentId),
    onSuccess: () => qc.invalidateQueries({ queryKey: CARD_KEYS.status(studentId) }),
  })
}

export const useViewStudentIdCard = (studentId: string) =>
  useMutation({ mutationFn: () => viewStudentIdCard(studentId) })

export const useRevokeStudentIdCard = (studentId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: () => revokeStudentIdCard(studentId),
    onSuccess: () => qc.invalidateQueries({ queryKey: CARD_KEYS.status(studentId) }),
  })
}

export const useScanStudentIdCard = () => useMutation({ mutationFn: (token: string) => scanStudentIdCard(token) })

export const useGetStudentIdCardConfig = (enabled = true) =>
  useQuery({ queryKey: CARD_KEYS.settings, queryFn: getStudentIdCardConfig, enabled })

export const useUpdateStudentIdCardConfig = () => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: updateStudentIdCardConfig,
    onSuccess: (config) => qc.setQueryData(CARD_KEYS.settings, config),
  })
}

export const useGetStudentProfilePhoto = (studentId: string, enabled = true) =>
  useQuery({
    queryKey: CARD_KEYS.photo(studentId),
    queryFn: () => getStudentProfilePhoto(studentId),
    enabled: enabled && !!studentId,
    staleTime: 60_000,
  })

export const useUploadStudentProfilePhoto = (studentId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: (file: File) => uploadStudentProfilePhoto(studentId, file),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: CARD_KEYS.photo(studentId) })
      qc.invalidateQueries({ queryKey: ['/students'] })
    },
  })
}

export const useRemoveStudentProfilePhoto = (studentId: string) => {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: () => removeStudentProfilePhoto(studentId),
    onSuccess: () => {
      qc.removeQueries({ queryKey: CARD_KEYS.photo(studentId) })
      qc.invalidateQueries({ queryKey: ['/students'] })
    },
  })
}
