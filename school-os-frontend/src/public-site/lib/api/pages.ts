import { publicApi } from './client'
import { contentCache } from '@/public-site/lib/cache'

export interface CmsPageDto {
  slug: string
  title: string
  status: string
  seoTitle?: string | null
  seoMetaDescription?: string | null
  ogTitle?: string | null
  ogDescription?: string | null
  ogImage?: string | null
  canonicalUrl?: string | null
  isIndexable?: boolean | null
  currentPublishedVersionId?: string | null
  currentDraftVersionId?: string | null
  publishedAt?: string | null
  updatedAt?: string | null
  updatedBy?: string | null
  publishedBlocks?: unknown
  draftBlocks?: unknown
}

export interface CmsNavItemDto {
  id: string
  label: string
  url: string
  target: string
  orderIdx: number
  parentId?: string | null
  visible: boolean
}

export interface CmsSettingsDto {
  key: string
  value: unknown
  updatedAt?: string | null
  updatedBy?: string | null
}

export async function getPage(slug: string): Promise<CmsPageDto> {
  const cached = contentCache.get(slug)
  if (cached) return cached as CmsPageDto

  const { data } = await publicApi.get<CmsPageDto>(`/pages/${encodeURIComponent(slug)}`)
  contentCache.set(slug, data)
  return data
}

export async function listPages(): Promise<CmsPageDto[]> {
  const { data } = await publicApi.get<CmsPageDto[]>('/pages')
  return data
}

export async function getNav(): Promise<CmsNavItemDto[]> {
  const cached = contentCache.get('nav')
  if (cached) return cached as CmsNavItemDto[]

  const { data } = await publicApi.get<CmsNavItemDto[]>('/nav')
  contentCache.set('nav', data)
  return data
}

export async function getSetting(key: string): Promise<unknown> {
  const { data } = await publicApi.get(`/settings/${encodeURIComponent(key)}`)
  return data
}

export async function submitContact(payload: {
  name: string
  email: string
  school?: string
  enquiryType: string
  message: string
  phone?: string
  numberOfStudents?: number
  numberOfBranches?: number
  role?: string
  preferredContactMethod?: string
  recaptchaToken: string
}) {
  const { data } = await publicApi.post('/contact', payload)
  return data
}
