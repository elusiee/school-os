import { useEffect, useMemo, useState } from 'react'
import { Plus, Trash2, Save, Eye, EyeOff, Clock, RefreshCw, AlertTriangle } from 'lucide-react'
import { PageHeader, ErrorState } from '@/components/ui/states'
import { Card, Badge, Field, Input, Textarea } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { useToasts } from '@/stores/toast'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import {
  listPages, getPage, createPage, updatePage, publishPage, unpublishPage, archivePage, unarchivePage,
  listPageVersions, restorePageVersion,
  type CmsPage, type CmsPageUpsert, type CmsPageVersion,
} from '@/lib/api/cms'
import { PageBlockBuilder } from './blocks/PageBlockBuilder'

const STATUS_TONES: Record<string, 'neutral' | 'brand' | 'ok' | 'warn' | 'danger'> = {
  DRAFT: 'neutral',
  PUBLISHED: 'ok',
  ARCHIVED: 'danger',
}

type CmsPageEditor = {
  slug: string
  title: string
  seoTitle: string
  seoMetaDescription: string
  ogTitle: string
  ogDescription: string
  ogImage: string
  canonicalUrl: string
  isIndexable: boolean
  blocks: unknown
  status: string
  currentPublishedVersionId: string | null
  currentDraftVersionId: string | null
  publishedAt: string | null
  updatedAt: string | null
}

type BlocksParseResult = { ok: true; value: unknown } | { ok: false; error: string }

const DEFAULT_BLOCKS: unknown[] = [{ type: 'hero', heading: '', subheading: '' }]

const parseBlocksText = (text: string): BlocksParseResult => {
  try {
    const parsed = JSON.parse(text)
    if (!Array.isArray(parsed)) {
      return { ok: false, error: 'Blocks JSON must be an array of block objects.' }
    }
    return { ok: true, value: parsed }
  } catch (e) {
    const message = e instanceof Error ? e.message : 'Invalid JSON.'
    return { ok: false, error: `Invalid JSON: ${message}` }
  }
}

const fromDto = (p: CmsPage): CmsPageEditor => ({
  slug: p.slug,
  title: p.title,
  seoTitle: p.seoTitle ?? '',
  seoMetaDescription: p.seoMetaDescription ?? '',
  ogTitle: p.ogTitle ?? '',
  ogDescription: p.ogDescription ?? '',
  ogImage: p.ogImage ?? '',
  canonicalUrl: p.canonicalUrl ?? '',
  isIndexable: p.isIndexable ?? true,
  blocks: p.draftBlocks ?? p.publishedBlocks ?? [],
  status: p.status,
  currentPublishedVersionId: p.currentPublishedVersionId,
  currentDraftVersionId: p.currentDraftVersionId,
  publishedAt: p.publishedAt,
  updatedAt: p.updatedAt,
})

const blocksTextFromDto = (p: CmsPage): string =>
  JSON.stringify(p.draftBlocks ?? p.publishedBlocks ?? [], null, 2)

const blankEditor = (): CmsPageEditor => ({
  slug: '',
  title: '',
  seoTitle: '',
  seoMetaDescription: '',
  ogTitle: '',
  ogDescription: '',
  ogImage: '',
  canonicalUrl: '',
  isIndexable: true,
  blocks: DEFAULT_BLOCKS,
  status: 'DRAFT',
  currentPublishedVersionId: null,
  currentDraftVersionId: null,
  publishedAt: null,
  updatedAt: null,
})

const upsertFromEditor = (e: CmsPageEditor): CmsPageUpsert => ({
  slug: e.slug.trim(),
  title: e.title.trim(),
  // NOTE: backend updatePage currently ignores null metadata fields (keeps existing value).
  // We send empty string as undefined for now to avoid accidental overwrites; clearing metadata
  // requires an explicit backend contract change (see report).
  seoTitle: e.seoTitle || undefined,
  seoMetaDescription: e.seoMetaDescription || undefined,
  ogTitle: e.ogTitle || undefined,
  ogDescription: e.ogDescription || undefined,
  ogImage: e.ogImage || undefined,
  canonicalUrl: e.canonicalUrl || undefined,
  isIndexable: e.isIndexable,
  blocks: e.blocks,
})

const SLUG_PATTERN = /^[a-z0-9]+(?:-[a-z0-9]+)*$/

function displayStatusLabel(editor: CmsPageEditor): string {
  if (editor.status === 'ARCHIVED') return 'Archived'
  if (editor.status === 'PUBLISHED' && editor.currentDraftVersionId) return 'Published (draft changes)'
  if (editor.status === 'PUBLISHED') return 'Published'
  if (editor.status === 'DRAFT' && editor.currentPublishedVersionId) return 'Draft (was published)'
  return 'Draft'
}

function displayStatusTone(editor: CmsPageEditor): 'neutral' | 'brand' | 'ok' | 'warn' | 'danger' {
  if (editor.status === 'ARCHIVED') return 'danger'
  if (editor.status === 'PUBLISHED' && editor.currentDraftVersionId) return 'warn'
  if (editor.status === 'PUBLISHED') return 'ok'
  return 'neutral'
}

export function CmsPagesPage() {
  const { has } = useAdminPermissions()
  const { push: toast } = useToasts()
  const canView = has('CMS_PAGE_VIEW')
  const canCreate = has('CMS_PAGE_CREATE')
  const canEdit = has('CMS_PAGE_EDIT')
  const canPublish = has('CMS_PAGE_PUBLISH')
  const canDelete = has('CMS_PAGE_DELETE')
  const canRestore = has('CMS_REVISION_RESTORE')

  const [pages, setPages] = useState<CmsPage[]>([])
  const [selected, setSelected] = useState<CmsPageEditor | null>(null)
  const [isNew, setIsNew] = useState(false)
  const [loading, setLoading] = useState(true)
  const [loadingPage, setLoadingPage] = useState(false)
  const [saving, setSaving] = useState(false)
  const [publishing, setPublishing] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [versions, setVersions] = useState<CmsPageVersion[]>([])
  const [versionsLoading, setVersionsLoading] = useState(false)
  const [confirmArchive, setConfirmArchive] = useState(false)
  const [archiveTarget, setArchiveTarget] = useState<{ slug: string; title: string } | null>(null)

  // Raw blocks text is the source of truth for editing; parsed blocks are derived when valid.
  const [blocksText, setBlocksText] = useState<string>(JSON.stringify(DEFAULT_BLOCKS, null, 2))
  const [blocksError, setBlocksError] = useState<string | null>(null)
  const [lastSavedBlocksText, setLastSavedBlocksText] = useState<string>(JSON.stringify(DEFAULT_BLOCKS, null, 2))
  const [isDirty, setIsDirty] = useState(false)

  const hasUnsavedChanges = isDirty

  useEffect(() => {
    const handler = (e: BeforeUnloadEvent) => {
      if (!hasUnsavedChanges) return
      e.preventDefault()
      e.returnValue = ''
    }
    window.addEventListener('beforeunload', handler)
    return () => window.removeEventListener('beforeunload', handler)
  }, [hasUnsavedChanges])

  const load = async () => {
    setLoading(true)
    setError(null)
    try {
      const loaded = await listPages()
      setPages(loaded)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not load pages.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { if (canView) void load() }, [canView])

  const markDirty = () => setIsDirty(true)

  const confirmDiscardIfDirty = (): boolean => {
    if (!hasUnsavedChanges) return true
    return window.confirm('You have unsaved changes. Discard them and continue?')
  }

  const applyPageToEditor = (p: CmsPage, opts?: { keepDirty?: boolean }) => {
    const editor = fromDto(p)
    const nextBlocksText = blocksTextFromDto(p)
    setSelected(editor)
    setBlocksText(nextBlocksText)
    setLastSavedBlocksText(nextBlocksText)
    setBlocksError(null)
    setIsNew(false)
    if (!opts?.keepDirty) setIsDirty(false)
  }

  const loadVersions = async (slug: string) => {
    setVersionsLoading(true)
    try {
      const vs = await listPageVersions(slug)
      setVersions(vs)
    } catch {
      setVersions([])
    } finally {
      setVersionsLoading(false)
    }
  }

  const refreshCanonicalPage = async (slug: string, opts?: { reloadVersions?: boolean }) => {
    const refreshed = await getPage(slug)
    setPages((prev) => {
      const exists = prev.some((p) => p.slug === slug)
      return exists ? prev.map((p) => (p.slug === slug ? refreshed : p)) : [refreshed, ...prev]
    })
    applyPageToEditor(refreshed)
    if (opts?.reloadVersions !== false) await loadVersions(slug)
    return refreshed
  }

  const startNewPage = () => {
    if (!confirmDiscardIfDirty()) return
    const next = blankEditor()
    const nextBlocks = JSON.stringify(DEFAULT_BLOCKS, null, 2)
    setSelected(next)
    setBlocksText(nextBlocks)
    setLastSavedBlocksText(nextBlocks)
    setBlocksError(null)
    setIsNew(true)
    setError(null)
    setVersions([])
    setIsDirty(false)
  }

  const editPage = async (p: CmsPage) => {
    if (!confirmDiscardIfDirty()) return
    setError(null)
    setLoadingPage(true)
    try {
      const full = await getPage(p.slug)
      applyPageToEditor(full)
      await loadVersions(full.slug)
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not load page.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setLoadingPage(false)
    }
  }

  const handleBuilderChange = (blocks: unknown[]) => {
    const text = JSON.stringify(blocks, null, 2)
    setBlocksText(text)
    setBlocksError(null)
    setSelected((s) => (s ? { ...s, blocks } : null))
    markDirty()
  }

  const save = async () => {
    if (!selected) return
    setError(null)

    const parsedBlocks = parseBlocksText(blocksText)
    if (!parsedBlocks.ok) {
      setBlocksError(parsedBlocks.error)
      setError('Fix the Blocks JSON error before saving.')
      return
    }

    const slug = selected.slug.trim()
    if (!slug) { setError('A slug is required.'); return }
    if (!SLUG_PATTERN.test(slug)) {
      setError('Use lowercase letters, numbers and hyphens for the slug.')
      return
    }
    if (!selected.title.trim()) { setError('A title is required.'); return }
    if (isNew && pages.some((p) => p.slug === slug)) {
      setError(`A page with the slug "${slug}" already exists.`)
      return
    }

    const payload = upsertFromEditor({ ...selected, slug, blocks: parsedBlocks.value })

    setSaving(true)
    try {
      if (isNew) {
        const created = await createPage(payload)
        setPages((prev) => [...prev, created])
        applyPageToEditor(created)
        await loadVersions(created.slug)
        toast(`Created page "${created.slug}".`, 'ok')
      } else {
        const updated = await updatePage(slug, payload)
        setPages((prev) => prev.map((p) => (p.slug === slug ? updated : p)))
        applyPageToEditor(updated)
        await loadVersions(slug)
        toast(`Saved draft for "${slug}".`, 'ok')
      }
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not save the page.'
      setError(message)
      toast(message, 'danger')
      // Preserve editor contents/state on failure.
    } finally {
      setSaving(false)
    }
  }

  const handlePublish = async () => {
    if (!selected) return
    if (blocksError) {
      setError('Fix the Blocks JSON error before publishing.')
      return
    }
    if (hasUnsavedChanges) {
      setError('Save your draft changes before publishing.')
      return
    }
    setPublishing(true)
    setError(null)
    try {
      await publishPage(selected.slug)
      await refreshCanonicalPage(selected.slug)
      toast(`Published "${selected.slug}".`, 'ok')
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not publish.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setPublishing(false)
    }
  }

  const handleUnpublish = async () => {
    if (!selected) return
    if (hasUnsavedChanges && !window.confirm('You have unsaved changes. Unpublish will refresh from the server and discard them. Continue?')) {
      return
    }
    setPublishing(true)
    setError(null)
    try {
      await unpublishPage(selected.slug)
      await refreshCanonicalPage(selected.slug)
      toast(`Unpublished "${selected.slug}".`, 'ok')
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not unpublish.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setPublishing(false)
    }
  }

  const handleUnarchive = async () => {
    if (!selected) return
    if (hasUnsavedChanges && !window.confirm('You have unsaved changes. Unarchive will refresh from the server and discard them. Continue?')) {
      return
    }
    setPublishing(true)
    setError(null)
    try {
      await unarchivePage(selected.slug)
      await refreshCanonicalPage(selected.slug)
      toast(`Unarchived "${selected.slug}" to draft.`, 'ok')
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not unarchive.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setPublishing(false)
    }
  }

  const requestArchive = (slug: string, title: string) => {
    setArchiveTarget({ slug, title })
    setConfirmArchive(true)
  }

  const doArchive = async () => {
    if (!archiveTarget) return
    setError(null)
    try {
      await archivePage(archiveTarget.slug)
      setPages((prev) => prev.filter((p) => p.slug !== archiveTarget.slug))
      if (selected?.slug === archiveTarget.slug) {
        setSelected(null)
        setBlocksText(JSON.stringify(DEFAULT_BLOCKS, null, 2))
        setLastSavedBlocksText(JSON.stringify(DEFAULT_BLOCKS, null, 2))
        setBlocksError(null)
        setVersions([])
        setIsDirty(false)
        setIsNew(false)
      }
      toast(`Archived "${archiveTarget.title}".`, 'ok')
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not archive.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setArchiveTarget(null)
      setConfirmArchive(false)
    }
  }

  const handleRestore = async (versionId: string) => {
    if (!selected) return
    if (!confirmDiscardIfDirty()) return
    setError(null)
    try {
      await restorePageVersion(selected.slug, versionId)
      await refreshCanonicalPage(selected.slug)
      toast('Restored revision as a new draft.', 'ok')
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not restore revision.'
      setError(message)
      toast(message, 'danger')
    }
  }

  const formatDate = (v: string | null) => (v ? new Date(v).toLocaleString() : '—')

  const canSave = !!selected && !saving && !loadingPage && canEdit && !blocksError
  const canPublishNow = !!selected && !publishing && !saving && canPublish && !isNew && !blocksError && !hasUnsavedChanges

  const publishDisabledReason = useMemo(() => {
    if (!selected) return null
    if (isNew) return 'Save the page before publishing.'
    if (blocksError) return 'Fix Blocks JSON before publishing.'
    if (hasUnsavedChanges) return 'Save draft changes before publishing.'
    if (selected.status !== 'DRAFT' && !(selected.status === 'PUBLISHED' && selected.currentDraftVersionId)) {
      return 'No draft changes to publish.'
    }
    return null
  }, [selected, isNew, blocksError, hasUnsavedChanges])

  if (!canView) return <ErrorState error="CMS_PAGE_VIEW is required to manage website pages." />

  return (
    <>
      <PageHeader
        title="Website Pages"
        description="Create, draft, publish, archive, and version website CMS pages. Published pages are visible on the public site."
        actions={(
          <div className="flex flex-wrap gap-2">
            <Button variant="ghost" onClick={() => void load()} disabled={loading}><RefreshCw className="h-4 w-4" />Refresh</Button>
            {canCreate && <Button onClick={startNewPage} disabled={saving || loadingPage}><Plus className="h-4 w-4" />Add page</Button>}
          </div>
        )}
      />

      {error && (
        <div role="alert" className="mb-4 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>
      )}

      <div className="grid gap-4 lg:grid-cols-[24rem_1fr]">
        <Card className="p-2">
          {canCreate && (
            <Button variant="ghost" size="sm" className="w-full justify-start mb-3" onClick={startNewPage} disabled={saving || loadingPage}>
              <Plus className="h-4 w-4" />Add page
            </Button>
          )}
          <ul className="space-y-1">
            {loading
              ? Array.from({ length: 6 }).map((_, i) => (
                  <li key={i} className="h-10 px-2 rounded-lg bg-surface-2 animate-pulse" />
                ))
              : pages.length === 0
              ? <li className="h-10 px-2 text-xs text-ink-3">No pages yet.</li>
              : pages.map((p) => {
                  const active = selected?.slug === p.slug
                  const tone = STATUS_TONES[p.status] ?? 'neutral'
                  return (
                    <li key={p.slug}>
                      <button
                        onClick={() => void editPage(p)}
                        className={`w-full flex items-center justify-between rounded-lg px-2 py-2 text-left text-sm transition-colors ${active ? 'bg-surface-2 font-medium' : 'hover:bg-surface-2'}`}
                      >
                        <div className="flex items-center gap-2 min-w-0">
                          <span className="truncate">{p.title || p.slug}</span>
                        </div>
                        <Badge tone={tone} className="shrink-0">{p.status}</Badge>
                      </button>
                    </li>
                  )
                })}
          </ul>
        </Card>

        {selected && (
          <Card className="space-y-4 p-4">
            <div className="flex items-center gap-2 mb-2">
              <span className="text-xs font-semibold text-ink-3 uppercase tracking-wider">
                {isNew ? 'New page' : `Editing: ${selected.slug}`}
              </span>
              <Badge tone={displayStatusTone(selected)}>{displayStatusLabel(selected)}</Badge>
              {hasUnsavedChanges && <Badge tone="warn">Unsaved changes</Badge>}
              {loadingPage && <span className="text-xs text-ink-3">Loading…</span>}
            </div>

            {selected.status === 'PUBLISHED' && selected.currentDraftVersionId && (
              <div className="rounded-lg border border-warn/30 bg-warn-soft px-3 py-2 text-sm text-warn">
                This page is published, but it also has newer draft changes. Publishing will publish the current draft version.
              </div>
            )}
            {selected.status === 'DRAFT' && !selected.currentDraftVersionId && !isNew && (
              <div className="rounded-lg border border-line bg-surface-2 px-3 py-2 text-sm text-ink-2">
                This page has no current draft version to publish. Save content to create a draft version.
              </div>
            )}

            <div className="grid gap-4 sm:grid-cols-2">
              <Field id="cms-page-title" label="Title" required>
                {(a) => <Input {...a} value={selected.title} onChange={(e) => { markDirty(); setSelected(s => s ? { ...s, title: e.target.value } : null) }} disabled={!canEdit || loadingPage} />}
              </Field>
              <Field id="cms-page-slug" label="Slug" required hint="Lowercase letters, numbers and hyphens.">
                {(a) => <Input {...a} value={selected.slug} onChange={(e) => { markDirty(); setSelected(s => s ? { ...s, slug: e.target.value.toLowerCase() } : null) }} disabled={!canEdit || !isNew || loadingPage} />}
              </Field>
              <Field id="cms-page-seo-title" label="SEO Title">
                {(a) => <Input {...a} value={selected.seoTitle} onChange={(e) => { markDirty(); setSelected(s => s ? { ...s, seoTitle: e.target.value } : null) }} disabled={!canEdit || loadingPage} />}
              </Field>
              <Field id="cms-page-seo-desc" label="SEO Meta Description">
                {(a) => <Input {...a} value={selected.seoMetaDescription} onChange={(e) => { markDirty(); setSelected(s => s ? { ...s, seoMetaDescription: e.target.value } : null) }} disabled={!canEdit || loadingPage} />}
              </Field>
              <Field id="cms-page-og-title" label="OG Title">
                {(a) => <Input {...a} value={selected.ogTitle} onChange={(e) => { markDirty(); setSelected(s => s ? { ...s, ogTitle: e.target.value } : null) }} disabled={!canEdit || loadingPage} />}
              </Field>
              <Field id="cms-page-og-desc" label="OG Description">
                {(a) => <Input {...a} value={selected.ogDescription} onChange={(e) => { markDirty(); setSelected(s => s ? { ...s, ogDescription: e.target.value } : null) }} disabled={!canEdit || loadingPage} />}
              </Field>
              <Field id="cms-page-og-image" label="OG Image URL">
                {(a) => <Input {...a} value={selected.ogImage} onChange={(e) => { markDirty(); setSelected(s => s ? { ...s, ogImage: e.target.value } : null) }} disabled={!canEdit || loadingPage} />}
              </Field>
              <Field id="cms-page-canonical" label="Canonical URL">
                {(a) => <Input {...a} value={selected.canonicalUrl} onChange={(e) => { markDirty(); setSelected(s => s ? { ...s, canonicalUrl: e.target.value } : null) }} disabled={!canEdit || loadingPage} />}
              </Field>
              <Field id="cms-page-indexable" label="Indexable in search">
                {(a) => (
                  <select {...a} value={selected.isIndexable ? 'true' : 'false'} onChange={(e) => { markDirty(); setSelected(s => s ? { ...s, isIndexable: e.target.value === 'true' } : null) }} disabled={!canEdit || loadingPage} className="h-10 w-full rounded-lg border border-line bg-surface px-3 text-sm text-ink">
                    <option value="true">Yes</option>
                    <option value="false">No</option>
                  </select>
                )}
              </Field>
            </div>

            <div className="space-y-2">
              <div className="flex items-center justify-between gap-2">
                <div>
                  <label className="text-sm font-medium text-ink">Page blocks <span className="text-danger">*</span></label>
                  <p className="text-xs text-ink-3">Build your page visually. Advanced JSON is available for power users; backend validation applies on save.</p>
                </div>
                {hasUnsavedChanges && <span className="text-xs text-amber-700">Unsaved changes</span>}
              </div>
              <PageBlockBuilder
                key={`${selected.slug || 'new'}-${lastSavedBlocksText.length}-${isNew ? 'new' : 'edit'}`}
                value={selected.blocks}
                onChange={handleBuilderChange}
                disabled={!canEdit || loadingPage}
              />
              {blocksError && (
                <div role="alert" className="flex items-start gap-2 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">
                  <AlertTriangle className="h-4 w-4 mt-0.5 shrink-0" />
                  <span>{blocksError}</span>
                </div>
              )}
            </div>

            <div className="flex flex-wrap gap-2 items-center">
              {canEdit && <Button onClick={() => void save()} loading={saving} disabled={!canSave}><Save className="h-4 w-4" />Save draft</Button>}
              {canPublish && selected.status !== 'ARCHIVED' && (
                <Button onClick={() => void handlePublish()} loading={publishing} disabled={!canPublishNow} variant="primary"><Eye className="h-4 w-4" />Publish</Button>
              )}
              {canPublish && selected.status === 'PUBLISHED' && (
                <Button onClick={() => void handleUnpublish()} loading={publishing} disabled={publishing || loadingPage} variant="ghost"><EyeOff className="h-4 w-4" />Unpublish</Button>
              )}
              {canDelete && !isNew && selected.status === 'ARCHIVED' && (
                <Button variant="ghost" onClick={() => void handleUnarchive()} loading={publishing} disabled={saving || publishing || loadingPage}><RefreshCw className="h-4 w-4" />Unarchive</Button>
              )}
              {canDelete && !isNew && selected.status !== 'ARCHIVED' && (
                <Button variant="ghost" onClick={() => requestArchive(selected.slug, selected.title)} disabled={saving || publishing}><Trash2 className="h-4 w-4" />Archive</Button>
              )}
              {publishDisabledReason && canPublish && selected.status !== 'ARCHIVED' && (
                <span className="text-xs text-ink-3">{publishDisabledReason}</span>
              )}
            </div>

            {(selected.currentPublishedVersionId || selected.publishedAt || selected.updatedAt) && (
              <div className="pt-4 border-t border-line">
                <div className="flex items-center gap-2 mb-2 text-xs font-semibold text-ink-3 uppercase tracking-wider">
                  <Clock className="h-4 w-4" />Version state
                </div>
                <p className="text-sm text-ink-2">
                  Published at {formatDate(selected.publishedAt)} · Updated {formatDate(selected.updatedAt)}
                </p>
                <p className="text-xs text-ink-3 mt-1">
                  Published version: {selected.currentPublishedVersionId ?? '—'} · Draft version: {selected.currentDraftVersionId ?? '—'}
                </p>
              </div>
            )}

            {versions.length > 0 && (
              <div className="pt-4 border-t border-line">
                <div className="flex items-center gap-2 mb-2 text-xs font-semibold text-ink-3 uppercase tracking-wider">
                  <RefreshCw className="h-4 w-4" />Version history
                </div>
                <ul className="space-y-1 max-h-48 overflow-y-auto">
                  {versions.map((v) => (
                    <li key={v.id} className="flex items-center justify-between px-2 py-1.5 rounded-lg hover:bg-surface-2 text-sm gap-2">
                      <span className="text-ink">v{v.versionNo} · {v.status}</span>
                      <span className="text-ink-3">{formatDate(v.createdAt)}</span>
                      {canRestore && (
                        <Button size="sm" variant="ghost" onClick={() => void handleRestore(v.id)} disabled={versionsLoading || saving || publishing}>
                          Restore
                        </Button>
                      )}
                    </li>
                  ))}
                </ul>
                {versionsLoading && <p className="text-xs text-ink-3">Loading…</p>}
              </div>
            )}
          </Card>
        )}
      </div>

      <ConfirmDialog
        open={confirmArchive}
        onOpenChange={setConfirmArchive}
        title="Archive this page?"
        description={`The page "${archiveTarget?.title ?? ''}" will be archived and removed from the public site. Its draft is preserved.`}
        confirmLabel="Archive page"
        danger
        onConfirm={() => void doArchive()}
      />
    </>
  )
}
