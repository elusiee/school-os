import { useEffect, useState } from 'react'
import { BookOpen, Plus, Trash2, ExternalLink } from 'lucide-react'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { Card, Badge, Field, Input, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { useToasts } from '@/stores/toast'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { config } from '@/lib/config'
import {
  getDocsFiles, saveDocsFile, deleteDocsFile,
  type Article, type ArticleBlock,
} from '@/lib/api/docs'

type EditorArticle = Omit<Article, 'blocks'> & { blocksText: string }

const GROUPS: { value: Article['group']; label: string }[] = [
  { value: 'start', label: 'Start here' },
  { value: 'access', label: 'Roles & access' },
  { value: 'modules', label: 'Module guides' },
  { value: 'workflows', label: 'End-to-end workflows' },
  { value: 'help', label: 'Help & reference' },
]

const SLUG_PATTERN = /^[a-z0-9]+(?:-[a-z0-9]+)*$/

const fromArticle = (article: Article): EditorArticle => ({
  slug: article.slug,
  title: article.title,
  group: article.group,
  order: article.order,
  summary: article.summary,
  evidence: article.evidence,
  tags: [...article.tags],
  blocksText: JSON.stringify(article.blocks ?? [], null, 2),
})

const nextArticleSlug = (existing: string[]) => {
  const used = new Set(existing)
  let n = 1
  while (used.has(`new-article-${n}`)) n += 1
  return `new-article-${n}`
}

const blankArticle = (slug: string): EditorArticle => ({
  slug,
  title: '',
  group: 'start',
  order: 999,
  summary: '',
  evidence: '',
  tags: [],
  blocksText: JSON.stringify([{ type: 'lead', text: 'Write a short introduction for this article.' }], null, 2),
})

/** Local validation so malformed JSON never reaches the file API. */
function parseBlocks(text: string): { blocks: ArticleBlock[] } | { error: string } {
  let value: unknown
  try {
    value = JSON.parse(text)
  } catch (e) {
    const detail = e instanceof Error ? e.message : 'unknown error'
    return { error: `Blocks JSON could not be parsed (${detail}).` }
  }
  if (!value || typeof value !== 'object' || !Array.isArray(value)) {
    return { error: 'Blocks must be a JSON array of block objects.' }
  }
  for (let i = 0; i < value.length; i += 1) {
    const block: unknown = value[i]
    if (!block || typeof block !== 'object' || Array.isArray(block)) {
      return { error: `Block ${i + 1} must be an object.` }
    }
    const type = (block as Record<string, unknown>).type
    if (typeof type !== 'string' || !type.trim()) {
      return { error: `Block ${i + 1} needs a non-empty "type" (for example "lead").` }
    }
  }
  return { blocks: value as ArticleBlock[] }
}

export function DocsPage() {
  const { has } = useAdminPermissions()
  const { push: toast } = useToasts()
  const canView = has('PLATFORM_DOCS_VIEW')
  const canManage = has('PLATFORM_DOCS_MANAGE')

  const [articles, setArticles] = useState<EditorArticle[]>([])
  const [savedSlugs, setSavedSlugs] = useState<Set<string>>(new Set())
  const [selectedIndex, setSelectedIndex] = useState(0)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [blockError, setBlockError] = useState<string | null>(null)
  const [confirmDelete, setConfirmDelete] = useState(false)

  const load = async () => {
    setLoading(true)
    setError(null)
    setBlockError(null)
    try {
      const { articles: loaded } = await getDocsFiles()
      setArticles(loaded.map(fromArticle))
      setSavedSlugs(new Set(loaded.map((a) => a.slug)))
      setSelectedIndex((i) => Math.min(i, Math.max(0, loaded.length - 1)))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not load documentation files.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { if (canView) void load() }, [canView])

  const selected = articles[selectedIndex] ?? null
  // Safe rename behavior: the slug stays editable until the first save, then it is
  // locked. Renaming an existing file would require a save + delete pair; instead
  // the UI asks the admin to delete and recreate the article under the new slug.
  const slugIsLocked = !!selected && savedSlugs.has(selected.slug)

  const updateSelected = (patch: Partial<EditorArticle>) => {
    setArticles((prev) => prev.map((a, i) => i === selectedIndex ? { ...a, ...patch } : a))
  }

  const addArticle = () => {
    const slug = nextArticleSlug(articles.map((a) => a.slug))
    setArticles([...articles, blankArticle(slug)])
    setSelectedIndex(articles.length)
    setError(null)
    setBlockError(null)
  }

  const save = async () => {
    if (!selected) return
    setError(null)
    setBlockError(null)

    const slug = selected.slug.trim()
    if (!slug) {
      setError('A slug is required before saving.')
      return
    }
    if (!slugIsLocked) {
      if (!SLUG_PATTERN.test(slug)) {
        setError('Use lowercase letters, numbers and hyphens for the slug (for example "getting-started").')
        return
      }
      if (articles.some((a, i) => i !== selectedIndex && a.slug === slug)) {
        setError(`An article with the slug "${slug}" already exists.`)
        return
      }
    }

    const parsed = parseBlocks(selected.blocksText)
    if ('error' in parsed) {
      setBlockError(parsed.error)
      setError(parsed.error)
      return
    }

    const article: Article = {
      slug,
      title: selected.title,
      group: selected.group,
      order: selected.order,
      summary: selected.summary,
      evidence: selected.evidence,
      tags: selected.tags,
      blocks: parsed.blocks,
    }

    setSaving(true)
    try {
      const saved = await saveDocsFile(slug, article)
      setArticles((prev) => prev.map((a, i) => i === selectedIndex ? fromArticle(saved) : a))
      setSavedSlugs((prev) => new Set(prev).add(saved.slug))
      toast(`Saved ${saved.slug} to the handbook.`, 'ok')
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not save the article.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setSaving(false)
    }
  }

  const removeSelected = async () => {
    if (!selected) return
    const { slug } = selected
    setError(null)
    if (savedSlugs.has(slug)) {
      try {
        await deleteDocsFile(slug)
      } catch (e) {
        const message = e instanceof Error ? e.message : `Could not delete ${slug}.`
        setError(message)
        toast(message, 'danger')
        return
      }
    }
    setArticles((prev) => prev.filter((_, i) => i !== selectedIndex))
    setSavedSlugs((prev) => {
      const next = new Set(prev)
      next.delete(slug)
      return next
    })
    setSelectedIndex((i) => Math.max(0, Math.min(i, articles.length - 2)))
    setBlockError(null)
    toast(`Removed ${slug} from the handbook.`, 'ok')
  }

  if (!canView) return <ErrorState error="PLATFORM_DOCS_VIEW is required to open the handbook editor." />

  return (
    <>
      <PageHeader
        title="Documentation"
        description="Edit handbook articles as JSON files. Saving writes the file directly; there is no separate publishing step."
        actions={(
          <div className="flex flex-wrap gap-2">
            {canManage && <Button onClick={addArticle}><Plus className="h-4 w-4" />Add article</Button>}
            <Button asChild variant="ghost"><a href={`${config.docsPortalUrl}/`} target="_blank" rel="noreferrer"><ExternalLink className="h-4 w-4" />View handbook</a></Button>
          </div>
        )}
      />

      {!loading && !error && articles.length > 0 && (
        <Card className="mb-4 flex flex-wrap items-center gap-3 p-4 text-sm">
          <Badge tone="brand">Handbook files</Badge>
          <span>{articles.length} {articles.length === 1 ? 'article' : 'articles'} loaded</span>
          <span className="text-ink-3">A slug is fixed after the first save. Delete and recreate an article to rename it.</span>
        </Card>
      )}
      {error && articles.length > 0 && (
        <div role="alert" className="mb-4 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>
      )}

      {loading ? <p className="text-ink-3">Loading handbook files…</p>
        : error && articles.length === 0 ? <ErrorState error={error} onRetry={load} />
        : articles.length === 0 ? (
          <EmptyState
            title="No articles yet"
            description="Add the first article, edit its JSON blocks, then save it to the handbook."
            action={canManage ? <Button onClick={addArticle}><Plus className="h-4 w-4" />Add the first article</Button> : null}
          />
        )
        : (
          <div className="grid gap-4 lg:grid-cols-[16rem_1fr]">
            <Card className="p-2">
              <Button variant="ghost" size="sm" className="w-full justify-start" onClick={addArticle} disabled={!canManage}>
                <Plus className="h-4 w-4" />Add article
              </Button>
              <ul className="mt-2 space-y-1">
                {articles.map((a, i) => (
                  <li key={`${a.slug}-${i}`}>
                    <button
                      onClick={() => { setSelectedIndex(i); setBlockError(null) }}
                      className={`w-full truncate rounded-lg px-2 py-1.5 text-left text-sm ${i === selectedIndex ? 'bg-surface-2 font-medium' : 'hover:bg-surface-2'}`}
                    >{a.title || a.slug || 'Untitled'}</button>
                  </li>
                ))}
              </ul>
            </Card>

            {selected && (
              <Card className="space-y-4 p-4">
                <div className="grid gap-4 sm:grid-cols-2">
                  <Field id="docs-title" label="Title" required>
                    {(a) => <Input {...a} value={selected.title} onChange={(e) => updateSelected({ title: e.target.value })} disabled={!canManage} />}
                  </Field>
                  <Field
                    id="docs-slug"
                    label="Slug"
                    required
                    hint={slugIsLocked ? 'Fixed after the first save. Delete and recreate this article to rename it.' : 'Lowercase letters, numbers and hyphens.'}
                  >
                    {(a) => <Input {...a} value={selected.slug} onChange={(e) => updateSelected({ slug: e.target.value.toLowerCase() })} disabled={!canManage || slugIsLocked} />}
                  </Field>
                  <Field id="docs-group" label="Group">
                    {(a) => (
                      <Select {...a} value={selected.group} onChange={(e) => updateSelected({ group: e.target.value as Article['group'] })} disabled={!canManage}>
                        {GROUPS.map((g) => <option key={g.value} value={g.value}>{g.label}</option>)}
                      </Select>
                    )}
                  </Field>
                  <Field id="docs-order" label="Order">
                    {(a) => <Input {...a} type="number" value={selected.order} onChange={(e) => updateSelected({ order: Number(e.target.value) })} disabled={!canManage} />}
                  </Field>
                </div>
                <Field id="docs-summary" label="Summary">
                  {(a) => <Input {...a} value={selected.summary} onChange={(e) => updateSelected({ summary: e.target.value })} disabled={!canManage} />}
                </Field>
                <Field id="docs-evidence" label="Evidence">
                  {(a) => <Input {...a} value={selected.evidence} onChange={(e) => updateSelected({ evidence: e.target.value })} disabled={!canManage} />}
                </Field>
                <Field id="docs-tags" label="Tags" hint="Comma separated">
                  {(a) => <Input {...a} value={selected.tags.join(', ')} onChange={(e) => updateSelected({ tags: e.target.value.split(',').map((t) => t.trim()).filter(Boolean) })} disabled={!canManage} />}
                </Field>
                <Field
                  id="docs-blocks"
                  label="Blocks (JSON)"
                  hint='Array of block objects, e.g. [{"type":"lead","text":"Intro"}]. Inline text markup: **bold**, *italic*, `code`, [label](target). No raw HTML.'
                  error={blockError ?? undefined}
                >
                  {(a) => (
                    <Textarea
                      {...a}
                      rows={18}
                      className="font-mono text-xs"
                      value={selected.blocksText}
                      onChange={(e) => { setBlockError(null); updateSelected({ blocksText: e.target.value }) }}
                      disabled={!canManage}
                    />
                  )}
                </Field>
                <div className="flex flex-wrap gap-2">
                  {canManage && <Button onClick={save} loading={saving}>Save to handbook</Button>}
                  {canManage && <Button variant="ghost" onClick={() => setConfirmDelete(true)}><Trash2 className="h-4 w-4" />Delete article</Button>}
                  <Button asChild variant="ghost"><a href={`${config.docsPortalUrl}/#/${selected.slug}`} target="_blank" rel="noreferrer"><BookOpen className="h-4 w-4" />Open in handbook</a></Button>
                </div>
              </Card>
            )}
          </div>
        )}

      <ConfirmDialog
        open={confirmDelete}
        onOpenChange={setConfirmDelete}
        title="Delete this article?"
        description={slugIsLocked
          ? `The file for "${selected?.slug}" will be deleted from the handbook. This cannot be undone.`
          : 'This article has not been saved yet. It will be removed from the editor.'}
        confirmLabel="Delete article"
        danger
        onConfirm={removeSelected}
      />
    </>
  )
}
