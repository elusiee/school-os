import { useLocation } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { PageContent } from '@/public-site/components/content/page-content'
import { applyMeta } from '@/public-site/app/meta'
import { getPage } from '@/public-site/lib/api/pages'
import { ApiError } from '@/public-site/lib/api/errors'
import { Link } from '@tanstack/react-router'
import { Container } from '@/public-site/components/ui/container'
import { Info } from 'lucide-react'

interface PageViewProps {
  slug?: string
  breadcrumbHref?: string
}

interface PageData {
  slug: string
  title: string
  seoTitle?: string | null
  seoMetaDescription?: string | null
  ogTitle?: string | null
  ogDescription?: string | null
  ogImage?: string | null
  canonicalUrl?: string | null
  isIndexable?: boolean | null
  publishedAt?: string | null
  updatedAt?: string | null
  publishedBlocks?: unknown
  draftBlocks?: unknown
}

export function PageView({ slug: propSlug, breadcrumbHref }: PageViewProps) {
  const location = useLocation()
  const urlSlugMatch = location.pathname.match(/^\/pages\/([^/?#]+)/)
  const urlSlug = urlSlugMatch ? urlSlugMatch[1] : ''
  const slug = propSlug ?? urlSlug

  const { data: page, isLoading, error } = useQuery<PageData, Error>({
    queryKey: ['page', slug],
    queryFn: () => getPage(slug),
    enabled: !!slug,
  })

  if (isLoading) {
    return (
      <div className="flex flex-col items-center justify-center min-h-[50vh] text-center px-6">
        <p className="text-ink-3">Loading page…</p>
      </div>
    )
  }
  if (error || !page) {
    const apiError = error instanceof ApiError ? error : null
    const isNotFound = apiError?.kind === 'not-found' || (!apiError && !page && !error)
    const title = isNotFound ? 'Page not found.' : 'This page is temporarily unavailable.'
    const detail = isNotFound
      ? 'The page you requested could not be found.'
      : 'We could not load this content right now. Please check your connection and try again.'
    return (
      <div className="flex flex-col items-center justify-center min-h-[50vh] text-center px-6">
        <p className="text-ink font-medium">{title}</p>
        <p className="mt-2 text-sm text-ink-3 max-w-md">{detail}</p>
        <Link to="/" className="mt-4 rounded-lg bg-brand px-5 py-2 text-sm font-medium text-brand-ink hover:opacity-90">
          Go home
        </Link>
      </div>
    )
  }

  applyMeta({
    title: page.seoTitle ?? page.title,
    description: page.seoMetaDescription ?? undefined,
    canonical: page.canonicalUrl ?? undefined,
    noIndex: page.isIndexable === false,
    og: {
      title: page.ogTitle ?? page.title,
      description: page.ogDescription ?? page.seoMetaDescription ?? undefined,
      image: page.ogImage ?? undefined,
      type: 'website',
    },
  })

  // Public pages must never render draft content.
  const blocks = page.publishedBlocks ?? null
  const hasPublishedContent = Array.isArray(blocks) ? blocks.length > 0 : blocks != null

  return (
    <article>
      <header className="py-12 border-b border-line">
        <Container>
          <nav className="flex items-center gap-1 text-xs text-ink-3 mb-6">
            <span>You are here:</span>
            <svg aria-hidden="true" className="h-3.5 w-3.5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
              <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M9 5l7 7-7 7" />
            </svg>
            <a href={breadcrumbHref ?? `/pages/${slug}`}>{page.title}</a>
          </nav>
          <h1 className="text-3xl lg:text-5xl font-bold tracking-tight text-ink">{page.title}</h1>
          {page.updatedAt && (
            <p className="mt-2 text-sm text-ink-3">
              Last updated <time dateTime={page.updatedAt}>{new Date(page.updatedAt).toLocaleDateString()}</time>
            </p>
          )}
        </Container>
      </header>
      <div className="py-12">
        <Container>
          {hasPublishedContent ? (
            <PageContent blocks={blocks} />
          ) : (
            <div className="rounded-lg border border-line bg-surface-2 p-6 text-sm text-ink-2">
              Published content is not available for this page yet.
            </div>
          )}
        </Container>
      </div>
      {hasPublishedContent && (
        <section className="py-8 border-t border-line bg-surface-2">
          <Container>
            <div className="flex items-center gap-2 text-sm text-ink-3">
              <Info className="h-4 w-4" />
              <span>Published content — served from the CMS.</span>
            </div>
          </Container>
        </section>
      )}
    </article>
  )
}
