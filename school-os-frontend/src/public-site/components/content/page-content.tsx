import React from 'react'
import { Image as LucideImage, Layout as LucideLayout } from 'lucide-react'
import { Card, CardDescription, CardFooter, CardHeader, CardTitle } from '@/public-site/components/ui/card'
import { Button } from '@/public-site/components/ui/button'

interface Block {
  type: string
  [key: string]: unknown
}

function asString(value: unknown, fallback = ''): string {
  if (value === null || value === undefined) return fallback
  return String(value)
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value)
}

function blockProps(block: Block): Record<string, unknown> {
  // v2 envelope support: {type, props:{...}}; v1 legacy: flat block
  if (isRecord(block.props)) return block.props
  return block as unknown as Record<string, unknown>
}

function safeHref(href: string): string | null {
  const trimmed = href.trim()
  if (!trimmed) return null
  if (trimmed.startsWith('/') && !trimmed.startsWith('//')) return trimmed
  if (trimmed.startsWith('#')) return trimmed
  try {
    const url = new URL(trimmed)
    if (['http:', 'https:', 'mailto:', 'tel:'].includes(url.protocol)) return trimmed
  } catch { /* ignore */ }
  return null
}

function safeImageSrc(src: string): string | null {
  const trimmed = src.trim()
  if (!trimmed) return null
  if (trimmed.startsWith('/') && !trimmed.startsWith('//')) return trimmed
  try {
    const url = new URL(trimmed)
    if (['http:', 'https:'].includes(url.protocol)) return trimmed
  } catch { /* ignore */ }
  return null
}

function renderRichTextInline(nodes: unknown, keyPrefix: string): React.ReactNode[] {
  if (!Array.isArray(nodes)) return []
  return nodes.map((node, i) => {
    if (!isRecord(node)) return null
    const key = `${keyPrefix}-${i}`
    if (node.type === 'link') {
      const href = safeHref(asString(node.href))
      const children = renderRichTextInline(node.children, key)
      if (!href) return <span key={key}>{children}</span>
      const external = /^https?:/i.test(href)
      return <a key={key} href={href} className="text-brand underline underline-offset-2" target={external ? '_blank' : undefined} rel={external ? 'noopener noreferrer' : undefined}>{children}</a>
    }
    const text = asString(node.text)
    const marks = Array.isArray(node.marks) ? node.marks.filter((m): m is string => typeof m === 'string') : []
    let el: React.ReactNode = text
    for (const mark of marks) {
      if (mark === 'bold') el = <strong>{el}</strong>
      else if (mark === 'italic') el = <em>{el}</em>
      else if (mark === 'underline') el = <u>{el}</u>
      else if (mark === 'inline_code') el = <code className="rounded bg-surface-2 px-1 py-0.5 text-[0.9em]">{el}</code>
    }
    return <React.Fragment key={key}>{el}</React.Fragment>
  })
}

function renderRichTextBlocks(doc: unknown, keyPrefix: string): React.ReactNode[] {
  if (!Array.isArray(doc)) return []
  return doc.map((node, i) => {
    if (!isRecord(node)) return null
    const key = `${keyPrefix}-${i}`
    const type = asString(node.type)
    switch (type) {
      case 'paragraph':
        return <p key={key} className="my-4 leading-relaxed text-ink-2">{renderRichTextInline(node.children, key)}</p>
      case 'heading': {
        const level = typeof node.level === 'number' ? node.level : 2
        const cls = 'mt-8 mb-3 font-bold tracking-tight text-ink ' + (level === 2 ? 'text-2xl' : level === 3 ? 'text-xl' : 'text-lg')
        if (level === 4) return <h4 key={key} className={cls}>{renderRichTextInline(node.children, key)}</h4>
        if (level === 3) return <h3 key={key} className={cls}>{renderRichTextInline(node.children, key)}</h3>
        return <h2 key={key} className={cls}>{renderRichTextInline(node.children, key)}</h2>
      }
      case 'blockquote':
        return <blockquote key={key} className="my-4 border-l-4 border-brand/40 pl-4 italic text-ink-2">{renderRichTextBlocks(node.children, key)}</blockquote>
      case 'ordered_list':
        return <ol key={key} className="my-4 list-decimal pl-6 text-ink-2 space-y-1">{Array.isArray(node.items) ? node.items.map((it, j) => isRecord(it) ? <li key={`${key}-${j}`}>{renderRichTextInline(it.children, `${key}-${j}`)}</li> : null) : null}</ol>
      case 'bullet_list':
        return <ul key={key} className="my-4 list-disc pl-6 text-ink-2 space-y-1">{Array.isArray(node.items) ? node.items.map((it, j) => isRecord(it) ? <li key={`${key}-${j}`}>{renderRichTextInline(it.children, `${key}-${j}`)}</li> : null) : null}</ul>
      default:
        return null
    }
  })
}

function renderRichTextBlock(block: Block): React.ReactNode {
  const props = blockProps(block)
  const content = props.content
  const root = isRecord(content) ? content : null
  const doc = root && root.format === 'cms-richtext-v1' && Array.isArray(root.doc) ? root.doc : null
  if (!doc) {
    return (
      <section className="py-8" key="rich_text_invalid">
        <Card className="border-dashed"><CardHeader><CardTitle>Invalid rich text block</CardTitle></CardHeader></Card>
      </section>
    )
  }
  return (
    <section className="py-8" key="rich_text">
      <div className="mx-auto max-w-3xl">{renderRichTextBlocks(doc, 'rt')}</div>
    </section>
  )
}

function renderBlock(block: Block): React.ReactNode {
  const p = blockProps(block)
  switch (block.type) {
    case 'hero':
      return (
        <section className="py-16 lg:py-24 text-center" key="hero">
          <h1 className="text-4xl lg:text-6xl font-bold tracking-tight text-ink">
            {asString(p.heading, 'School OS')}
          </h1>
          {(() => {
            const subheading = asString(p.subheading)
            return subheading ? (
              <p className="mt-6 text-lg leading-relaxed text-ink-2 max-w-2xl mx-auto">
                {subheading}
              </p>
            ) : null
          })()}
          {(() => {
            const ctaLabel = asString(p.ctaLabel)
            const primaryUrl = safeHref(asString(p.ctaUrl))
            const secondaryLabel = asString(p.secondaryLabel)
            const secondaryUrl = safeHref(asString(p.secondaryUrl))
            const fallbackSecondary = !secondaryLabel && !secondaryUrl
            const showPrimary = Boolean(ctaLabel && primaryUrl)
            const showSecondary = Boolean(secondaryLabel && secondaryUrl) || (showPrimary && fallbackSecondary)
            const resolvedSecondaryLabel = secondaryLabel || 'Get in touch'
            const resolvedSecondaryUrl = secondaryUrl || '/contact'
            if (!showPrimary && !showSecondary) return null
            return (
              <div className="mt-10 flex justify-center gap-3" key="cta">
                {showPrimary ? (
                  <Button asChild>
                    <a href={primaryUrl!}>{ctaLabel}</a>
                  </Button>
                ) : null}
                {showSecondary ? (
                  <Button variant="ghost" asChild>
                    <a href={resolvedSecondaryUrl}>{resolvedSecondaryLabel}</a>
                  </Button>
                ) : null}
              </div>
            )
          })()}
        </section>
      )
    case 'text':
      return (
        <section className="py-12" key="text">
          <div className="mx-auto max-w-3xl">
            <p className="text-lg leading-relaxed text-ink-2 whitespace-pre-line">
              {asString(p.content)}
            </p>
          </div>
        </section>
      )
    case 'heading':
      return (
        <section className="py-8" key="heading">
          <h2 className="text-3xl font-bold tracking-tight text-ink">{asString(p.text)}</h2>
        </section>
      )
    case 'features':
      return (
        <section className="py-16 border-t border-line" key="features">
          <div className="mx-auto max-w-6xl px-4 sm:px-6 lg:px-8">
            <div className="grid gap-6 lg:grid-cols-3">
              {(Array.isArray(p.items) ? p.items : []).map((item, i) => {
                const it = isRecord(item) ? item : {}
                const actionLabel = asString(it.actionLabel)
                const actionUrl = safeHref(asString(it.actionUrl))
                return (
                  <Card key={i} className="p-5">
                    <CardHeader>
                      {it.icon ? <LucideLayout className="h-5 w-5 text-brand mb-3" /> : null}
                      <CardTitle>{asString(it.title)}</CardTitle>
                      <CardDescription>{asString(it.description)}</CardDescription>
                    </CardHeader>
                    {actionLabel && actionUrl && (
                      <CardFooter key="footer">
                        <Button size="sm" asChild variant="ghost">
                          <a href={actionUrl}>{actionLabel}</a>
                        </Button>
                      </CardFooter>
                    )}
                  </Card>
                )
              })}
            </div>
          </div>
        </section>
      )
    case 'cta':
      return (
        <section className="py-20 border-t border-line" key="cta">
          <div className="mx-auto max-w-3xl px-4 sm:px-6 lg:px-8 text-center">
            <h2 className="text-3xl font-bold tracking-tight text-ink">
              {asString(p.heading, 'Ready to get started?')}
            </h2>
            <p className="mt-4 text-lg text-ink-2">{asString(p.text)}</p>
            <div className="mt-10 flex flex-col sm:flex-row justify-center gap-3">
              {(() => {
                const primaryLabel = asString(p.primaryLabel)
                const primaryUrl = safeHref(asString(p.primaryUrl))
                return primaryLabel && primaryUrl ? (
                  <Button key="primary" asChild>
                    <a href={primaryUrl}>{primaryLabel}</a>
                  </Button>
                ) : null
              })()}
              {(() => {
                const secondaryLabel = asString(p.secondaryLabel)
                const secondaryUrl = safeHref(asString(p.secondaryUrl))
                return secondaryLabel && secondaryUrl ? (
                  <Button key="secondary" variant="ghost" asChild>
                    <a href={secondaryUrl}>{secondaryLabel}</a>
                  </Button>
                ) : null
              })()}
            </div>
          </div>
        </section>
      )
    case 'image':
      return (() => {
        const src = safeImageSrc(asString(p.src))
        if (!src) {
          return (
            <section className="py-8" key="image-invalid">
              <Card className="border-dashed"><CardHeader><CardTitle>Missing or unsafe image URL.</CardTitle></CardHeader></Card>
            </section>
          )
        }
        const caption = asString(p.caption)
        return (
          <figure className="my-12" key="image">
            <img
              src={src}
              alt={asString(p.alt)}
              className="max-w-full h-auto rounded-lg border border-line"
              loading="lazy"
              decoding="async"
            />
            {caption ? (
              <figcaption className="mt-3 text-center text-sm text-ink-3">
                {caption}
              </figcaption>
            ) : null}
          </figure>
        )
      })()
    case 'rich_text':
      return renderRichTextBlock(block)
    default:
      return (
        <section className="py-8" key="unknown">
          <Card className="border-dashed">
            <CardHeader>
              <LucideImage className="mr-2 h-4 w-4" />
              <CardTitle>Unknown block: {asString(block.type)}</CardTitle>
            </CardHeader>
          </Card>
        </section>
      )
  }
}

interface PageContentProps {
  blocks: unknown
}

export function PageContent({ blocks }: PageContentProps) {
  const items = Array.isArray(blocks) ? (blocks as Block[]) : []
  return (
    <div className="max-w-none">
      {items.map((block, i) => (
        <div key={i}>{renderBlock(block)}</div>
      ))}
    </div>
  )
}
