import { Link } from '@tanstack/react-router'
import { ArrowLeft } from 'lucide-react'
import { config } from '@/lib/config'
import { cn } from '@/lib/utils'
import { Card, Skeleton } from '@/components/ui/primitives'
import { EmptyState, ErrorState } from '@/components/ui/states'
import { useDocument, useDocuments1 } from '@/lib/api/generated/endpoints/public-legal-controller/public-legal-controller'
import { SchoolLogo } from '@/features/branding/school-logo'
import { PublicDataRequestForm } from './data-request-form'
import { RichText } from './rich-text'
import { plainDate } from './dates'

const base = (slug?: string) => (slug ? `/${slug}` : '')
export const policiesPath = (slug?: string) => `${base(slug)}/policies`
export const policyPath = (slug: string | undefined, key: string) => `${base(slug)}/policies/${encodeURIComponent(key)}`
export const privacyRequestPath = (slug?: string) => `${base(slug)}/privacy-request`

/** Small row of links under the sign-in and registration forms. */
export function LegalLinks({ slug, className }: { slug?: string; className?: string }) {
  return (
    <nav aria-label="Legal" className={cn('flex flex-wrap gap-x-4 gap-y-1 text-xs text-ink-3', className)}>
      <Link to={policiesPath(slug) as never} className="hover:text-ink hover:underline">Terms and privacy</Link>
      <Link to={privacyRequestPath(slug) as never} className="hover:text-ink hover:underline">Data and privacy requests</Link>
    </nav>
  )
}

function PublicShell({ slug, title, back, children }: { slug?: string; title: string; back?: { to: string; label: string }; children: React.ReactNode }) {
  return (
    <div className="min-h-full bg-bg">
      <header className="border-b border-line bg-surface">
        <div className="mx-auto flex max-w-3xl items-center gap-2.5 px-4 py-3">
          <div className="flex h-8 w-8 items-center justify-center overflow-hidden rounded-lg bg-brand text-brand-ink">
            <SchoolLogo slug={slug} className="h-full w-full object-contain" fallback={<svg viewBox="0 0 100 100" className="h-4 w-4"><path d="M50 22 78 74H64L50 46 36 74H22z" fill="currentColor" /></svg>} />
          </div>
          <span className="text-sm font-semibold text-ink">{config.appName}</span>
        </div>
      </header>
      <main className="mx-auto max-w-3xl px-4 py-8">
        {back && <Link to={back.to as never} className="mb-4 inline-flex items-center gap-1 text-sm text-brand hover:underline"><ArrowLeft className="h-4 w-4" aria-hidden />{back.label}</Link>}
        <h1 className="mb-6 text-2xl font-semibold tracking-tight text-ink">{title}</h1>
        {children}
      </main>
    </div>
  )
}

export function PoliciesPage({ slug }: { slug?: string }) {
  const list = useDocuments1({ query: { retry: false } })
  const rows = list.data ?? []
  return (
    <PublicShell slug={slug} title="Terms and privacy">
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : list.isPending ? <Skeleton className="h-24 w-full" />
        : rows.length === 0 ? <EmptyState title="No documents are published yet" />
        : (
          <ul className="space-y-3">
            {rows.map((d) => (
              <li key={d.key}>
                <Card className="p-4">
                  <Link to={policyPath(slug, d.key ?? '') as never} className="font-medium text-brand hover:underline">{d.title}</Link>
                  <p className="mt-1 text-xs text-ink-3">{[d.category, d.versionLabel && `Version ${d.versionLabel}`, d.effectiveDate && `Effective ${plainDate(d.effectiveDate)}`].filter(Boolean).join(' · ')}</p>
                </Card>
              </li>
            ))}
          </ul>
        )}
      <p className="mt-8 text-sm text-ink-2">Want a copy of your data, a correction or a deletion? <Link to={privacyRequestPath(slug) as never} className="font-medium text-brand hover:underline">Send a request</Link>.</p>
    </PublicShell>
  )
}

/** The text of one document. Shared by the public page and the in-app reader. */
export function DocumentBody({ docKey, version }: { docKey: string; version?: string }) {
  const doc = useDocument(docKey, version ? { version } : undefined, { query: { retry: false } })
  if (doc.isError) return <ErrorState error={doc.error} onRetry={() => doc.refetch()} />
  if (doc.isPending) return <div className="space-y-2"><Skeleton className="h-4 w-1/3" /><Skeleton className="h-4 w-full" /><Skeleton className="h-4 w-5/6" /></div>
  const d = doc.data
  return (
    <article>
      <p className="mb-3 text-xs text-ink-3">{[d.versionLabel && `Version ${d.versionLabel}`, d.effectiveDate && `Effective ${plainDate(d.effectiveDate)}`].filter(Boolean).join(' · ')}</p>
      <RichText content={d.content ?? ''} format={d.format} />
    </article>
  )
}

export function PolicyPage({ slug, docKey }: { slug?: string; docKey: string }) {
  const doc = useDocument(docKey, undefined, { query: { retry: false } })
  return (
    <PublicShell slug={slug} title={doc.data?.title ?? 'Document'} back={{ to: policiesPath(slug), label: 'All documents' }}>
      <Card className="p-5"><DocumentBody docKey={docKey} /></Card>
    </PublicShell>
  )
}

export function PrivacyRequestPage({ slug }: { slug?: string }) {
  return (
    <PublicShell slug={slug} title="Data and privacy request" back={{ to: policiesPath(slug), label: 'Terms and privacy' }}>
      <p className="mb-5 text-sm text-ink-2">Ask to see, correct, move or delete the personal information a school holds about you or your child. We will send you a reference number.</p>
      <Card className="p-5"><PublicDataRequestForm /></Card>
    </PublicShell>
  )
}
