import { api } from '@/lib/api/client'

export type OnboardingHandoffStatus = 'PENDING' | 'IN_PROGRESS' | 'READY_FOR_APPROVAL' | 'APPROVED' | 'CANCELLED'
export type OnboardingItemStatus = 'PENDING' | 'IN_PROGRESS' | 'COMPLETED' | 'WAIVED'

export type OnboardingHandoff = {
  id: string
  organizationId: string
  branchId?: string | null
  offerId: string
  applicationId: string
  candidateId: string
  templateId: string
  templateVersionId: string
  status: OnboardingHandoffStatus | string
  snapshotRoleTitle: string
  snapshotEmploymentType: string
  snapshotCompensationAmount: number | string
  snapshotCurrency: string
  snapshotPaymentFrequency: string
  snapshotProposedStartDate: string
  snapshotCandidateTerms: string
  cancelledReason?: string | null
  cancelledAt?: string | null
  cancelledByUserId?: string | null
  approvedAt?: string | null
  approvedByUserId?: string | null
  approvalNotes?: string | null
  createdAt: string
  updatedAt: string
}

export type OnboardingHandoffCategory = {
  id: string
  handoffId: string
  organizationId: string
  templateCategoryId?: string | null
  name: string
  sortOrder: number
}

export type OnboardingHandoffItem = {
  id: string
  handoffId: string
  categoryId: string
  organizationId: string
  templateItemId?: string | null
  title: string
  description?: string | null
  required: boolean
  sortOrder: number
  status: OnboardingItemStatus | string
  completedAt?: string | null
  completedByUserId?: string | null
  waivedAt?: string | null
  waivedByUserId?: string | null
  waiveReason?: string | null
}

export type OnboardingEvidence = {
  id: string
  organizationId: string
  handoffId: string
  handoffItemId?: string | null
  candidateDocumentId?: string | null
  storageKey?: string | null
  originalFileName?: string | null
  contentType?: string | null
  fileSizeBytes?: number | null
  uploadedByUserId?: string | null
  uploadedAt: string
  verifiedAt?: string | null
  verifiedByUserId?: string | null
  verificationNote?: string | null
  supersededAt?: string | null
  supersededByUserId?: string | null
  supersededReason?: string | null
}

export type OnboardingTemplate = {
  id: string
  organizationId: string
  name: string
  archived: boolean
  createdAt: string
  updatedAt: string
}

export type OnboardingTemplateVersion = {
  id: string
  versionNumber: number
  status: string
  createdAt: string
  publishedAt?: string | null
}

export type OnboardingTemplateCategory = {
  id: string
  templateVersion?: { id: string } | string
  organization?: { id: string } | string
  name: string
  sortOrder: number
}

export type OnboardingTemplateItem = {
  id: string
  category?: { id: string } | string
  organization?: { id: string } | string
  title: string
  description?: string | null
  required: boolean
  sortOrder: number
  archived: boolean
}

export type OnboardingTemplateVersionDetail = {
  version: OnboardingTemplateVersion
  categories: Array<{ category: OnboardingTemplateCategory; items: OnboardingTemplateItem[] }>
}

export type AuditLogEntry = {
  id: string
  action: string
  entityType: string
  entityId?: string | null
  details?: string | null
  createdAt: string
  actorId?: string | null
}

export const onboardingApi = {
  listHandoffs: () => api.get<OnboardingHandoff[]>('/careers/onboarding').then((r) => r.data),
  getHandoff: (id: string) => api.get<{ handoff: OnboardingHandoff; items: OnboardingHandoffItem[]; categories: OnboardingHandoffCategory[] }>(`/careers/onboarding/${id}`).then((r) => r.data),
  setItemStatus: (handoffId: string, itemId: string, status: string) =>
    api.post<OnboardingHandoffItem>(`/careers/onboarding/${handoffId}/items/${itemId}/status`, { status }).then((r) => r.data),
  waiveItem: (handoffId: string, itemId: string, reason: string) =>
    api.post<OnboardingHandoffItem>(`/careers/onboarding/${handoffId}/items/${itemId}/waive`, { reason }).then((r) => r.data),
  cancelHandoff: (handoffId: string, reason: string) =>
    api.post<OnboardingHandoff>(`/careers/onboarding/${handoffId}/cancel`, { reason }).then((r) => r.data),
  approveHandoff: (handoffId: string, notes?: string) =>
    api.post<OnboardingHandoff>(`/careers/onboarding/${handoffId}/approve`, notes ? { notes } : {}).then((r) => r.data),
  listEvidence: (handoffId: string) => api.get<OnboardingEvidence[]>(`/careers/onboarding/${handoffId}/evidence`).then((r) => r.data),
  uploadEvidence: (handoffId: string, file: File, itemId?: string) => {
    const fd = new FormData()
    fd.append('file', file)
    const qs = itemId ? `?itemId=${encodeURIComponent(itemId)}` : ''
    return api.post<OnboardingEvidence>(`/careers/onboarding/${handoffId}/evidence${qs}`, fd, { headers: { 'Content-Type': 'multipart/form-data' } }).then((r) => r.data)
  },
  deleteEvidence: (handoffId: string, evidenceId: string) => api.delete(`/careers/onboarding/${handoffId}/evidence/${evidenceId}`).then((r) => r.data),
  replaceEvidence: (handoffId: string, evidenceId: string, file: File, reason?: string) => {
    const fd = new FormData()
    fd.append('file', file)
    if (reason) fd.append('reason', reason)
    return api.post<OnboardingEvidence>(`/careers/onboarding/${handoffId}/evidence/${evidenceId}/replace`, fd, { headers: { 'Content-Type': 'multipart/form-data' } }).then((r) => r.data)
  },
  downloadEvidenceUrl: (handoffId: string, evidenceId: string) => `/careers/onboarding/${handoffId}/evidence/${evidenceId}/download`,
  verifyEvidence: (handoffId: string, evidenceId: string, note?: string) =>
    api.post<OnboardingEvidence>(`/careers/onboarding/${handoffId}/evidence/${evidenceId}/verify`, note ? { note } : {}).then((r) => r.data),
  listHistory: (handoffId: string) => api.get<AuditLogEntry[]>(`/careers/onboarding/${handoffId}/history`).then((r) => r.data),
  listTemplates: () => api.get<OnboardingTemplate[]>('/careers/onboarding/templates').then((r) => r.data),
  getTemplate: (id: string) => api.get<OnboardingTemplate>(`/careers/onboarding/templates/${id}`).then((r) => r.data),
  listTemplateVersions: (templateId: string) => api.get<OnboardingTemplateVersion[]>(`/careers/onboarding/templates/${templateId}/versions`).then((r) => r.data),
  getTemplateVersionDetail: (templateId: string, versionId: string) => api.get<OnboardingTemplateVersionDetail>(`/careers/onboarding/templates/${templateId}/versions/${versionId}`).then((r) => r.data),
  createTemplate: (body: { name: string }) => api.post<OnboardingTemplate>('/careers/onboarding/templates', body).then((r) => r.data),
  updateTemplate: (id: string, body: { name?: string; archived?: boolean }) => api.put<OnboardingTemplate>(`/careers/onboarding/templates/${id}`, body).then((r) => r.data),
  createDraftTemplate: (id: string) => api.post(`/careers/onboarding/templates/${id}/draft`).then((r) => r.data),
  publishTemplate: (id: string) => api.post(`/careers/onboarding/templates/${id}/publish`).then((r) => r.data),
  addCategory: (templateId: string, body: { name?: string; sortOrder?: number }) => api.post(`/careers/onboarding/templates/${templateId}/categories`, body).then((r) => r.data),
  updateCategory: (templateId: string, categoryId: string, body: { name?: string; sortOrder?: number }) => api.put(`/careers/onboarding/templates/${templateId}/categories/${categoryId}`, body).then((r) => r.data),
  deleteCategory: (templateId: string, categoryId: string) => api.delete(`/careers/onboarding/templates/${templateId}/categories/${categoryId}`).then((r) => r.data),
  reorderCategories: (templateId: string, orderedIds: string[]) =>
    api.put(`/careers/onboarding/templates/${templateId}/categories/reorder`, { orderedIds }).then((r) => r.data),
  addItem: (templateId: string, categoryId: string, body: { title?: string; description?: string; required?: boolean; sortOrder?: number; archived?: boolean }) => api.post(`/careers/onboarding/templates/${templateId}/categories/${categoryId}/items`, body).then((r) => r.data),
  updateItem: (templateId: string, itemId: string, body: { title?: string; description?: string; required?: boolean; sortOrder?: number; archived?: boolean }) => api.put(`/careers/onboarding/templates/${templateId}/items/${itemId}`, body).then((r) => r.data),
  reorderItems: (templateId: string, categoryId: string, orderedIds: string[]) =>
    api.put(`/careers/onboarding/templates/${templateId}/categories/${categoryId}/items/reorder`, { orderedIds }).then((r) => r.data),
}
