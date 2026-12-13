import { useEffect } from 'react'
import { Link, useLocation } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { Container } from '@/public-site/components/ui/container'
import { Button } from '@/public-site/components/ui/button'
import { PageContent } from '@/public-site/components/content/page-content'
import { NotFoundPage } from '@/public-site/components/layout/not-found'
import { applyMeta } from '@/public-site/app/meta'
import { config } from '@/public-site/lib/config'
import { ApiError } from '@/public-site/lib/api/errors'
import { getArticleBySlug, getArticleBody, resolvePublicMediaUrl, formatArticleDate, listArticles } from '@/public-site/lib/api/articles'

export function InsightsArticlePage() {
  const location = useLocation()
  const slugMatch = location.pathname.match(/^\/insights\/([^/?#]+)/)
  const slug = slugMatch ? decodeURIComponent(slugMatch[1]) : ''

  const { data: article, isLoading, error } = useQuery({
    queryKey: ['public-article', slug],
    queryFn: () => getArticleBySlug(slug),
    enabled: !!slug,
    retry: (failureCount, err) => {
      if (err instanceof ApiError && (err.status === 404 || err.status === 403)) return false
      return failureCount < 1
    },
  })

  const relatedQuery = useQuery({
    queryKey: ['public-articles-related', article?.categories?.[0]?.slug],
    queryFn: () => listArticles({ category: article?.categories?.[0]?.slug, size: 3 }),
    enabled: !!article?.categories?.[0]?.slug,
  })

  useEffect(() => {
    if (!article) return
    const title = article.seoTitle || article.title
    const description = article.seoMetaDescription || article.excerpt || undefined
    const canonical = article.canonicalUrl || `${config.siteUrl}/insights/${encodeURIComponent(article.slug)}`
    const ogImage = resolvePublicMediaUrl(article.ogImage ?? article.coverImageUrl ?? article.coverMediaKey ?? null) || undefined
    applyMeta({
      title: title ? `${title} | School OS` : 'Insights | School OS',
      description,
      canonical,
      og: {
        title: article.ogTitle || title,
        description: article.ogDescription || description,
        image: ogImage,
        type: 'article',
      },
      noIndex: article.isIndexable === false,
    })
  }, [article])

  if (isLoading) {
    return (
      <section className="py-12 lg:py-20">
        <Container>
          <div className="mx-auto max-w-3xl space-y-4">
            <div className="h-4 w-28 animate-pulse rounded bg-surface-2" />
            <div className="h-10 w-3/4 animate-pulse rounded bg-surface-2" />
            <div className="h-5 w-full animate-pulse rounded bg-surface-2" />
            <div className="aspect-[16/9] animate-pulse rounded-2xl bg-surface-2" />
            <div className="h-4 w-full animate-pulse rounded bg-surface-2" />
            <div className="h-4 w-5/6 animate-pulse rounded bg-surface-2" />
          </div>
        </Container>
      </section>
    )
  }

  const isMissing = error instanceof ApiError && (error.status === 404 || error.status === 403)
  if (!slug || isMissing || (!isLoading && !article && !error)) {
    return <NotFoundPage />
  }

  if (error || !article) {
    return (
      <section className="py-12 lg:py-20">
        <Container>
          <div className="mx-auto max-w-3xl rounded-2xl border border-line bg-surface p-8 text-center">
            <p className="text-sm font-medium text-brand">Insights</p>
            <h1 className="mt-2 text-2xl font-bold tracking-tight text-ink">This article is temporarily unavailable</h1>
            <p className="mt-3 text-sm text-ink-2">We couldn&rsquo;t load this article right now. Please try again.</p>
            <div className="mt-6 flex justify-center gap-3">
              <Button variant="secondary" onClick={() => window.location.reload()}>Try again</Button>
              <Button asChild><Link to="/insights">Back to Insights</Link></Button>
            </div>
          </div>
        </Container>
      </section>
    )
  }

  const cover = resolvePublicMediaUrl(article.coverImageUrl ?? article.coverMediaKey ?? null)
  const date = formatArticleDate(article.publishedAt)
  const body = getArticleBody(article)
  const related = (relatedQuery.data?.items ?? []).filter((a) => a.slug !== article.slug).slice(0, 2)

  return (
    <article className="py-12 lg:py-20">
      <Container>
        <div className="mx-auto max-w-3xl">
          <Link to="/insights" className="inline-flex items-center text-sm font-medium text-ink-2 hover:text-brand">
            <span aria-hidden="true" className="mr-2">←</span> Back to Insights
          </Link>

          <div className="mt-6 flex flex-wrap items-center gap-2 text-xs text-ink-3">
            {(article.categories ?? []).map((c) => (
              <a key={c.slug} href={`/insights?category=${encodeURIComponent(c.slug)}`} className="rounded-full bg-surface-2 px-2.5 py-1 font-medium text-ink-2 hover:text-brand">{c.name}</a>
            ))}
          </div>

          <h1 className="mt-4 text-3xl font-bold tracking-tight text-ink sm:text-4xl lg:text-5xl">{article.title}</h1>
          {article.excerpt ? <p className="mt-5 text-lg leading-8 text-ink-2">{article.excerpt}</p> : null}

          <div className="mt-6 flex flex-wrap items-center gap-x-3 gap-y-1 border-b border-line pb-6 text-sm text-ink-3">
            {article.authorName ? <span>By {article.authorName}</span> : null}
            {article.authorName && date ? <span aria-hidden="true">•</span> : null}
            {date ? <time dateTime={article.publishedAt ?? undefined}>{date}</time> : null}
          </div>

          {cover ? (
            <div className="mt-8 overflow-hidden rounded-2xl border border-line bg-surface-2">
              <img src={cover} alt={article.title} className="aspect-[16/9] w-full object-cover" />
            </div>
          ) : null}

          <div className="mt-10">
            <PageContent blocks={body} />
          </div>

          {(article.tags ?? []).length > 0 ? (
            <div className="mt-10 border-t border-line pt-6">
              <div className="flex flex-wrap gap-2">
                {(article.tags ?? []).map((t) => (
                  <span key={t.slug} className="rounded-full border border-line bg-surface px-3 py-1 text-xs text-ink-2">#{t.name}</span>
                ))}
              </div>
            </div>
          ) : null}

          {related.length > 0 ? (
            <div className="mt-12 border-t border-line pt-8">
              <div className="flex items-center justify-between gap-4">
                <h2 className="text-xl font-semibold text-ink">More insights</h2>
                <Link to="/insights" className="text-sm font-medium text-brand hover:underline">View all</Link>
              </div>
              <div className="mt-5 grid gap-4 sm:grid-cols-2">
                {related.map((r) => (
                  <Link key={r.slug} to="/insights/$slug" params={{ slug: r.slug }} className="rounded-xl border border-line bg-surface p-4 hover:border-brand/30 hover:bg-surface-2">
                    <p className="text-xs text-ink-3">{formatArticleDate(r.publishedAt) ?? 'Article'}</p>
                    <p className="mt-2 font-medium text-ink">{r.title}</p>
                    {r.excerpt ? <p className="mt-2 text-sm text-ink-2 line-clamp-2">{r.excerpt}</p> : null}
                  </Link>
                ))}
              </div>
            </div>
          ) : null}
        </div>
      </Container>
    </article>
  )
}
