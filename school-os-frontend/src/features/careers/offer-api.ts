import { api } from '@/lib/api/client'

export type CareerOfferStatus = 'DRAFT' | 'SENT' | 'ACCEPTED' | 'DECLINED' | 'REVOKED' | 'EXPIRED'

export type CareerOffer = {
  id: string
  applicationId: string
  vacancyId: string
  vacancyTitle?: string | null
  status: CareerOfferStatus | string
  roleTitleSnapshot: string
  employmentType: string
  compensationAmount: number | string
  currency: string
  paymentFrequency: string
  proposedStartDate: string
  expiryDate: string
  candidateTerms: string
  internalNotes?: string | null
  sentAt?: string | null
  respondedAt?: string | null
  acceptedAt?: string | null
  declinedAt?: string | null
  revokedAt?: string | null
  expiryProcessedAt?: string | null
  createdAt: string
  updatedAt: string
}

export type CareerOfferHistory = {
  id: string
  fromStatus?: string | null
  toStatus: string
  changedByUserId?: string | null
  note?: string | null
  changedAt: string
}

export const recruitmentOfferApi = {
  listByApplication: (applicationId: string) =>
    api.get<CareerOffer[]>(`/careers/recruitment/applications/${applicationId}/offers`).then((r) => r.data),
  createDraft: (applicationId: string, body: Record<string, unknown>) =>
    api.post<CareerOffer>(`/careers/recruitment/applications/${applicationId}/offers`, body).then((r) => r.data),
  updateDraft: (offerId: string, body: Record<string, unknown>) =>
    api.put<CareerOffer>(`/careers/recruitment/offers/${offerId}`, body).then((r) => r.data),
  send: (offerId: string) => api.post<CareerOffer>(`/careers/recruitment/offers/${offerId}/send`).then((r) => r.data),
  revoke: (offerId: string, note?: string) =>
    api.post<CareerOffer>(`/careers/recruitment/offers/${offerId}/revoke`, note ? { note } : {}).then((r) => r.data),
  history: (offerId: string) => api.get<CareerOfferHistory[]>(`/careers/recruitment/offers/${offerId}/history`).then((r) => r.data),
}

export const candidateOfferApi = {
  listMine: () => api.get<CareerOffer[]>('/api/v1/careers/me/offers').then((r) => r.data),
  accept: (offerId: string) => api.post<CareerOffer>(`/api/v1/careers/me/offers/${offerId}/accept`).then((r) => r.data),
  decline: (offerId: string) => api.post<CareerOffer>(`/api/v1/careers/me/offers/${offerId}/decline`).then((r) => r.data),
}
