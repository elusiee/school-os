import { useEffect, useState } from 'react'
import { Plus, Trash2, Save } from 'lucide-react'
import { PageHeader, ErrorState } from '@/components/ui/states'
import { Card, Field, Input } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { useToasts } from '@/stores/toast'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import {
  listArticleCategories, createArticleCategory, updateArticleCategory, deleteArticleCategory,
  listArticleTags, createArticleTag, updateArticleTag, deleteArticleTag,
  type CmsTaxonomy,
} from '@/lib/api/cms'

type Form = { id?: string; name: string; slug: string; description?: string }

const empty: Form = { name: '', slug: '', description: '' }

function slugify(v: string) {
  return v.toLowerCase().trim().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '')
}

export function CmsArticleTaxonomyPage() {
  const toast = useToasts((s) => s.push)
  const { has } = useAdminPermissions()
  const canManageCats = has('CMS_ARTICLE_CATEGORY_MANAGE')
  const canManageTags = has('CMS_ARTICLE_TAG_MANAGE')

  const [categories, setCategories] = useState<CmsTaxonomy[]>([])
  const [tags, setTags] = useState<CmsTaxonomy[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<unknown>(null)
  const [catForm, setCatForm] = useState<Form>(empty)
  const [tagForm, setTagForm] = useState<Form>(empty)
  const [savingCat, setSavingCat] = useState(false)
  const [savingTag, setSavingTag] = useState(false)
  const [deleteCat, setDeleteCat] = useState<CmsTaxonomy | null>(null)
  const [deleteTag, setDeleteTag] = useState<CmsTaxonomy | null>(null)

  const load = async () => {
    setLoading(true); setError(null)
    try {
      const [c, t] = await Promise.all([listArticleCategories(), listArticleTags()])
      setCategories(c); setTags(t)
    } catch (e) { setError(e) } finally { setLoading(false) }
  }
  useEffect(() => { void load() }, [])

  const saveCategory = async () => {
    if (!catForm.name.trim()) { toast('Category name is required.', 'danger'); return }
    setSavingCat(true)
    try {
      const payload = { name: catForm.name.trim(), slug: catForm.slug.trim() || slugify(catForm.name), description: catForm.description?.trim() || null }
      if (catForm.id) await updateArticleCategory(catForm.id, payload)
      else await createArticleCategory(payload)
      toast(catForm.id ? 'Category updated.' : 'Category created.', 'ok')
      setCatForm(empty)
      await load()
    } catch (e: any) { toast(e?.message || 'Failed to save category.', 'danger') } finally { setSavingCat(false) }
  }

  const saveTag = async () => {
    if (!tagForm.name.trim()) { toast('Tag name is required.', 'danger'); return }
    setSavingTag(true)
    try {
      const payload = { name: tagForm.name.trim(), slug: tagForm.slug.trim() || slugify(tagForm.name) }
      if (tagForm.id) await updateArticleTag(tagForm.id, payload)
      else await createArticleTag(payload)
      toast(tagForm.id ? 'Tag updated.' : 'Tag created.', 'ok')
      setTagForm(empty)
      await load()
    } catch (e: any) { toast(e?.message || 'Failed to save tag.', 'danger') } finally { setSavingTag(false) }
  }

  const confirmDeleteCategory = async () => {
    if (!deleteCat) return
    try { await deleteArticleCategory(deleteCat.id); toast('Category deleted.', 'ok'); setDeleteCat(null); await load() }
    catch (e: any) { toast(e?.message || 'Failed to delete category.', 'danger') }
  }
  const confirmDeleteTag = async () => {
    if (!deleteTag) return
    try { await deleteArticleTag(deleteTag.id); toast('Tag deleted.', 'ok'); setDeleteTag(null); await load() }
    catch (e: any) { toast(e?.message || 'Failed to delete tag.', 'danger') }
  }

  return (
    <div className="space-y-6">
      <PageHeader title="Article Taxonomy" description="Manage categories and tags used by Blog/News articles." />
      {error ? <ErrorState error={error} onRetry={load} /> : null}
      <div className="grid gap-6 lg:grid-cols-2">
        <Card className="p-4 space-y-4">
          <div className="flex items-center justify-between"><h2 className="text-base font-semibold">Categories</h2><Button variant="secondary" size="sm" onClick={() => setCatForm(empty)}><Plus className="mr-1 h-4 w-4" />New</Button></div>
          <div className="space-y-3">
            <Field label="Name" id="cat-name">{(a)=><Input {...a} value={catForm.name} onChange={(e) => setCatForm(f => ({ ...f, name: e.target.value, slug: f.id ? f.slug : slugify(e.target.value) }))} disabled={!canManageCats} />}</Field>
            <Field label="Slug" id="cat-slug">{(a)=><Input {...a} value={catForm.slug} onChange={(e) => setCatForm(f => ({ ...f, slug: e.target.value }))} disabled={!canManageCats} />}</Field>
            <div className="flex gap-2"><Button onClick={saveCategory} disabled={!canManageCats || savingCat}><Save className="mr-1 h-4 w-4" />{catForm.id ? 'Update' : 'Create'}</Button>{catForm.id && <Button variant="ghost" onClick={() => setCatForm(empty)}>Cancel</Button>}</div>
          </div>
          <div className="divide-y divide-line rounded-md border border-line">
            {loading ? <div className="p-3 text-sm text-ink-3">Loading...</div> : categories.length === 0 ? <div className="p-3 text-sm text-ink-3">No categories yet.</div> : categories.map((c) => (
              <div key={c.id} className="flex items-center gap-2 p-3">
                <div className="min-w-0 flex-1"><div className="font-medium text-sm">{c.name}</div><div className="text-xs text-ink-3">{c.slug}</div></div>
                <Button variant="ghost" size="sm" onClick={() => setCatForm({ id: c.id, name: c.name, slug: c.slug })} disabled={!canManageCats}>Edit</Button>
                <Button variant="ghost" size="sm" onClick={() => setDeleteCat(c)} disabled={!canManageCats}><Trash2 className="h-4 w-4 text-danger" /></Button>
              </div>
            ))}
          </div>
        </Card>

        <Card className="p-4 space-y-4">
          <div className="flex items-center justify-between"><h2 className="text-base font-semibold">Tags</h2><Button variant="secondary" size="sm" onClick={() => setTagForm(empty)}><Plus className="mr-1 h-4 w-4" />New</Button></div>
          <div className="space-y-3">
            <Field label="Name" id="tag-name">{(a)=><Input {...a} value={tagForm.name} onChange={(e) => setTagForm(f => ({ ...f, name: e.target.value, slug: f.id ? f.slug : slugify(e.target.value) }))} disabled={!canManageTags} />}</Field>
            <Field label="Slug" id="tag-slug">{(a)=><Input {...a} value={tagForm.slug} onChange={(e) => setTagForm(f => ({ ...f, slug: e.target.value }))} disabled={!canManageTags} />}</Field>
            <div className="flex gap-2"><Button onClick={saveTag} disabled={!canManageTags || savingTag}><Save className="mr-1 h-4 w-4" />{tagForm.id ? 'Update' : 'Create'}</Button>{tagForm.id && <Button variant="ghost" onClick={() => setTagForm(empty)}>Cancel</Button>}</div>
          </div>
          <div className="divide-y divide-line rounded-md border border-line">
            {loading ? <div className="p-3 text-sm text-ink-3">Loading...</div> : tags.length === 0 ? <div className="p-3 text-sm text-ink-3">No tags yet.</div> : tags.map((t) => (
              <div key={t.id} className="flex items-center gap-2 p-3">
                <div className="min-w-0 flex-1"><div className="font-medium text-sm">{t.name}</div><div className="text-xs text-ink-3">{t.slug}</div></div>
                <Button variant="ghost" size="sm" onClick={() => setTagForm({ id: t.id, name: t.name, slug: t.slug })} disabled={!canManageTags}>Edit</Button>
                <Button variant="ghost" size="sm" onClick={() => setDeleteTag(t)} disabled={!canManageTags}><Trash2 className="h-4 w-4 text-danger" /></Button>
              </div>
            ))}
          </div>
        </Card>
      </div>

      <ConfirmDialog open={!!deleteCat} onOpenChange={(o) => !o && setDeleteCat(null)} title="Delete category" description={deleteCat ? `Delete "${deleteCat.name}"? This will fail if active drafts reference it.` : ''} confirmLabel="Delete" danger onConfirm={confirmDeleteCategory} />
      <ConfirmDialog open={!!deleteTag} onOpenChange={(o) => !o && setDeleteTag(null)} title="Delete tag" description={deleteTag ? `Delete "${deleteTag.name}"? This will fail if active drafts reference it.` : ''} confirmLabel="Delete" danger onConfirm={confirmDeleteTag} />
    </div>
  )
}

