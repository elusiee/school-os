import { apiRequest } from './mutator'

/**
 * Assignment Management & Tracking endpoints. Hand-written for the same reason as
 * `two-factor.ts`: the committed OpenAPI export predates this feature.
 * `scripts/prepare-openapi.mjs` carries the matching PENDING contract change, so a future
 * full regeneration will produce generated hooks that can replace this module.
 */

export type AssignmentType = 'HOMEWORK' | 'CLASSWORK' | 'PROJECT' | 'HOLIDAY_PROJECT' | 'RESEARCH' | 'REVISION' | 'OTHER'
export type AssignmentAudience = 'SCHOOL' | 'BRANCH' | 'CLASS' | 'CLASS_SECTION' | 'SUBJECT' | 'CLASS_SECTIONS' | 'STUDENTS'
export type AssignmentStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'
export type TrackingStatus = 'PENDING' | 'SUBMITTED'

export interface PageMeta { size: number; number: number; totalElements: number; totalPages: number }
export interface Paged<T> { content: T[]; page: PageMeta }

export interface AssignmentSummary {
  id: string
  title: string
  assignmentType: AssignmentType
  audience: AssignmentAudience
  status: AssignmentStatus
  subjectName?: string | null
  branchName?: string | null
  createdByName?: string | null
  assignedDate: string
  dueDate?: string | null
  allottedMarks?: number | null
  recipientCount: number
  submittedCount: number
  publishedAt?: string | null
  createdAt: string
}

export interface AssignmentTarget {
  id: string
  targetType: string
  targetId: string
  targetLabel: string
}

export interface AssignmentAttachment {
  assetId: string
  fileName: string
  contentType: string
  sizeBytes: number
}

export interface AssignmentDetail {
  id: string
  title: string
  description?: string | null
  assignmentType: AssignmentType
  audience: AssignmentAudience
  status: AssignmentStatus
  academicSessionId: string
  academicSessionName: string
  subjectId?: string | null
  subjectName?: string | null
  branchId?: string | null
  branchName?: string | null
  createdByName?: string | null
  assignedDate: string
  dueDate?: string | null
  allottedMarks?: number | null
  publishedAt?: string | null
  recipientCount: number
  targets: AssignmentTarget[]
  attachments: AssignmentAttachment[]
}

export interface AssignmentFormValues {
  title: string
  description?: string
  assignmentType: AssignmentType
  audience: AssignmentAudience
  branchId?: string
  classId?: string
  classSectionIds?: string[]
  subjectId?: string
  studentIds?: string[]
  academicSessionId: string
  assignedDate: string
  dueDate?: string
  allottedMarks?: number
  attachmentAssetIds?: string[]
}

export interface RosterEntry {
  studentProfileId: string
  admissionNumber?: string | null
  firstName: string
  lastName: string
  classSectionName?: string | null
  status: TrackingStatus
  awardedScore?: number | null
  feedback?: string | null
  recordedBy?: string | null
  recordedByName?: string | null
  recordedAt?: string | null
}

export interface AssignmentStats {
  total: number
  submitted: number
  pending: number
  completionPercentage: number
  averageAwardedScore?: number | null
}

export interface AssignmentOverview {
  total: number
  drafts: number
  published: number
  archived: number
  recipients: number
  submitted: number
  pending: number
}

export interface ParentAssignment {
  id: string
  title: string
  description?: string | null
  assignmentType: AssignmentType
  subjectName?: string | null
  issuerName?: string | null
  assignedDate: string
  dueDate?: string | null
  allottedMarks?: number | null
  status: AssignmentStatus
  completionStatus: TrackingStatus
  awardedScore?: number | null
  feedback?: string | null
  recordedAt?: string | null
  studentProfileId: string
  attachments: AssignmentAttachment[]
}

export const assignmentKeys = {
  all: ['assignments'] as const,
  list: (params: Record<string, unknown>) => ['assignments', 'list', params] as const,
  detail: (id: string) => ['assignments', 'detail', id] as const,
  roster: (id: string, params: Record<string, unknown>) => ['assignments', 'roster', id, params] as const,
  stats: (id: string) => ['assignments', 'stats', id] as const,
  overview: ['assignments', 'overview'] as const,
  parent: (childId: string) => ['assignments', 'parent', childId] as const,
}

export interface AssignmentListParams {
  page?: number
  size?: number
  status?: AssignmentStatus
  type?: AssignmentType
  audience?: AssignmentAudience
  academicSessionId?: string
  search?: string
  includeArchived?: boolean
}

export const listAssignments = (params: AssignmentListParams = {}) =>
  apiRequest<Paged<AssignmentSummary>>({ url: '/assignments', method: 'GET', params })

export const getAssignment = (id: string) =>
  apiRequest<AssignmentDetail>({ url: `/assignments/${id}`, method: 'GET' })

export const createAssignment = (data: AssignmentFormValues) =>
  apiRequest<AssignmentDetail>({ url: '/assignments', method: 'POST', data })

export const updateAssignment = (id: string, data: AssignmentFormValues) =>
  apiRequest<AssignmentDetail>({ url: `/assignments/${id}`, method: 'PUT', data })

export const publishAssignment = (id: string) =>
  apiRequest<AssignmentDetail>({ url: `/assignments/${id}/publish`, method: 'POST' })

export const archiveAssignment = (id: string) =>
  apiRequest<void>({ url: `/assignments/${id}/archive`, method: 'POST' })

export interface RosterParams { page?: number; size?: number; status?: TrackingStatus; search?: string }

export const getAssignmentRoster = (id: string, params: RosterParams = {}) =>
  apiRequest<Paged<RosterEntry>>({ url: `/assignments/${id}/roster`, method: 'GET', params })

export const getAssignmentStats = (id: string) =>
  apiRequest<AssignmentStats>({ url: `/assignments/${id}/stats`, method: 'GET' })

export const recordCompletion = (id: string, studentId: string, data: {
  status: TrackingStatus; awardedScore?: number | null; feedback?: string | null
}) => apiRequest<RosterEntry>({ url: `/assignments/${id}/tracking/${studentId}`, method: 'PATCH', data })

export const getAssignmentOverview = () =>
  apiRequest<AssignmentOverview>({ url: '/assignments/reports/overview', method: 'GET' })

export const listParentAssignments = (childStudentProfileId: string) =>
  apiRequest<ParentAssignment[]>({ url: '/parents/me/assignments', method: 'GET', params: { childStudentProfileId } })

export const getParentAssignment = (childStudentProfileId: string, assignmentId: string) =>
  apiRequest<ParentAssignment>({ url: `/parents/me/assignments/${assignmentId}`, method: 'GET', params: { childStudentProfileId } })

export const ASSIGNMENT_TYPES: AssignmentType[] = ['HOMEWORK', 'CLASSWORK', 'PROJECT', 'HOLIDAY_PROJECT', 'RESEARCH', 'REVISION', 'OTHER']
export const ASSIGNMENT_AUDIENCES: AssignmentAudience[] = ['SCHOOL', 'BRANCH', 'CLASS', 'CLASS_SECTION', 'SUBJECT', 'CLASS_SECTIONS', 'STUDENTS']

export const typeLabel = (type: string) => type.replaceAll('_', ' ').toLowerCase().replace(/^./, (c) => c.toUpperCase())
export const audienceLabel = (audience: string) => typeLabel(audience)
