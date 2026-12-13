import { publicApi } from './client'
import { config } from '@/public-site/lib/config'

export interface PublicArticleListItem {
  slug: string
  title: string
  excerpt?: string | null
  coverImageUrl?: string | null
  coverMediaKey?: string | null
  authorName?: string | null
  publishedAt?: string | null
  featured?: boolean | null
  categories?: PublicTaxonomy[]
  tags?: PublicTaxonomy[]
  seoTitle?: string | null
  seoMetaDescription?: string | null
  canonicalUrl?: string | null
  isIndexable?: boolean | null
}

export interface PublicArticleDetail extends PublicArticleListItem {
  body?: unknown
  blocks?: unknown
  publishedBlocks?: unknown
  content?: unknown
  ogTitle?: string | null
  ogDescription?: string | null
  ogImage?: string | null
  updatedAt?: string | null
}

export interface PublicTaxonomy {
  id?: string
  name: string
  slug: string
}

export interface PublicArticlesResponse {
  items: PublicArticleListItem[]
  total?: number
  page?: number
  size?: number
  totalPages?: number
}

export interface ArticleListParams {
  q?: string
  category?: string
  tag?: string
  featured?: boolean
  page?: number
  size?: number
  sort?: string
}

function normalizeList(data: unknown): PublicArticlesResponse {
  if (Array.isArray(data)) return { items: data as PublicArticleListItem[] }
  if (data && typeof data === 'object') {
    const d = data as Record<string, unknown>
    const items = Array.isArray(d.items) ? d.items as PublicArticleListItem[]
      : Array.isArray(d.content) ? d.content as PublicArticleListItem[]
      : Array.isArray(d.articles) ? d.articles as PublicArticleListItem[]
      : []
    return {
      items,
      total: typeof d.total === 'number' ? d.total : typeof d.totalElements === 'number' ? d.totalElements : undefined,
      page: typeof d.page === 'number' ? d.page : typeof d.number === 'number' ? d.number : undefined,
      size: typeof d.size === 'number' ? d.size : undefined,
      totalPages: typeof d.totalPages === 'number' ? d.totalPages : undefined,
    }
  }
  return { items: [] }
}

export async function listArticles(params: ArticleListParams = {}): Promise<PublicArticlesResponse> {
  const query: Record<string, string | number | boolean> = {}
  if (params.q) query.q = params.q
  if (params.category) query.category = params.category
  if (params.tag) query.tag = params.tag
  if (typeof params.featured === 'boolean') query.featured = params.featured
  if (typeof params.page === 'number') query.page = Math.max(0, params.page - 1)
  if (typeof params.size === 'number') query.size = params.size
  if (params.sort) query.sort = params.sort
  const { data } = await publicApi.get('/articles', { params: query })
  return normalizeList(data)
}

export async function getArticleBySlug(slug: string): Promise<PublicArticleDetail> {
  const { data } = await publicApi.get<PublicArticleDetail>(`/articles/${encodeURIComponent(slug)}`)
  return data
}

export async function listArticleCategories(): Promise<PublicTaxonomy[]> {
  const { data } = await publicApi.get<PublicTaxonomy[] | { items?: PublicTaxonomy[] }>('/article-categories')
  if (Array.isArray(data)) return data
  if (data && typeof data === 'object' && Array.isArray((data as any).items)) return (data as any).items
  return []
}

export async function listArticleTags(): Promise<PublicTaxonomy[]> {
  const { data } = await publicApi.get<PublicTaxonomy[] | { items?: PublicTaxonomy[] }>('/article-tags')
  if (Array.isArray(data)) return data
  if (data && typeof data === 'object' && Array.isArray((data as any).items)) return (data as any).items
  return []
}

export function getArticleBody(article: PublicArticleDetail): unknown {
  return article.body ?? article.blocks ?? article.publishedBlocks ?? article.content ?? []
}

export function resolvePublicMediaUrl(value?: string | null): string | null {
  if (!value) return null
  const trimmed = value.trim()
  if (!trimmed) return null
  if (trimmed.startsWith('http://') || trimmed.startsWith('https://')) return trimmed
  if (trimmed.startsWith('/')) return `${config.apiBaseUrl}${trimmed}`
  // Treat as CMS media storage key
  const key = trimmed.replace(/^\/+/, '')
  return `${config.apiBaseUrl}/api/v1/public/website/media/${key.split('/').map(encodeURIComponent).join('/')}`
}

export function formatArticleDate(value?: string | null): string | null {
  if (!value) return null
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return null
  return d.toLocaleDateString(undefined, { year: 'numeric', month: 'long', day: 'numeric' })
}

