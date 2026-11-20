import { apiRequest } from './mutator'
import type { OrganizationResponse } from './generated/model'

export interface TenantExportSummary {
  id: string
  status: string
  requestedByEmail?: string | null
  sizeBytes?: number | null
  sha256?: string | null
  failureReason?: string | null
  createdAt?: string | null
  startedAt?: string | null
  readyAt?: string | null
  expiresAt?: string | null
  downloadedAt?: string | null
  downloadCount?: number | null
  downloadable: boolean
}

export interface DeletionRequestPayload {
  confirmSlug: string
  reason?: string
  password: string
  code?: string
}

export const tenantLifecycleExportsKey = ['tenant-lifecycle', 'exports'] as const

export const listTenantExports = () =>
  apiRequest<TenantExportSummary[]>({ url: '/organizations/me/exports', method: 'GET' })

export const requestTenantExport = () =>
  apiRequest<TenantExportSummary>({ url: '/organizations/me/exports', method: 'POST' })

export const downloadTenantExport = (exportId: string) =>
  apiRequest<Blob>({ url: `/organizations/me/exports/${encodeURIComponent(exportId)}/download`, method: 'GET', responseType: 'blob' as const })

export const requestTenantDeletion = (payload: DeletionRequestPayload) =>
  apiRequest<OrganizationResponse>({ url: '/organizations/me/deletion-request', method: 'POST', data: payload })

export const cancelTenantDeletion = () =>
  apiRequest<OrganizationResponse>({ url: '/organizations/me/deletion-cancel', method: 'POST' })
