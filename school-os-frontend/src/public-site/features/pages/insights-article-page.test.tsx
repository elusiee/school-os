import { render, screen, waitFor } from '@testing-library/react'
import { describe, it, expect, vi, beforeEach } from 'vitest'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { InsightsArticlePage } from './insights-article-page'
import { ApiError } from '@/public-site/lib/api/errors'

let pathname = '/insights/welcome-post'
vi.mock('@tanstack/react-router', () => ({
  Link: ({ to, children, ...props }: any) => <a href={typeof to === 'string' ? to : '#'} {...props}>{children}</a>,
  useLocation: () => ({ pathname }),
}))

const api = vi.hoisted(() => ({
  getArticleBySlug: vi.fn(),
  listArticles: vi.fn(),
}))

vi.mock('@/public-site/lib/api/articles', async () => {
  const actual = await vi.importActual<any>('@/public-site/lib/api/articles')
  return {
    ...actual,
    getArticleBySlug: api.getArticleBySlug,
    listArticles: api.listArticles,
  }
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><InsightsArticlePage /></QueryClientProvider>)
}

const article = {
  slug: 'welcome-post',
  title: 'Welcome Post',
  excerpt: 'A short excerpt',
  authorName: 'Jane Admin',
  publishedAt: '2026-05-01T10:00:00Z',
  categories: [{ name: 'News', slug: 'news' }],
  tags: [{ name: 'Schools', slug: 'schools' }],
  seoTitle: 'SEO Welcome',
  seoMetaDescription: 'SEO description',
  canonicalUrl: 'https://example.com/insights/welcome-post',
  ogTitle: 'OG Welcome',
  ogDescription: 'OG description',
  ogImage: 'https://example.com/og.png',
  isIndexable: false,
  coverImageUrl: 'https://example.com/cover.png',
  body: [
    { type: 'heading', text: 'Inside heading', level: 2 },
    { type: 'rich_text', content: { format: 'cms-richtext-v1', doc: [{ type: 'paragraph', children: [{ text: 'Rich body' }] }] } },
  ],
}

describe('InsightsArticlePage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    pathname = '/insights/welcome-post'
    api.listArticles.mockResolvedValue({ items: [] })
  })

  it('renders published article detail', async () => {
    api.getArticleBySlug.mockResolvedValue(article)
    renderPage()
    expect(await screen.findByRole('heading', { name: 'Welcome Post' })).toBeInTheDocument()
    expect(screen.getByText('A short excerpt')).toBeInTheDocument()
    expect(screen.getByText('By Jane Admin')).toBeInTheDocument()
    expect(screen.getByText('Inside heading')).toBeInTheDocument()
    expect(screen.getByText('Rich body')).toBeInTheDocument()
    expect(screen.getByText('#Schools')).toBeInTheDocument()
    await waitFor(() => {
      expect(document.title).toContain('SEO Welcome')
      const robots = document.querySelector('meta[name="robots"]')
      expect(robots?.getAttribute('content')).toBe('noindex, nofollow')
      const canon = document.querySelector('link[rel="canonical"]')
      expect(canon?.getAttribute('href')).toBe('https://example.com/insights/welcome-post')
    })
  })

  it('renders not found for unavailable articles', async () => {
    api.getArticleBySlug.mockRejectedValue(new ApiError({ status: 404, kind: 'not-found', message: 'Not found' }))
    renderPage()
    expect(await screen.findByText('Page not found')).toBeInTheDocument()
  })

  it('renders not found for forbidden/unpublished access', async () => {
    api.getArticleBySlug.mockRejectedValue(new ApiError({ status: 403, kind: 'forbidden', message: 'Forbidden' }))
    renderPage()
    expect(await screen.findByText('Page not found')).toBeInTheDocument()
  })
})
