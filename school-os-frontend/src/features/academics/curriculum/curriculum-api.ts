import { apiRequest } from '@/lib/api/mutator'
import type { CurriculumProgressStatus } from './curriculum-types'

export interface CurriculumScheme {
  id: string
  revisionId: string
  revisionNumber: number
  status: 'DRAFT' | 'PUBLISHED' | 'SUPERSEDED'
  academicSessionId: string
  termId: string
  classId: string
  subjectId: string
  publishedAt?: string | null
  weeks: CurriculumWeek[]
}

export interface CurriculumWeek {
  id?: string
  order?: number
  label: string
  description?: string | null
  topics: CurriculumTopic[]
}

export interface CurriculumTopic {
  id?: string
  order?: number
  title: string
  description?: string | null
  teachingNotes?: string | null
  subtopics: CurriculumSubtopic[]
}

export interface CurriculumSubtopic {
  id?: string
  order?: number
  title: string
  description?: string | null
  teachingNotes?: string | null
}

export interface CurriculumProgress {
  itemId: string
  sectionId: string
  status: CurriculumProgressStatus
  note?: string | null
  version: number
  updatedBy?: string | null
  updatedAt?: string | null
}

export interface CurriculumProgressHistory {
  sectionId: string
  itemId: string
  previousStatus: CurriculumProgressStatus
  newStatus: CurriculumProgressStatus
  note?: string | null
  changedBy: string
  createdAt: string
}

export interface CurriculumTeachingSection {
  id: string
  name: string
}

export interface ParentCurriculum {
  studentName: string
  academicSessionName?: string | null
  termName?: string | null
  className?: string | null
  sectionName?: string | null
  schemes: ParentCurriculumScheme[]
}

export interface ParentCurriculumScheme {
  termName?: string | null
  subjectName: string
  publishedAt?: string | null
  lastUpdatedAt?: string | null
  coverage: {
    totalItems: number
    notStartedItems: number
    inProgressItems: number
    pendingItems: number
    completedItems: number
  }
  weeks: Array<{
    order: number
    label: string
    description?: string | null
    topics: Array<{
      order: number
      title: string
      description?: string | null
      progress: CurriculumProgressStatus
      lastUpdatedAt?: string | null
      subtopics: Array<{
        order: number
        title: string
        description?: string | null
        progress: CurriculumProgressStatus
        lastUpdatedAt?: string | null
      }>
    }>
  }>
}

export const curriculumKeys = {
  schemesBase: () => ['curriculum-schemes'] as const,
  schemes: (filters: Record<string, string | undefined> = {}) => ['curriculum-schemes', filters] as const,
  publishedSchemes: (filters: Record<string, string | undefined> = {}) =>
    ['curriculum-schemes', 'published', filters] as const,
  scheme: (id: string) => ['curriculum-scheme', id] as const,
  teachingSections: (schemeId: string) => ['curriculum-teaching-sections', schemeId] as const,
  progress: (schemeId: string, sectionId: string) => ['curriculum-progress', schemeId, sectionId] as const,
  progressHistory: (schemeId: string, sectionId: string, itemId: string) =>
    ['curriculum-progress-history', schemeId, sectionId, itemId] as const,
  parentSchemes: (studentId: string) => ['parent-curriculum-schemes', studentId] as const,
}

export const listCurriculumSchemes = (filters: Record<string, string | undefined> = {}) =>
  apiRequest<CurriculumScheme[]>({ url: '/curriculum/schemes', method: 'GET', params: filters })

export const listPublishedCurriculumSchemes = (filters: Record<string, string | undefined> = {}) =>
  apiRequest<CurriculumScheme[]>({
    url: '/curriculum/schemes',
    method: 'GET',
    params: { ...filters, publishedOnly: 'true' },
  })

export const getCurriculumScheme = (id: string) =>
  apiRequest<CurriculumScheme>({ url: `/curriculum/schemes/${id}`, method: 'GET' })

export const createCurriculumScheme = (data: {
  academicSessionId: string
  termId: string
  classId: string
  subjectId: string
  weeks: CurriculumWeek[]
}) => apiRequest<CurriculumScheme>({ url: '/curriculum/schemes', method: 'POST', data })

export const updateCurriculumDraft = (id: string, data: { weeks: CurriculumWeek[] }) =>
  apiRequest<CurriculumScheme>({ url: `/curriculum/schemes/${id}/draft`, method: 'PUT', data })

export const startCurriculumRevision = (id: string) =>
  apiRequest<CurriculumScheme>({ url: `/curriculum/schemes/${id}/revisions`, method: 'POST' })

export const publishCurriculumScheme = (id: string) =>
  apiRequest<CurriculumScheme>({ url: `/curriculum/schemes/${id}/publish`, method: 'POST' })

export const archiveCurriculumScheme = (id: string) =>
  apiRequest<void>({ url: `/curriculum/schemes/${id}/archive`, method: 'POST' })

export const getCurriculumProgress = (schemeId: string, sectionId: string) =>
  apiRequest<CurriculumProgress[]>({
    url: `/curriculum/schemes/${schemeId}/sections/${sectionId}/progress`,
    method: 'GET',
  })

export const listCurriculumTeachingSections = (schemeId: string) =>
  apiRequest<CurriculumTeachingSection[]>({
    url: `/curriculum/schemes/${schemeId}/sections`,
    method: 'GET',
  })

export const getCurriculumProgressHistory = (schemeId: string, sectionId: string, itemId: string) =>
  apiRequest<CurriculumProgressHistory[]>({
    url: `/curriculum/schemes/${schemeId}/sections/${sectionId}/items/${itemId}/history`,
    method: 'GET',
  })

export const updateCurriculumProgress = (
  schemeId: string,
  sectionId: string,
  itemId: string,
  data: { status: CurriculumProgressStatus; expectedVersion: number; note?: string },
) => apiRequest<CurriculumProgress>({
  url: `/curriculum/schemes/${schemeId}/sections/${sectionId}/items/${itemId}/progress`,
  method: 'PUT',
  data,
})

export const getParentCurriculumSchemes = (studentId: string) =>
  apiRequest<ParentCurriculum>({
    url: '/parent-portal/curriculum/schemes',
    method: 'GET',
    params: { studentId },
  })
