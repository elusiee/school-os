import { render, screen, waitFor, fireEvent } from '@testing-library/react'
import { describe, it, expect, vi, beforeEach } from 'vitest'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { InsightsPage } from './insights-page'

vi.mock('@tanstack/react-router', () => ({
  Link: ({ to, children, ...props }: any) => <a href={typeof to === 'string' ? to : '#'} {...props}>{children}</a>,
}))

const api = vi.hoisted(() => ({
  listArticles: vi.fn(),
  listArticleCategories: vi.fn(),
}))

vi.mock('@/public-site/lib/api/articles', async () => {
  const actual = await vi.importActual<any>('@/public-site/lib/api/articles')
  return {
    ...actual,
    listArticles: api.listArticles,
    listArticleCategories: api.listArticleCategories,
  }
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(<QueryClientProvider client={client}><InsightsPage /></QueryClientProvider>)
}

const sample = {
  items: [
    { slug: 'welcome', title: 'Welcome Post', excerpt: 'Hello excerpt', authorName: 'Jane', publishedAt: '2026-05-01T10:00:00Z', featured: true, categories: [{ name: 'News', slug: 'news' }] },
    { slug: 'second', title: 'Second Post', excerpt: 'Second excerpt', authorName: 'John', publishedAt: '2026-05-02T10:00:00Z', featured: false, categories: [{ name: 'Ops', slug: 'ops' }] },
  ],
  total: 2,
  page: 1,
  size: 9,
  totalPages: 1,
}

describe('InsightsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    api.listArticleCategories.mockResolvedValue([{ name: 'News', slug: 'news' }])
  })

  it('renders loading state', () => {
    api.listArticles.mockReturnValue(new Promise(() => {}))
    const { container } = renderPage()
    expect(container.querySelectorAll('.animate-pulse').length).toBeGreaterThan(0)
  })

  it('renders article cards', async () => {
    api.listArticles.mockResolvedValue(sample)
    renderPage()
    expect(await screen.findByText('Welcome Post')).toBeInTheDocument()
    expect(screen.getByText('Second Post')).toBeInTheDocument()
    expect(screen.getAllByText('Jane').length).toBeGreaterThan(0)
    expect(screen.getAllByText('News').length).toBeGreaterThan(0)
  })

  it('renders empty state', async () => {
    api.listArticles.mockResolvedValue({ items: [], total: 0, page: 1, size: 9, totalPages: 0 })
    renderPage()
    expect(await screen.findByText('No articles yet')).toBeInTheDocument()
  })

  it('renders error state', async () => {
    api.listArticles.mockRejectedValue(new Error('boom'))
    renderPage()
    expect(await screen.findByText('Insights are temporarily unavailable')).toBeInTheDocument()
  })

  it('applies category filter', async () => {
    api.listArticles.mockResolvedValue(sample)
    renderPage()
    await screen.findByText('Welcome Post')
    const select = screen.getByLabelText('Category')
    fireEvent.change(select, { target: { value: 'news' } })
    await waitFor(() => {
      expect(api.listArticles).toHaveBeenLastCalledWith(expect.objectContaining({ category: 'news', page: 1 }))
    })
  })
})
