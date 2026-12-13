import { useEffect, useMemo, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { useQuery } from '@tanstack/react-query'
import { Container } from '@/public-site/components/ui/container'
import { Button } from '@/public-site/components/ui/button'
import { applyMeta } from '@/public-site/app/meta'
import { config } from '@/public-site/lib/config'
import {
  listArticles,
  listArticleCategories,
  resolvePublicMediaUrl,
  formatArticleDate,
  type PublicArticleListItem,
  type PublicTaxonomy,
} from '@/public-site/lib/api/articles'

function ArticleCard({ article, featured = false }: { article: PublicArticleListItem; featured?: boolean }) {
  const cover = resolvePublicMediaUrl(article.coverImageUrl ?? article.coverMediaKey ?? null)
  const date = formatArticleDate(article.publishedAt)
  return (
    <article className={`group overflow-hidden rounded-2xl border border-line bg-surface shadow-sm ${featured ? 'grid md:grid-cols-2' : 'flex flex-col'}`}>
      <Link to="/insights/$slug" params={{ slug: article.slug }} className={`block overflow-hidden bg-surface-2 ${featured ? 'min-h-[260px]' : 'aspect-[16/9]'}`} aria-label={article.title}>
        {cover ? (
          <img src={cover} alt={article.title} className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-[1.02]" loading="lazy" />
        ) : (
          <div className="flex h-full w-full items-center justify-center bg-gradient-to-br from-brand/10 to-surface-2 text-sm text-ink-3">
            School OS Insights
          </div>
        )}
      </Link>
      <div className={`flex flex-col ${featured ? 'justify-center p-6 lg:p-8' : 'p-5'}`}>
        <div className="mb-3 flex flex-wrap items-center gap-2 text-xs text-ink-3">
          {article.featured ? <span className="rounded-full bg-brand/10 px-2.5 py-1 font-medium text-brand">Featured</span> : null}
          {(article.categories ?? []).slice(0, 2).map((c) => (
            <a key={c.slug} href={`/insights?category=${encodeURIComponent(c.slug)}`} className="rounded-full bg-surface-2 px-2.5 py-1 font-medium text-ink-2 hover:text-brand">{c.name}</a>
          ))}
        </div>
        <h2 className={`${featured ? 'text-2xl lg:text-3xl' : 'text-xl'} font-semibold tracking-tight text-ink`}>
          <Link to="/insights/$slug" params={{ slug: article.slug }} className="hover:text-brand">
            {article.title}
          </Link>
        </h2>
        {article.excerpt ? <p className="mt-3 text-sm leading-6 text-ink-2 line-clamp-3">{article.excerpt}</p> : null}
        <div className="mt-4 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-ink-3">
          {article.authorName ? <span>{article.authorName}</span> : null}
          {article.authorName && date ? <span aria-hidden="true">•</span> : null}
          {date ? <time dateTime={article.publishedAt ?? undefined}>{date}</time> : null}
        </div>
        <div className="mt-5">
          <Link to="/insights/$slug" params={{ slug: article.slug }} className="text-sm font-medium text-brand hover:underline">
            Read article
          </Link>
        </div>
      </div>
    </article>
  )
}

export function InsightsPage() {
  const params = new URLSearchParams(typeof window !== 'undefined' ? window.location.search : '')
  const initialQ = params.get('q') ?? ''
  const initialCategory = params.get('category') ?? ''
  const [q, setQ] = useState(initialQ)
  const [searchInput, setSearchInput] = useState(initialQ)
  const [category, setCategory] = useState(initialCategory)
  const [page, setPage] = useState(1)
  const pageSize = 9

  useEffect(() => {
    applyMeta({
      title: 'Insights | School OS',
      description: 'Articles and practical guidance for school leaders on operations, admissions, academics, finance, and communication.',
      canonical: `${config.siteUrl}/insights`,
      og: { title: 'Insights | School OS', description: 'Articles and practical guidance for school leaders.', type: 'website' },
      noIndex: false,
    })
  }, [])

  const categoriesQuery = useQuery({
    queryKey: ['public-article-categories'],
    queryFn: listArticleCategories,
    staleTime: 5 * 60 * 1000,
  })

  const articlesQuery = useQuery({
    queryKey: ['public-articles', { q, category, page, pageSize }],
    queryFn: () => listArticles({ q: q || undefined, category: category || undefined, page, size: pageSize }),
  })

  const items = articlesQuery.data?.items ?? []
  const totalPages = articlesQuery.data?.totalPages
  const hasMore = typeof totalPages === 'number' ? page < totalPages : items.length === pageSize

  const featured = useMemo(() => (!q && !category && page === 1 ? items.find((a) => a.featured) : undefined), [items, q, category, page])
  const listItems = useMemo(() => (featured ? items.filter((a) => a.slug !== featured.slug) : items), [items, featured])
  const categories = (categoriesQuery.data ?? []) as PublicTaxonomy[]

  const onSearch = (e: React.FormEvent) => {
    e.preventDefault()
    setPage(1)
    setQ(searchInput.trim())
  }

  return (
    <section className="py-12 lg:py-20">
      <Container>
        <div className="mx-auto max-w-3xl text-center">
          <p className="text-sm font-semibold uppercase tracking-[0.18em] text-brand">School OS Blog</p>
          <h1 className="mt-3 text-3xl font-bold tracking-tight text-ink sm:text-4xl lg:text-5xl">Insights for modern schools</h1>
          <p className="mt-4 text-lg text-ink-2">
            Practical guidance for school leaders on admissions, academics, finance, communication, and running a better school operation.
          </p>
        </div>

        <div className="mt-10 rounded-2xl border border-line bg-surface p-4 sm:p-5">
          <form onSubmit={onSearch} className="grid gap-3 md:grid-cols-[1fr_220px_auto_auto]">
            <label className="block">
              <span className="sr-only">Search articles</span>
              <input
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                placeholder="Search articles"
                className="h-10 w-full rounded-lg border border-line bg-bg px-3 text-sm text-ink placeholder:text-ink-3"
              />
            </label>
            <label className="block">
              <span className="sr-only">Category</span>
              <select
                value={category}
                onChange={(e) => { setCategory(e.target.value); setPage(1) }}
                className="h-10 w-full rounded-lg border border-line bg-bg px-3 text-sm text-ink"
              >
                <option value="">All categories</option>
                {categories.map((c) => <option key={c.slug} value={c.slug}>{c.name}</option>)}
              </select>
            </label>
            <Button type="submit" variant="secondary">Search</Button>
            {(q || category) ? (
              <Button type="button" variant="ghost" onClick={() => { setSearchInput(''); setQ(''); setCategory(''); setPage(1) }}>Clear</Button>
            ) : <div />}
          </form>
          {categoriesQuery.isError ? <p className="mt-3 text-xs text-ink-3">Categories could not be loaded right now.</p> : null}
        </div>

        <div className="mt-10">
          {articlesQuery.isLoading ? (
            <div className="grid gap-6 md:grid-cols-2 xl:grid-cols-3">
              {Array.from({ length: 6 }).map((_, i) => (
                <div key={i} className="overflow-hidden rounded-2xl border border-line bg-surface">
                  <div className="aspect-[16/9] animate-pulse bg-surface-2" />
                  <div className="space-y-3 p-5">
                    <div className="h-4 w-24 animate-pulse rounded bg-surface-2" />
                    <div className="h-6 w-3/4 animate-pulse rounded bg-surface-2" />
                    <div className="h-4 w-full animate-pulse rounded bg-surface-2" />
                    <div className="h-4 w-2/3 animate-pulse rounded bg-surface-2" />
                  </div>
                </div>
              ))}
            </div>
          ) : articlesQuery.isError ? (
            <div className="rounded-2xl border border-line bg-surface p-8 text-center">
              <h2 className="text-xl font-semibold text-ink">Insights are temporarily unavailable</h2>
              <p className="mt-2 text-sm text-ink-2">We couldn&rsquo;t load articles right now. Please try again in a moment.</p>
              <div className="mt-5 flex justify-center gap-3">
                <Button variant="secondary" onClick={() => void articlesQuery.refetch()}>Try again</Button>
                <Button asChild><Link to="/contact">Contact us</Link></Button>
              </div>
            </div>
          ) : items.length === 0 ? (
            <div className="rounded-2xl border border-line bg-surface p-8 text-center">
              <h2 className="text-xl font-semibold text-ink">{q || category ? 'No articles found' : 'No articles yet'}</h2>
              <p className="mt-2 text-sm text-ink-2">
                {q || category
                  ? 'Try a different search or category filter.'
                  : 'Published articles will appear here when they are available.'}
              </p>
              {(q || category) ? <div className="mt-5"><Button variant="secondary" onClick={() => { setSearchInput(''); setQ(''); setCategory(''); setPage(1) }}>Clear filters</Button></div> : null}
            </div>
          ) : (
            <div className="space-y-8">
              {featured ? <ArticleCard article={featured} featured /> : null}
              {listItems.length > 0 ? (
                <div className="grid gap-6 md:grid-cols-2 xl:grid-cols-3">
                  {listItems.map((article) => <ArticleCard key={article.slug} article={article} />)}
                </div>
              ) : null}
              <div className="flex items-center justify-between gap-4 border-t border-line pt-6">
                <p className="text-sm text-ink-3">
                  {typeof articlesQuery.data?.total === 'number' ? `${articlesQuery.data.total} article${articlesQuery.data.total === 1 ? '' : 's'}` : `Page ${page}`}
                </p>
                <div className="flex gap-2">
                  <Button variant="secondary" disabled={page <= 1 || articlesQuery.isFetching} onClick={() => setPage((p) => Math.max(1, p - 1))}>Previous</Button>
                  <Button variant="secondary" disabled={!hasMore || articlesQuery.isFetching} onClick={() => setPage((p) => p + 1)}>Next</Button>
                </div>
              </div>
            </div>
          )}
        </div>
      </Container>
    </section>
  )
}
