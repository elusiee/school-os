import { apiRequest } from './mutator'
import type { AssetResponse } from './generated/model'

export interface ReportCardSignatorySettings {
  branchId: string | null
  headTeacherUserId: string | null
  headTeacherName: string | null
  title: string | null
  signatureMode: 'DEFAULT' | 'CUSTOM' | null
  signatureAssetId: string | null
  configurationVersion: number
  locked: boolean
  teacherSignatureMode: 'DEFAULT' | 'CUSTOM'
  teacherSignatureAssetId: string | null
  teacherConfigurationVersion: number
  schoolStampAssetId: string | null
  canManageTeacherSignature: boolean
  canManageHeadTeacherSignature: boolean
}

export const getMySignatorySettings = () =>
  apiRequest<ReportCardSignatorySettings>({ url: '/report-card/signatories/me', method: 'GET' })

export const getBranchSignatorySettings = (branchId: string) =>
  apiRequest<ReportCardSignatorySettings>({ url: '/report-card/signatories/branch/' + encodeURIComponent(branchId), method: 'GET' })

export const updateTeacherSignature = (signatureMode: 'DEFAULT' | 'CUSTOM', signatureAssetId?: string) =>
  apiRequest<ReportCardSignatorySettings>({ url: '/report-card/signatories/me/teacher-signature', method: 'PUT', data: { signatureMode, signatureAssetId } })

export const updateHeadTeacherSignature = (branchId: string, signatureMode: 'DEFAULT' | 'CUSTOM', signatureAssetId?: string) =>
  apiRequest<ReportCardSignatorySettings>({ url: '/report-card/signatories/branch/' + encodeURIComponent(branchId) + '/signature', method: 'PUT', data: { signatureMode, signatureAssetId } })

export const assignBranchHeadTeacher = (branchId: string, headTeacherUserId: string | null, title: string) =>
  apiRequest<ReportCardSignatorySettings>({ url: '/report-card/signatories/branch/' + encodeURIComponent(branchId), method: 'PUT', data: { headTeacherUserId, title } })

export const setBranchSignatoryLocked = (branchId: string, locked: boolean) =>
  apiRequest<ReportCardSignatorySettings>({ url: '/report-card/signatories/branch/' + encodeURIComponent(branchId) + '/' + (locked ? 'lock' : 'unlock'), method: 'POST' })

export const updateSchoolStamp = (assetId: string | null) =>
  apiRequest<{ assetId: string | null }>({ url: '/report-card/signatories/stamp', method: 'PUT', data: { assetId } })

export async function uploadReportCardImage(url: string, file: File): Promise<AssetResponse> {
  const form = new FormData()
  form.append('file', file)
  return apiRequest<AssetResponse>({ url, method: 'POST', data: form })
}

export const reportCardSignatoryAsset = (studentId: string, termId: string, assetId: string) =>
  apiRequest<Blob>({
    url: '/report-card/signatories/students/' + encodeURIComponent(studentId) + '/terms/' + encodeURIComponent(termId) + '/assets/' + encodeURIComponent(assetId),
    method: 'GET',
    responseType: 'blob',
  })
