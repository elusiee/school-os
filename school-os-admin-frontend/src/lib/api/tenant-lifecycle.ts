import { adminApiRequest } from './mutator'
import type { PlatformOrganizationDetailResponse } from './generated/model'

export interface AdminTenantExportSummary {
  id: string
  organizationId: string
  organizationName: string
  organizationSlug: string
  kind: string
  status: string
  requestedByEmail?: string | null
  sizeBytes?: number | null
  sha256?: string | null
  failureReason?: string | null
  createdAt?: string | null
  readyAt?: string | null
  expiresAt?: string | null
  downloadable: boolean
}

export interface AdminTenantArchiveSummary {
  id: string
  organizationId: string
  organizationName: string
  organizationSlug: string
  status: string
  sizeBytes?: number | null
  createdAt?: string | null
  purgedAt?: string | null
  slugReservedUntil?: string | null
}

export interface AdminDeletionRequestPayload {
  confirmSlug: string
  reason?: string
  password: string
  code?: string
}

export interface AdminRestoreRequest {
  targetSlug?: string
  reason?: string
}

export interface AdminPurgeResponse {
  organizationId: string
  organizationSlug: string
  purgedAt: string
  rowsDeleted: number
}

export const adminTenantLifecycleExportsKey = ['admin-tenant-lifecycle', 'exports'] as const
export const adminTenantLifecycleArchivesKey = ['admin-tenant-lifecycle', 'archives'] as const

export const listAdminTenantExports = (organizationId: string) =>
  adminApiRequest<AdminTenantExportSummary[]>({ url: `/organizations/${encodeURIComponent(organizationId)}/exports`, method: 'GET' })

export const requestAdminTenantExport = (organizationId: string) =>
  adminApiRequest<AdminTenantExportSummary>({ url: `/organizations/${encodeURIComponent(organizationId)}/exports`, method: 'POST' })

export const downloadAdminTenantExport = (organizationId: string, exportId: string) =>
  adminApiRequest<Blob>({ url: `/organizations/${encodeURIComponent(organizationId)}/exports/${encodeURIComponent(exportId)}/download`, method: 'GET', responseType: 'blob' as const })

export const requestAdminTenantDeletion = (organizationId: string, payload: AdminDeletionRequestPayload) =>
  adminApiRequest<PlatformOrganizationDetailResponse>({ url: `/organizations/${encodeURIComponent(organizationId)}/deletion-request`, method: 'POST', data: payload })

export const cancelAdminTenantDeletion = (organizationId: string) =>
  adminApiRequest<PlatformOrganizationDetailResponse>({ url: `/organizations/${encodeURIComponent(organizationId)}/deletion-cancel`, method: 'POST' })

export const forcePurgeAdminTenant = (organizationId: string, payload: AdminDeletionRequestPayload) =>
  adminApiRequest<AdminPurgeResponse>({ url: `/organizations/${encodeURIComponent(organizationId)}/purge`, method: 'POST', data: payload })

export const listAdminTenantArchives = () =>
  adminApiRequest<AdminTenantArchiveSummary[]>({ url: '/organizations/archives', method: 'GET' })

export const restoreAdminTenantArchive = (exportId: string, payload: AdminRestoreRequest) =>
  adminApiRequest<{ organizationId: string; organizationSlug: string; restoredAt: string }>({ url: `/organizations/archives/${encodeURIComponent(exportId)}/restore`, method: 'POST', data: payload })

export const importAdminTenantArchive = (file: File, confirmSlug: string, password: string, code?: string) => {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('confirmSlug', confirmSlug)
  formData.append('password', password)
  if (code) formData.append('code', code)
  return adminApiRequest<{ organizationId: string; organizationSlug: string; restoredAt: string }>({ url: '/organizations/archives/import', method: 'POST', data: formData, headers: { 'Content-Type': 'multipart/form-data' } })
}

export const deleteAdminTenantArchive = (exportId: string) =>
  adminApiRequest<void>({ url: `/organizations/archives/${encodeURIComponent(exportId)}`, method: 'DELETE' })
