import { useEffect, useMemo, useState } from 'react'
import { Plus, Save, Clock, RefreshCw, Archive, EyeOff, Rocket, RotateCcw, Trash2 } from 'lucide-react'
import { PageHeader, ErrorState } from '@/components/ui/states'
import { Card, Badge, Field, Input, Textarea } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { useToasts } from '@/stores/toast'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { PageBlockBuilder } from './blocks/PageBlockBuilder'
import {
  listArticles, getArticle, createArticle, updateArticle, publishArticle, scheduleArticle, cancelScheduleArticle, retryScheduleArticle, unpublishArticle, archiveArticle,
  listArticleVersions, restoreArticleVersion, listArticleCategories, listArticleTags, listMedia,
  type CmsArticle, type CmsArticleVersion, type CmsTaxonomy, type CmsMedia,
} from '@/lib/api/cms'

const STATUS_TONES: Record<string, 'neutral' | 'brand' | 'ok' | 'warn' | 'danger'> = {
  DRAFT: 'neutral', PUBLISHED: 'ok', PUBLISHED_SCHEDULED: 'brand', SCHEDULED: 'warn', SCHEDULE_FAILED: 'danger', ARCHIVED: 'danger',
}
function slugify(v: string) { return v.toLowerCase().trim().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '') }
function fmt(v: string | null | undefined) { if (!v) return '—'; const d = new Date(v); return isNaN(d.getTime()) ? v : d.toLocaleString() }

type Editor = {
  id?: string
  slug: string
  title: string
  excerpt: string
  coverMediaKey: string
  featured: boolean
  authorName: string
  seoTitle: string
  seoMetaDescription: string
  ogTitle: string
  ogDescription: string
  ogImage: string
  canonicalUrl: string
  isIndexable: boolean
  blocks: unknown
  categoryIds: string[]
  tagIds: string[]
  rowVersion: number | null
  status: string
  publishedAt: string | null
  scheduledAt: string | null
}

const blank = (): Editor => ({ slug:'', title:'', excerpt:'', coverMediaKey:'', featured:false, authorName:'', seoTitle:'', seoMetaDescription:'', ogTitle:'', ogDescription:'', ogImage:'', canonicalUrl:'', isIndexable:true, blocks:[], categoryIds:[], tagIds:[], rowVersion:null, status:'DRAFT', publishedAt:null, scheduledAt:null })

function toEditor(a: CmsArticle): Editor {
  return {
    id: a.id, slug: a.slug, title: a.title ?? '', excerpt: a.excerpt ?? '', coverMediaKey: a.coverMediaKey ?? '', featured: !!a.featured,
    authorName: a.authorName ?? '', seoTitle: a.seoTitle ?? '', seoMetaDescription: a.seoMetaDescription ?? '', ogTitle: a.ogTitle ?? '',
    ogDescription: a.ogDescription ?? '', ogImage: a.ogImage ?? '', canonicalUrl: a.canonicalUrl ?? '', isIndexable: a.isIndexable ?? true,
    blocks: a.draftBlocks ?? a.publishedBlocks ?? [], categoryIds: (a.categories||[]).map(c=>c.id), tagIds: (a.tags||[]).map(t=>t.id),
    rowVersion: a.rowVersion, status: a.status, publishedAt: a.publishedAt, scheduledAt: a.scheduledAt,
  }
}

export function CmsArticlesPage() {
  const toast = useToasts(s=>s.push)
  const { has } = useAdminPermissions()
  const canCreate = has('CMS_ARTICLE_CREATE')
  const canEdit = has('CMS_ARTICLE_EDIT')
  const canPublish = has('CMS_ARTICLE_PUBLISH')
  const canArchive = has('CMS_ARTICLE_ARCHIVE')
  const canRestore = has('CMS_ARTICLE_REVISION_RESTORE')

  const [items, setItems] = useState<CmsArticle[]>([])
  const [categories, setCategories] = useState<CmsTaxonomy[]>([])
  const [tags, setTags] = useState<CmsTaxonomy[]>([])
  const [media, setMedia] = useState<CmsMedia[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<unknown>(null)
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [categoryFilter, setCategoryFilter] = useState('')
  const [featuredOnly, setFeaturedOnly] = useState(false)
  const [sortBy, setSortBy] = useState<'updated'|'published'|'title'>('updated')
  const [page, setPage] = useState(1)
  const pageSize = 10

  const [selected, setSelected] = useState<Editor | null>(null)
  const [versions, setVersions] = useState<CmsArticleVersion[]>([])
  const [saving, setSaving] = useState(false)
  const [busy, setBusy] = useState(false)
  const [scheduleAt, setScheduleAt] = useState('')
  const [confirm, setConfirm] = useState<{kind:string; title:string; body:string; onConfirm:()=>Promise<void>}|null>(null)

  const load = async () => {
    setLoading(true); setError(null)
    try {
      const [a,c,t,m] = await Promise.all([listArticles(), listArticleCategories(), listArticleTags(), listMedia()])
      setItems(a); setCategories(c); setTags(t); setMedia(m)
    } catch (e) { setError(e) } finally { setLoading(false) }
  }
  useEffect(()=>{ void load() }, [])

  const filtered = useMemo(()=>{
    let out = [...items]
    const q = search.trim().toLowerCase()
    if (q) out = out.filter(a => (a.title||'').toLowerCase().includes(q) || (a.slug||'').toLowerCase().includes(q) || (a.authorName||'').toLowerCase().includes(q))
    if (statusFilter) out = out.filter(a=>a.status===statusFilter)
    if (categoryFilter) out = out.filter(a=>(a.categories||[]).some(c=>c.id===categoryFilter))
    if (featuredOnly) out = out.filter(a=>!!a.featured)
    out.sort((a,b)=>{
      if (sortBy==='title') return (a.title||'').localeCompare(b.title||'')
      const da = new Date((sortBy==='published'?a.publishedAt:a.publishedAt)||a.scheduledAt||a.id||0).getTime()
      const db = new Date((sortBy==='published'?b.publishedAt:b.publishedAt)||b.scheduledAt||b.id||0).getTime()
      return db-da
    })
    return out
  }, [items,search,statusFilter,categoryFilter,featuredOnly,sortBy])
  const totalPages = Math.max(1, Math.ceil(filtered.length/pageSize))
  const paged = filtered.slice((page-1)*pageSize, page*pageSize)

  const openNew = () => { setSelected(blank()); setVersions([]) }
  const openItem = async (a: CmsArticle) => {
    try { const full = await getArticle(a.id); setSelected(toEditor(full)); const v = await listArticleVersions(a.id); setVersions(v) }
    catch(e:any){ toast(e?.message||'Failed to load article.', 'danger') }
  }
  const refreshSelected = async (id: string) => { const full = await getArticle(id); setSelected(toEditor(full)); setVersions(await listArticleVersions(id)); await load() }

  const save = async () => {
    if (!selected) return
    if (!selected.title.trim()) { toast('Title is required.', 'danger'); return }
    if (!selected.slug.trim()) { toast('Slug is required.', 'danger'); return }
    setSaving(true)
    try {
      const payload = {
        slug: selected.slug.trim(), title: selected.title.trim(), excerpt: selected.excerpt || null,
        coverMediaKey: selected.coverMediaKey || null, featured: selected.featured, authorName: selected.authorName || null, authorAdminId: null,
        seoTitle: selected.seoTitle || null, seoMetaDescription: selected.seoMetaDescription || null, ogTitle: selected.ogTitle || null,
        ogDescription: selected.ogDescription || null, ogImage: selected.ogImage || null, canonicalUrl: selected.canonicalUrl || null,
        isIndexable: selected.isIndexable, blocks: selected.blocks, categoryIds: selected.categoryIds, tagIds: selected.tagIds,
        rowVersion: selected.rowVersion,
      }
      const saved = selected.id ? await updateArticle(selected.id, payload) : await createArticle(payload)
      toast('Article saved.', 'ok')
      await refreshSelected(saved.id)
    } catch(e:any){ toast(e?.message || 'Failed to save article.', 'danger') } finally { setSaving(false) }
  }

  const doAction = async (label: string, fn: () => Promise<void>) => { setBusy(true); try { await fn(); toast(label, 'ok') } catch(e:any){ toast(e?.message||'Action failed.', 'danger') } finally { setBusy(false) } }

  const requireSelection = () => { if (!selected?.id || selected.rowVersion==null) { toast('Save the article first.', 'danger'); return false } return true }

  const publishNow = () => { if (!selected?.id || selected.rowVersion==null) return; setConfirm({kind:'publish', title:'Publish article', body:'Publish the current draft now? If a previous version is published, it will be replaced by this revision.', onConfirm: async ()=>{ await doAction('Article published.', async ()=>{ await publishArticle(selected.id!, { rowVersion: selected.rowVersion!, versionId: null }); await refreshSelected(selected.id!) }) }}) }
  const publishVersion = (versionId: string) => { if (!selected?.id || selected.rowVersion==null) return; setConfirm({kind:'publish-version', title:'Publish selected revision', body:'Publish this specific revision? The current published version will remain until promotion succeeds.', onConfirm: async ()=>{ await doAction('Revision published.', async ()=>{ await publishArticle(selected.id!, { rowVersion: selected.rowVersion!, versionId }); await refreshSelected(selected.id!) }) }}) }
  const schedule = async () => { if (!requireSelection()) return; if (!scheduleAt) { toast('Choose a schedule date/time.', 'danger'); return } await doAction('Article scheduled.', async ()=>{ await scheduleArticle(selected!.id!, { rowVersion: selected!.rowVersion!, scheduledAt: new Date(scheduleAt).toISOString() }); await refreshSelected(selected!.id!) }) }
  const cancelSchedule = () => { if (!requireSelection()) return; setConfirm({kind:'cancel', title:'Cancel schedule', body:'Cancel the scheduled publication? The currently published version (if any) will remain unchanged.', onConfirm: async ()=>{ await doAction('Schedule cancelled.', async ()=>{ await cancelScheduleArticle(selected!.id!, { rowVersion: selected!.rowVersion! }); await refreshSelected(selected!.id!) }) }}) }
  const retry = async () => { if (!requireSelection()) return; await doAction('Schedule retry queued.', async ()=>{ await retryScheduleArticle(selected!.id!, { rowVersion: selected!.rowVersion! }); await refreshSelected(selected!.id!) }) }
  const unpublish = () => { if (!requireSelection()) return; setConfirm({kind:'unpublish', title:'Unpublish article', body:'Unpublish this article? It will no longer be publicly visible.', onConfirm: async ()=>{ await doAction('Article unpublished.', async ()=>{ await unpublishArticle(selected!.id!, { rowVersion: selected!.rowVersion! }); await refreshSelected(selected!.id!) }) }}) }
  const archive = () => { if (!requireSelection()) return; setConfirm({kind:'archive', title:'Archive article', body:'Archive this article? Scheduled/public state will be removed.', onConfirm: async ()=>{ await doAction('Article archived.', async ()=>{ await archiveArticle(selected!.id!, { rowVersion: selected!.rowVersion! }); await refreshSelected(selected!.id!) }) }}) }
  const restoreVersion = (versionId: string) => { if (!requireSelection()) return; setConfirm({kind:'restore', title:'Restore revision', body:'Restore this revision as a new draft revision? This does not publish it.', onConfirm: async ()=>{ await doAction('Revision restored as new draft.', async ()=>{ await restoreArticleVersion(selected!.id!, versionId, { rowVersion: selected!.rowVersion! }); await refreshSelected(selected!.id!) }) }}) }

  return (
    <div className="space-y-6">
      <PageHeader title="Articles" description="Manage Blog/News articles, drafts, publishing, and revisions." actions={canCreate ? <Button onClick={openNew}><Plus className="mr-1 h-4 w-4" />New article</Button> : undefined} />
      {error ? <ErrorState error={error} onRetry={load} /> : null}
      <div className="grid gap-6 xl:grid-cols-[380px_minmax(0,1fr)]">
        <Card className="p-4 space-y-3">
          <div className="grid gap-2">
            <Input placeholder="Search title, slug, author..." value={search} onChange={e=>{setSearch(e.target.value); setPage(1)}} />
            <div className="grid grid-cols-2 gap-2">
              <select className="rounded-md border border-line bg-surface px-3 py-2 text-sm" value={statusFilter} onChange={e=>{setStatusFilter(e.target.value); setPage(1)}}>
                <option value="">All statuses</option>
                {['DRAFT','PUBLISHED','PUBLISHED_SCHEDULED','SCHEDULED','SCHEDULE_FAILED','ARCHIVED'].map(s=><option key={s} value={s}>{s}</option>)}
              </select>
              <select className="rounded-md border border-line bg-surface px-3 py-2 text-sm" value={categoryFilter} onChange={e=>{setCategoryFilter(e.target.value); setPage(1)}}>
                <option value="">All categories</option>
                {categories.map(c=><option key={c.id} value={c.id}>{c.name}</option>)}
              </select>
            </div>
            <div className="flex items-center gap-2 text-sm">
              <label className="flex items-center gap-2"><input type="checkbox" checked={featuredOnly} onChange={e=>{setFeaturedOnly(e.target.checked); setPage(1)}} />Featured only</label>
              <select className="ml-auto rounded-md border border-line bg-surface px-2 py-1 text-sm" value={sortBy} onChange={e=>setSortBy(e.target.value as any)}>
                <option value="updated">Sort: recent</option><option value="published">Sort: published</option><option value="title">Sort: title</option>
              </select>
            </div>
          </div>
          <div className="space-y-2 max-h-[70vh] overflow-auto">
            {loading ? <div className="text-sm text-ink-3 p-2">Loading...</div> : paged.length===0 ? <div className="text-sm text-ink-3 p-2">No articles found.</div> : paged.map(a => (
              <button key={a.id} type="button" onClick={()=>void openItem(a)} className={`w-full rounded-md border p-3 text-left ${selected?.id===a.id?'border-brand bg-brand/5':'border-line hover:bg-surface-2'}`}>
                <div className="flex items-center gap-2"><div className="font-medium text-sm truncate">{a.title || '(untitled)'}</div>{a.featured ? <Badge tone="brand">Featured</Badge> : null}</div>
                <div className="mt-1 text-xs text-ink-3 truncate">/{a.slug} · {a.authorName || 'No author'}</div>
                <div className="mt-2 flex items-center gap-2"><Badge tone={STATUS_TONES[a.status] || 'neutral'}>{a.status}</Badge><span className="text-[11px] text-ink-3">{fmt(a.publishedAt || a.scheduledAt)}</span></div>
              </button>
            ))}
          </div>
          <div className="flex items-center justify-between text-sm">
            <span className="text-ink-3">Page {page} / {totalPages}</span>
            <div className="flex gap-2"><Button variant="ghost" size="sm" disabled={page<=1} onClick={()=>setPage(p=>p-1)}>Prev</Button><Button variant="ghost" size="sm" disabled={page>=totalPages} onClick={()=>setPage(p=>p+1)}>Next</Button></div>
          </div>
        </Card>

        <Card className="p-4 space-y-4">
          {!selected ? <div className="text-sm text-ink-3">Select an article or create a new one.</div> : (
            <>
              <div className="flex flex-wrap items-center gap-2">
                <div><div className="text-lg font-semibold">{selected.id ? 'Edit article' : 'New article'}</div><div className="text-xs text-ink-3">Status: {selected.status} {selected.rowVersion!=null ? `· row v${selected.rowVersion}` : ''}</div></div>
                <div className="ml-auto flex flex-wrap gap-2">
                  <Button onClick={save} disabled={saving || !(selected.id ? canEdit : canCreate)}><Save className="mr-1 h-4 w-4" />Save draft</Button>
                  {selected.id && canPublish && <Button variant="secondary" onClick={publishNow} disabled={busy}><Rocket className="mr-1 h-4 w-4" />Publish now</Button>}
                  {selected.id && canPublish && <Button variant="ghost" onClick={unpublish} disabled={busy}><EyeOff className="mr-1 h-4 w-4" />Unpublish</Button>}
                  {selected.id && canArchive && <Button variant="ghost" onClick={archive} disabled={busy}><Archive className="mr-1 h-4 w-4" />Archive</Button>}
                </div>
              </div>

              <div className="grid gap-3 md:grid-cols-2">
                <Field label="Title" id="a-title">{(a)=><Input {...a} value={selected.title} onChange={e=>setSelected(s=>s?{...s,title:e.target.value, slug: s.id? s.slug : slugify(e.target.value)}:s)} />}</Field>
                <Field label="Slug" id="a-slug">{(a)=><Input {...a} value={selected.slug} onChange={e=>setSelected(s=>s?{...s,slug:e.target.value}:s)} />}</Field>
                <Field label="Author name" id="a-author">{(a)=><Input {...a} value={selected.authorName} onChange={e=>setSelected(s=>s?{...s,authorName:e.target.value}:s)} />}</Field>
                <Field label="Cover media" id="a-cover">{(a)=>(<select {...a} className="w-full rounded-md border border-line bg-surface px-3 py-2 text-sm" value={selected.coverMediaKey} onChange={e=>setSelected(s=>s?{...s,coverMediaKey:e.target.value}:s)}>
                    <option value="">No cover image</option>
                    {media.map(m=><option key={m.id} value={m.storageKey}>{m.originalFilename}</option>)}
                  </select>)}</Field>
              </div>
              <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={selected.featured} onChange={e=>setSelected(s=>s?{...s,featured:e.target.checked}:s)} />Featured article</label>
              <Field label="Excerpt" id="a-excerpt">{(a)=><Textarea {...a} rows={3} value={selected.excerpt} onChange={e=>setSelected(s=>s?{...s,excerpt:e.target.value}:s)} />}</Field>

              <div className="grid gap-3 md:grid-cols-2">
                <div>
                  <div className="text-sm font-medium mb-2">Categories</div>
                  <div className="max-h-40 overflow-auto rounded-md border border-line p-2 space-y-1">
                    {categories.length===0 ? <div className="text-xs text-ink-3">No categories.</div> : categories.map(c=> (
                      <label key={c.id} className="flex items-center gap-2 text-sm"><input type="checkbox" checked={selected.categoryIds.includes(c.id)} onChange={e=>setSelected(s=>s?{...s,categoryIds: e.target.checked ? [...s.categoryIds,c.id] : s.categoryIds.filter(x=>x!==c.id)}:s)} />{c.name}</label>
                    ))}
                  </div>
                </div>
                <div>
                  <div className="text-sm font-medium mb-2">Tags</div>
                  <div className="max-h-40 overflow-auto rounded-md border border-line p-2 space-y-1">
                    {tags.length===0 ? <div className="text-xs text-ink-3">No tags.</div> : tags.map(t=> (
                      <label key={t.id} className="flex items-center gap-2 text-sm"><input type="checkbox" checked={selected.tagIds.includes(t.id)} onChange={e=>setSelected(s=>s?{...s,tagIds: e.target.checked ? [...s.tagIds,t.id] : s.tagIds.filter(x=>x!==t.id)}:s)} />{t.name}</label>
                    ))}
                  </div>
                </div>
              </div>

              <div className="space-y-2">
                <div className="text-sm font-medium">Article body</div>
                <PageBlockBuilder key={selected.id || 'new-article'} value={selected.blocks} onChange={(blocks)=>setSelected(s=>s?{...s,blocks}:s)} />
              </div>

              <details className="rounded-md border border-line p-3">
                <summary className="cursor-pointer text-sm font-medium">SEO & metadata</summary>
                <div className="mt-3 grid gap-3 md:grid-cols-2">
                  <Field label="SEO title" id="a-seo-title">{(a)=><Input {...a} value={selected.seoTitle} onChange={e=>setSelected(s=>s?{...s,seoTitle:e.target.value}:s)} />}</Field>
                  <Field label="Canonical URL" id="a-canonical">{(a)=><Input {...a} value={selected.canonicalUrl} onChange={e=>setSelected(s=>s?{...s,canonicalUrl:e.target.value}:s)} />}</Field>
                  <Field label="SEO description" id="a-seo-desc">{(a)=><Textarea {...a} rows={2} value={selected.seoMetaDescription} onChange={e=>setSelected(s=>s?{...s,seoMetaDescription:e.target.value}:s)} />}</Field>
                  <Field label="OG image URL/key" id="a-og-image">{(a)=><Input {...a} value={selected.ogImage} onChange={e=>setSelected(s=>s?{...s,ogImage:e.target.value}:s)} />}</Field>
                  <Field label="OG title" id="a-og-title">{(a)=><Input {...a} value={selected.ogTitle} onChange={e=>setSelected(s=>s?{...s,ogTitle:e.target.value}:s)} />}</Field>
                  <Field label="OG description" id="a-og-desc">{(a)=><Textarea {...a} rows={2} value={selected.ogDescription} onChange={e=>setSelected(s=>s?{...s,ogDescription:e.target.value}:s)} />}</Field>
                </div>
                <label className="mt-3 flex items-center gap-2 text-sm"><input type="checkbox" checked={selected.isIndexable} onChange={e=>setSelected(s=>s?{...s,isIndexable:e.target.checked}:s)} />Allow search indexing</label>
              </details>

              <details className="rounded-md border border-line p-3">
                <summary className="cursor-pointer text-sm font-medium">Scheduling</summary>
                <div className="mt-3 space-y-3">
                  <p className="text-xs text-ink-3">Scheduling publishes the current draft revision. A scheduled replacement keeps the currently published article live until promotion succeeds.</p>
                  <div className="flex flex-wrap gap-2 items-end">
                    <Field label="Schedule at" id="a-schedule-at">{(a)=><Input {...a} type="datetime-local" value={scheduleAt} onChange={e=>setScheduleAt(e.target.value)} />}</Field>
                    <Button variant="secondary" onClick={schedule} disabled={!canPublish || busy || !selected.id}><Clock className="mr-1 h-4 w-4" />Schedule</Button>
                    <Button variant="ghost" onClick={cancelSchedule} disabled={!canPublish || busy || !selected.id}>Cancel schedule</Button>
                    <Button variant="ghost" onClick={retry} disabled={!canPublish || busy || !selected.id}><RefreshCw className="mr-1 h-4 w-4" />Retry failed schedule</Button>
                  </div>
                  <div className="text-xs text-ink-3">Current scheduledAt: {fmt(selected.scheduledAt)}</div>
                </div>
              </details>

              <details className="rounded-md border border-line p-3">
                <summary className="cursor-pointer text-sm font-medium">Revision history</summary>
                <div className="mt-3 space-y-2">
                  {!selected.id ? <div className="text-sm text-ink-3">Save the article to see revisions.</div> : versions.length===0 ? <div className="text-sm text-ink-3">No revisions yet.</div> : versions.map(v => (
                    <div key={v.id} className="flex flex-wrap items-center gap-2 rounded-md border border-line p-2">
                      <div className="min-w-0 flex-1">
                        <div className="text-sm font-medium">v{v.versionNo} · {v.status} {v.featured ? '· featured' : ''}</div>
                        <div className="text-xs text-ink-3">{v.title || '(no title)'} · {fmt(v.createdAt)}</div>
                      </div>
                      {canRestore && <Button variant="ghost" size="sm" onClick={()=>restoreVersion(v.id)} disabled={busy}><RotateCcw className="mr-1 h-3.5 w-3.5" />Restore as draft</Button>}
                      {canPublish && v.status !== 'ARCHIVED' && <Button variant="ghost" size="sm" onClick={()=>publishVersion(v.id)} disabled={busy}><Rocket className="mr-1 h-3.5 w-3.5" />Publish this revision</Button>}
                    </div>
                  ))}
                  <p className="text-xs text-ink-3">Restoring creates a new draft revision. Publishing a selected revision makes that revision live.</p>
                </div>
              </details>
            </>
          )}
        </Card>
      </div>

      <ConfirmDialog open={!!confirm} onOpenChange={(o)=>!o && setConfirm(null)} title={confirm?.title || ''} description={confirm?.body || ''} confirmLabel="Continue" danger onConfirm={async ()=>{ const fn = confirm?.onConfirm; setConfirm(null); if (fn) await fn() }} />
    </div>
  )
}
