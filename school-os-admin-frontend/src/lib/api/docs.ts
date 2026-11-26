import { adminApi } from './client'
import { normalizeError } from './errors'

export type ArticleGroup = 'start' | 'access' | 'modules' | 'workflows' | 'help'

export type ArticleBlock = { type: string; [key: string]: unknown }

/** The JSON shape written to each handbook article file. */
export type Article = {
  slug: string
  title: string
  group: ArticleGroup
  order: number
  summary: string
  evidence: string
  tags: string[]
  blocks: ArticleBlock[]
}

export type DocsFiles = { articles: Article[] }

const empty: DocsFiles = { articles: [] }

const fileUrl = (slug: string) => `/docs/files/${encodeURIComponent(slug)}`

export async function getDocsFiles(): Promise<DocsFiles> {
  try {
    const res = await adminApi.get<DocsFiles>('/docs/files')
    return res.data ?? empty
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function getDocsFile(slug: string): Promise<Article> {
  try {
    const res = await adminApi.get<Article>(fileUrl(slug))
    return res.data
  } catch (e) {
    throw normalizeError(e)
  }
}

/** Creates or updates the JSON file for `slug`. */
export async function saveDocsFile(slug: string, article: Article): Promise<Article> {
  try {
    const res = await adminApi.put<Article>(fileUrl(slug), article)
    return res.data
  } catch (e) {
    throw normalizeError(e)
  }
}

export async function deleteDocsFile(slug: string): Promise<void> {
  try {
    await adminApi.delete(fileUrl(slug))
  } catch (e) {
    throw normalizeError(e)
  }
}
