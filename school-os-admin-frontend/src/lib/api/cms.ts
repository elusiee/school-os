import { adminApi } from './client'
import { normalizeError } from './errors'
import { config } from '@/lib/config'

export type CmsPage = {
  slug: string
  title: string
  status: string
  seoTitle: string | null
  seoMetaDescription: string | null
  ogTitle: string | null
  ogDescription: string | null
  ogImage: string | null
  canonicalUrl: string | null
  isIndexable: boolean | null
  currentPublishedVersionId: string | null
  currentDraftVersionId: string | null
  publishedAt: string | null
  updatedAt: string | null
  updatedBy: string | null
  publishedBlocks: unknown
  draftBlocks: unknown
}

export type CmsPageUpsert = {
  slug: string
  title: string
  seoTitle?: string | null
  seoMetaDescription?: string | null
  ogTitle?: string | null
  ogDescription?: string | null
  ogImage?: string | null
  canonicalUrl?: string | null
  isIndexable?: boolean | null
  blocks: unknown
}

export type CmsPageVersion = {
  id: string
  versionNo: number
  status: string
  createdAt: string | null
  createdBy: string | null
  blocksJson: unknown
}

export type CmsMedia = {
  id: string
  storageKey: string
  originalFilename: string
  contentType: string
  sizeBytes: number | null
  sha256: string | null
  altText: string | null
  caption: string | null
  uploadedBy: string | null
  isPublished: boolean | null
  createdAt: string | null
  contentUrl: string | null
}

export type CmsMediaUpload = {
  file: File
  altText?: string | null
  caption?: string | null
  publishImmediately?: boolean | null
}

export type CmsNavItem = {
  id: string
  label: string
  url: string
  target: string | null
  orderIdx: number | null
  parentId: string | null
  visible: boolean | null
}

export type CmsNavItemUpsert = {
  label: string
  url: string
  target?: string | null
  orderIdx?: number | null
  parentId?: string | null
  visible?: boolean | null
}

export type CmsSetting = {
  key: string
  value: unknown
  updatedAt: string | null
  updatedBy: string | null
}

export type CmsAuditLog = {
  id: string
  adminEmail: string
  action: string
  entityType: string
  entityId: string
  createdAt: string | null
  details: string | null
}

// Canonical backend mapping: CmsAdminController is @RequestMapping("/cms") in the admin package.
// WebConfig adds the /api/v1/admin prefix to admin controllers, so effective routes are /api/v1/admin/cms/**.
// This aligns with AdminSecurityConfig (securityMatcher /api/v1/admin/**) and the shared adminApi client.
const cmsApiBase = `${config.apiBaseUrl}/api/v1/admin/cms`
const pagesBase = `${cmsApiBase}/pages`
const mediaBase = `${cmsApiBase}/media`
const navBase = `${cmsApiBase}/nav`
const settingsBase = `${cmsApiBase}/settings`

export async function listPages(): Promise<CmsPage[]> {
  try {
    const res = await adminApi.get<CmsPage[]>(pagesBase)
    return res.data ?? []
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function getPage(slug: string): Promise<CmsPage> {
  try {
    const res = await adminApi.get<CmsPage>(`${pagesBase}/${encodeURIComponent(slug)}`)
    return res.data
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function createPage(req: CmsPageUpsert): Promise<CmsPage> {
  try {
    const res = await adminApi.post<CmsPage>(pagesBase, req)
    return res.data
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function updatePage(slug: string, req: CmsPageUpsert): Promise<CmsPage> {
  try {
    const res = await adminApi.put<CmsPage>(`${pagesBase}/${encodeURIComponent(slug)}`, req)
    return res.data
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function publishPage(slug: string): Promise<void> {
  try {
    await adminApi.post(`${pagesBase}/${encodeURIComponent(slug)}/publish`)
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function unpublishPage(slug: string): Promise<void> {
  try {
    await adminApi.post(`${pagesBase}/${encodeURIComponent(slug)}/unpublish`)
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function archivePage(slug: string): Promise<void> {
  try {
    await adminApi.post(`${pagesBase}/${encodeURIComponent(slug)}/archive`)
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function unarchivePage(slug: string): Promise<void> {
  try {
    await adminApi.post(`${pagesBase}/${encodeURIComponent(slug)}/unarchive`)
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function listPageVersions(slug: string): Promise<CmsPageVersion[]> {
  try {
    const res = await adminApi.get<CmsPageVersion[]>(`${pagesBase}/${encodeURIComponent(slug)}/versions`)
    return res.data ?? []
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function restorePageVersion(slug: string, versionId: string): Promise<void> {
  try {
    await adminApi.post(`${pagesBase}/${encodeURIComponent(slug)}/versions/${versionId}/restore`)
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function listMedia(): Promise<CmsMedia[]> {
  try {
    const res = await adminApi.get<CmsMedia[]>(mediaBase)
    return res.data ?? []
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function uploadMedia(req: CmsMediaUpload): Promise<CmsMedia> {
  try {
    const form = new FormData()
    form.append('file', req.file)
    const payload: Record<string, unknown> = {}
    if (req.altText !== undefined) payload.altText = req.altText
    if (req.caption !== undefined) payload.caption = req.caption
    if (req.publishImmediately !== undefined) payload.publishImmediately = req.publishImmediately
    form.append('request', new Blob([JSON.stringify(payload)], { type: 'application/json' }))
    const res = await adminApi.post<CmsMedia>(mediaBase, form, {
      headers: { 'Content-Type': 'multipart/form-data' },
    })
    return res.data
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function deleteMedia(id: string): Promise<void> {
  try {
    await adminApi.delete(`${mediaBase}/${id}`)
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function togglePublishMedia(id: string, publish: boolean): Promise<void> {
  try {
    await adminApi.post(`${mediaBase}/${id}/toggle-publish`, null, { params: { publish } })
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function listNav(): Promise<CmsNavItem[]> {
  try {
    const res = await adminApi.get<CmsNavItem[]>(navBase)
    return res.data ?? []
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function createNavItem(req: CmsNavItemUpsert): Promise<CmsNavItem> {
  try {
    const res = await adminApi.post<CmsNavItem>(navBase, req)
    return res.data
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function updateNavItem(id: string, req: CmsNavItemUpsert): Promise<CmsNavItem> {
  try {
    const res = await adminApi.put<CmsNavItem>(`${navBase}/${id}`, req)
    return res.data
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function deleteNavItem(id: string): Promise<void> {
  try {
    await adminApi.delete(`${navBase}/${id}`)
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function listSettings(): Promise<CmsSetting[]> {
  try {
    const res = await adminApi.get<CmsSetting[]>(settingsBase)
    return res.data ?? []
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function upsertSetting(key: string, value: unknown): Promise<CmsSetting> {
  try {
    const res = await adminApi.put<CmsSetting>(`${settingsBase}/${encodeURIComponent(key)}`, { value })
    return res.data
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function deleteSetting(key: string): Promise<void> {
  try {
    await adminApi.delete(`${settingsBase}/${encodeURIComponent(key)}`)
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function listAuditLog(limit = 100): Promise<CmsAuditLog[]> {
  try {
    const res = await adminApi.get<CmsAuditLog[]>(`${cmsApiBase}/audit-log`, { params: { limit } })
    return res.data ?? []
  } catch (e) {
    throw normalizeError(e)
  }
}

// ------------------------------------------------------------------
// Articles (Stage 4 backend)
// ------------------------------------------------------------------

export type CmsArticle = {
  id: string
  slug: string
  status: string
  title: string | null
  excerpt: string | null
  coverMediaKey: string | null
  featured: boolean | null
  authorName: string | null
  authorAdminId: string | null
  isIndexable: boolean | null
  seoTitle: string | null
  seoMetaDescription: string | null
  ogTitle: string | null
  ogDescription: string | null
  ogImage: string | null
  canonicalUrl: string | null
  currentPublishedVersionId: string | null
  currentDraftVersionId: string | null
  scheduledVersionId: string | null
  publishedAt: string | null
  scheduledAt: string | null
  archivedAt: string | null
  scheduleRetryGeneration: number | null
  scheduleMaxAttempts: number | null
  rowVersion: number
  categories: CmsTaxonomy[]
  tags: CmsTaxonomy[]
  draftBlocks: unknown
  publishedBlocks: unknown
}

export type CmsArticleVersion = {
  id: string
  versionNo: number
  status: string
  title: string | null
  slug: string | null
  excerpt: string | null
  coverMediaKey: string | null
  featured: boolean | null
  authorName: string | null
  authorAdminId: string | null
  createdAt: string | null
  createdBy: string | null
  promotedAt: string | null
  publishedAt: string | null
  scheduledAt: string | null
  blocksJson: unknown
}

export type CmsTaxonomy = { id: string; name: string; slug: string }

export type CmsArticleUpsert = {
  slug: string
  title: string
  excerpt?: string | null
  coverMediaKey?: string | null
  featured?: boolean | null
  authorName?: string | null
  authorAdminId?: string | null
  seoTitle?: string | null
  seoMetaDescription?: string | null
  ogTitle?: string | null
  ogDescription?: string | null
  ogImage?: string | null
  canonicalUrl?: string | null
  isIndexable?: boolean | null
  blocks: unknown
  categoryIds?: string[]
  tagIds?: string[]
  rowVersion?: number | null
}

const articlesBase = `${cmsApiBase}/articles`
const categoriesBase = `${cmsApiBase}/article-categories`
const tagsBase = `${cmsApiBase}/article-tags`

export async function listArticles(): Promise<CmsArticle[]> {
  try { const res = await adminApi.get<CmsArticle[]>(articlesBase); return res.data ?? [] } catch (e) { throw normalizeError(e) }
}
export async function getArticle(id: string): Promise<CmsArticle> {
  try { const res = await adminApi.get<CmsArticle>(`${articlesBase}/${id}`); return res.data } catch (e) { throw normalizeError(e) }
}
export async function createArticle(req: CmsArticleUpsert): Promise<CmsArticle> {
  try { const res = await adminApi.post<CmsArticle>(articlesBase, req); return res.data } catch (e) { throw normalizeError(e) }
}
export async function updateArticle(id: string, req: CmsArticleUpsert): Promise<CmsArticle> {
  try { const res = await adminApi.put<CmsArticle>(`${articlesBase}/${id}`, req); return res.data } catch (e) { throw normalizeError(e) }
}
export async function publishArticle(id: string, body: { rowVersion: number; versionId?: string | null }): Promise<CmsArticle> {
  try { const res = await adminApi.post<CmsArticle>(`${articlesBase}/${id}/publish`, body); return res.data } catch (e) { throw normalizeError(e) }
}
export async function scheduleArticle(id: string, body: { scheduledAt: string; rowVersion: number }): Promise<CmsArticle> {
  try { const res = await adminApi.post<CmsArticle>(`${articlesBase}/${id}/schedule`, body); return res.data } catch (e) { throw normalizeError(e) }
}
export async function cancelScheduleArticle(id: string, body: { rowVersion: number }): Promise<CmsArticle> {
  try { const res = await adminApi.post<CmsArticle>(`${articlesBase}/${id}/schedule/cancel`, body); return res.data } catch (e) { throw normalizeError(e) }
}
export async function retryScheduleArticle(id: string, body: { rowVersion: number }): Promise<CmsArticle> {
  try { const res = await adminApi.post<CmsArticle>(`${articlesBase}/${id}/schedule/retry`, body); return res.data } catch (e) { throw normalizeError(e) }
}
export async function unpublishArticle(id: string, body: { rowVersion: number }): Promise<CmsArticle> {
  try { const res = await adminApi.post<CmsArticle>(`${articlesBase}/${id}/unpublish`, body); return res.data } catch (e) { throw normalizeError(e) }
}
export async function archiveArticle(id: string, body: { rowVersion: number }): Promise<CmsArticle> {
  try { const res = await adminApi.post<CmsArticle>(`${articlesBase}/${id}/archive`, body); return res.data } catch (e) { throw normalizeError(e) }
}
export async function hardDeleteArticle(id: string, body: { confirmSlug: string; rowVersion: number }): Promise<void> {
  try { await adminApi.delete(`${articlesBase}/${id}`, { data: body }) } catch (e) { throw normalizeError(e) }
}
export async function listArticleVersions(id: string): Promise<CmsArticleVersion[]> {
  try { const res = await adminApi.get<CmsArticleVersion[]>(`${articlesBase}/${id}/versions`); return res.data ?? [] } catch (e) { throw normalizeError(e) }
}
export async function restoreArticleVersion(id: string, versionId: string, body: { rowVersion: number }): Promise<CmsArticle> {
  try { const res = await adminApi.post<CmsArticle>(`${articlesBase}/${id}/versions/${versionId}/restore`, body); return res.data } catch (e) { throw normalizeError(e) }
}
export async function listArticleCategories(): Promise<CmsTaxonomy[]> {
  try { const res = await adminApi.get<CmsTaxonomy[]>(categoriesBase); return res.data ?? [] } catch (e) { throw normalizeError(e) }
}
export async function createArticleCategory(req: { name: string; slug?: string; description?: string | null; isActive?: boolean }): Promise<CmsTaxonomy> {
  try { const res = await adminApi.post<CmsTaxonomy>(categoriesBase, req); return res.data } catch (e) { throw normalizeError(e) }
}
export async function updateArticleCategory(id: string, req: { name: string; slug?: string; description?: string | null; isActive?: boolean }): Promise<CmsTaxonomy> {
  try { const res = await adminApi.put<CmsTaxonomy>(`${categoriesBase}/${id}`, req); return res.data } catch (e) { throw normalizeError(e) }
}
export async function deleteArticleCategory(id: string): Promise<void> {
  try { await adminApi.delete(`${categoriesBase}/${id}`) } catch (e) { throw normalizeError(e) }
}
export async function listArticleTags(): Promise<CmsTaxonomy[]> {
  try { const res = await adminApi.get<CmsTaxonomy[]>(tagsBase); return res.data ?? [] } catch (e) { throw normalizeError(e) }
}
export async function createArticleTag(req: { name: string; slug?: string; isActive?: boolean }): Promise<CmsTaxonomy> {
  try { const res = await adminApi.post<CmsTaxonomy>(tagsBase, req); return res.data } catch (e) { throw normalizeError(e) }
}
export async function updateArticleTag(id: string, req: { name: string; slug?: string; isActive?: boolean }): Promise<CmsTaxonomy> {
  try { const res = await adminApi.put<CmsTaxonomy>(`${tagsBase}/${id}`, req); return res.data } catch (e) { throw normalizeError(e) }
}
export async function deleteArticleTag(id: string): Promise<void> {
  try { await adminApi.delete(`${tagsBase}/${id}`) } catch (e) { throw normalizeError(e) }
}
