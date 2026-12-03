import { apiRequest } from './mutator'
import type { ReportCardResponse } from './generated/model'

export type TemplateSummary = {
  id: string
  name: string
  description?: string | null
  builtInKey?: string | null
  baseKey?: string | null
  active: boolean
  draftVersionNumber: number
  activeVersionNumber: number
  createdAt: string
  updatedAt: string
}

export type VersionSummary = { id: string; versionNumber: number; status: string; publishedAt?: string | null }

export type ReportCardConfig = {
  pageSize: 'A4' | 'LETTER'
  orientation: 'PORTRAIT' | 'LANDSCAPE'
  margin: 'COMPACT' | 'NORMAL' | 'WIDE'
  sectionSpacing: 'COMPACT' | 'NORMAL' | 'SPACIOUS'
  layoutPreset: 'COMPACT' | 'COMFORTABLE' | 'SPACIOUS'
  font: 'INTER' | 'BRICOLAGE' | 'SERIF'
  fontSize: 'SMALL' | 'NORMAL' | 'LARGE'
  headerStyle: 'BANNER' | 'MINIMAL' | 'CENTERED'
  footerStyle: 'SIMPLE' | 'DETAILED' | 'NONE'
  tableStyle: 'PLAIN' | 'STRIPED' | 'BORDERED'
  borderStyle: 'NONE' | 'LIGHT' | 'STRONG'
  dividerStyle: 'SOLID' | 'DASHED' | 'NONE'
  signatureLayout: 'TWO_COLUMN' | 'THREE_COLUMN' | 'STACKED'
  logoPlacement: 'LEFT' | 'CENTER' | 'RIGHT' | 'NONE'
  primaryColor: string
  secondaryColor: string
  accentColor: string
  sections: { key: string; enabled: boolean; order: number; title?: string | null; settings: Record<string, unknown> }[]
  studentFields: string[]
  academicResults: { showAssessments: boolean; showTotal: boolean; showGrade: boolean; showRemark: boolean; showTeacher: boolean }
  summaryFields: string[]
  gradingLegend: { enabled: boolean; showRange: boolean; showDescription: boolean; note?: string | null }
  attendance: { enabled: boolean; showDays: boolean; showRate: boolean }
  teacherRemarks: { enabled: boolean }
  principalRemarks: { enabled: boolean }
  signatures: { role: string; label: string; enabled: boolean }[]
  stamp: { enabled: boolean; showImage: boolean }
  watermark: { enabled: boolean; text?: string | null; placement: string; opacity: number }
  nextTerm: { enabled: boolean; text?: string | null }
  footer: { enabled: boolean; showPageNumber: boolean; text?: string | null }
  traitCategories: string[]
  customSections: string[]
  schoolIdentity: Record<string, boolean>
}

export type TemplateDetail = { template: TemplateSummary; versions: VersionSummary[]; config: ReportCardConfig }

export type TemplateAssignment = {
  id: string
  scopeType: 'SCHOOL' | 'BRANCH' | 'CLASS' | 'CLASS_SECTION'
  branchId?: string | null
  classId?: string | null
  classSectionId?: string | null
  templateId: string
  templateName?: string | null
  priority: number
  active: boolean
}

export type Trait = { id: string; categoryId: string; name: string; sequence: number; active: boolean; applicableLevels: string[] }
export type TraitCategory = { id: string; name: string; kind: 'AFFECTIVE' | 'PSYCHOMOTOR' | 'CUSTOM'; description?: string | null; sequence: number; active: boolean; traits: Trait[] }
export type RatingScale = { id: string; name: string; description?: string | null; kind: 'NUMERIC' | 'LETTER' | 'DESCRIPTIVE'; versionNumber: number; values: { value: string; label?: string | null; description?: string | null; order: number }[]; active: boolean }
export type TraitScore = { traitId: string; traitName: string; categoryKind?: string | null; scaleId: string; ratingValue: string; ratingLabel?: string | null; remark?: string | null }
export type CustomField = { key: string; label: string; type: string; required: boolean; visible: boolean; order: number; options?: string[]; scaleId?: string; columns?: { key: string; label: string; type: string }[] }
export type CustomSection = { id: string; name: string; heading?: string | null; description?: string | null; scopeType: 'STATIC' | 'TERM' | 'STUDENT'; fields: CustomField[]; sequence: number; active: boolean }
export type CustomValue = { id: string; sectionId: string; sectionName?: string | null; scopeType: string; termId?: string | null; studentProfileId?: string | null; values: Record<string, unknown>; updatedAt: string }

export type BaseWithSignatories = ReportCardResponse & { signatorySnapshot?: Record<string, unknown> | null }

export type RenderData = {
  base: BaseWithSignatories
  template: { id: string; name: string; versionNumber: number }
  config: ReportCardConfig
  gradingLegend: { id: string; grade: string; name: string; min: number; max: number; description?: string | null }[]
  assessments: { id: string; name: string; kind: string; traits: { id: string; name: string; rating?: string | null; label?: string | null; remark?: string | null }[] }[]
  customSections: CustomSection[]
  customValues: CustomValue[]
  staticValues: Record<string, Record<string, unknown>>
  brandingConfig?: Record<string, unknown>
  organizationIdentity?: { name?: string | null; address?: string | null; phone?: string | null; email?: string | null }
  studentPhotoAssetId?: string | null
  schoolLogoAssetId?: string | null
  schoolStampAssetId?: string | null
  classSize?: number | null
  historical: boolean
}

const base = '/report-card'

export const listTemplates = () => apiRequest<TemplateSummary[]>({ url: `${base}/templates`, method: 'GET' })
export const getTemplate = (id: string) => apiRequest<TemplateDetail>({ url: `${base}/templates/${id}`, method: 'GET' })
export const getTemplateConfig = (id: string, version?: number) =>
  apiRequest<ReportCardConfig>({ url: `${base}/templates/${id}/config`, method: 'GET', params: version ? { version } : undefined })
export const createTemplate = (name: string, description?: string, baseKey?: string) =>
  apiRequest<TemplateDetail>({ url: `${base}/templates`, method: 'POST', data: { name, description, baseKey } })
export const duplicateTemplate = (id: string, name: string) =>
  apiRequest<TemplateDetail>({ url: `${base}/templates/${id}/duplicate`, method: 'POST', data: { name } })
export const saveTemplateConfig = (id: string, config: ReportCardConfig, publish = false) =>
  apiRequest<TemplateDetail>({ url: `${base}/templates/${id}/config`, method: 'PUT', data: { config, publish } })
export const renameTemplate = (id: string, name: string) =>
  apiRequest<TemplateDetail>({ url: `${base}/templates/${id}/name`, method: 'PATCH', data: { name } })
export const activateTemplate = (id: string) =>
  apiRequest<TemplateDetail>({ url: `${base}/templates/${id}/activate`, method: 'POST' })
export const deactivateTemplate = (id: string) =>
  apiRequest<TemplateDetail>({ url: `${base}/templates/${id}/deactivate`, method: 'POST' })

export const listAssignments = () => apiRequest<TemplateAssignment[]>({ url: `${base}/assignments`, method: 'GET' })
export const saveAssignment = (data: Omit<TemplateAssignment, 'id' | 'templateName'>) =>
  apiRequest<TemplateAssignment>({ url: `${base}/assignments`, method: 'POST', data })
export const deleteAssignment = (id: string) => apiRequest<void>({ url: `${base}/assignments/${id}`, method: 'DELETE' })

export const listTraitCategories = () => apiRequest<TraitCategory[]>({ url: `${base}/assessments/categories`, method: 'GET' })
export const saveTraitCategory = (id: string | null, data: Omit<TraitCategory, 'id' | 'traits'>) =>
  apiRequest<TraitCategory>({ url: id ? `${base}/assessments/categories/${id}` : `${base}/assessments/categories`, method: id ? 'PUT' : 'POST', data })
export const deleteTraitCategory = (id: string) => apiRequest<void>({ url: `${base}/assessments/categories/${id}`, method: 'DELETE' })
export const saveTrait = (categoryId: string, id: string | null, data: Omit<Trait, 'id' | 'categoryId'>) =>
  apiRequest<Trait>({ url: id ? `${base}/assessments/traits/${id}` : `${base}/assessments/categories/${categoryId}/traits`, method: id ? 'PUT' : 'POST', data })
export const listScales = () => apiRequest<RatingScale[]>({ url: `${base}/assessments/scales`, method: 'GET' })
export const saveScale = (data: Omit<RatingScale, 'id' | 'versionNumber'>) => apiRequest<RatingScale>({ url: `${base}/assessments/scales`, method: 'POST', data })
export const setScaleActive = (id: string, active: boolean) => apiRequest<RatingScale>({ url: `${base}/assessments/scales/${id}/active`, method: 'POST', params: { active } })
export const getTraitScores = (studentId: string, termId: string) =>
  apiRequest<TraitScore[]>({ url: `${base}/assessments/students/${studentId}/terms/${termId}/scores`, method: 'GET' })
export const saveTraitScores = (studentId: string, termId: string, scores: { traitId: string; scaleId: string; ratingValue: string; remark?: string }[]) =>
  apiRequest<TraitScore[]>({ url: `${base}/assessments/students/${studentId}/terms/${termId}/scores`, method: 'PUT', data: { scores } })

export const listCustomSections = () => apiRequest<CustomSection[]>({ url: `${base}/custom-sections`, method: 'GET' })
export const saveCustomSection = (id: string | null, data: Omit<CustomSection, 'id'>) =>
  apiRequest<CustomSection>({ url: id ? `${base}/custom-sections/${id}` : `${base}/custom-sections`, method: id ? 'PUT' : 'POST', data })
export const saveCustomValue = (sectionId: string, data: { scopeType: string; termId?: string; studentProfileId?: string; values: Record<string, unknown> }) =>
  apiRequest<CustomValue>({ url: `${base}/custom-sections/${sectionId}/values`, method: 'PUT', data })
export const saveStaticValue = (sectionId: string, templateVersionId: string, values: Record<string, unknown>) =>
  apiRequest<CustomValue>({ url: `${base}/custom-sections/${sectionId}/static-values`, method: 'PUT', data: { templateVersionId, values } })
export const getStudentCustomValues = (studentId: string, termId: string) =>
  apiRequest<CustomValue[]>({ url: `${base}/custom-sections/students/${studentId}/terms/${termId}/values`, method: 'GET' })

export const renderReportCard = (studentId: string, termId: string) =>
  apiRequest<RenderData>({ url: `${base}/render/students/${studentId}/terms/${termId}`, method: 'GET' })

export const studentPhoto = (studentId: string) =>
  apiRequest<Blob>({ url: `/students/${studentId}/photo`, method: 'GET', responseType: 'blob' })
