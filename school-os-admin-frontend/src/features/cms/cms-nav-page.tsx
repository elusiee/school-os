import { useEffect, useState } from 'react'
import { Plus, Trash2, ArrowUp, ArrowDown, Layout as LayoutIcon } from 'lucide-react'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { Card, Badge, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { DataTable } from '@/components/ui/data-table'
import { useToasts } from '@/stores/toast'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import {
  listNav, createNavItem, updateNavItem, deleteNavItem,
  type CmsNavItem, type CmsNavItemUpsert,
} from '@/lib/api/cms'

const TARGET_OPTIONS: { value: 'INTERNAL' | 'EXTERNAL'; label: string }[] = [
  { value: 'INTERNAL', label: 'Internal (site route)' },
  { value: 'EXTERNAL', label: 'External URL' },
]

const fromDto = (n: CmsNavItem): CmsNavItemEditor => ({
  id: n.id,
  label: n.label,
  url: n.url,
  target: (n.target ?? 'INTERNAL') as 'INTERNAL' | 'EXTERNAL',
  orderIdx: n.orderIdx ?? 0,
  parentId: n.parentId ?? null,
  visible: n.visible ?? true,
})

type CmsNavItemEditor = {
  id: string
  label: string
  url: string
  target: 'INTERNAL' | 'EXTERNAL'
  orderIdx: number
  parentId: string | null
  visible: boolean
}

const blankItem = (): CmsNavItemEditor => ({
  id: '',
  label: '',
  url: '',
  target: 'INTERNAL',
  orderIdx: 0,
  parentId: null,
  visible: true,
})

export function CmsNavPage() {
  const { has } = useAdminPermissions()
  const { push: toast } = useToasts()
  const canView = has('CMS_NAV_EDIT')
  const canEdit = has('CMS_NAV_EDIT')

  const [items, setItems] = useState<CmsNavItem[]>([])
  const [editing, setEditing] = useState<CmsNavItemEditor | null>(null)
  const [isNew, setIsNew] = useState(false)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [deleteTarget, setDeleteTarget] = useState<{ id: string; label: string } | null>(null)

  const load = async () => {
    setLoading(true)
    setError(null)
    try {
      const loaded = await listNav()
      setItems(loaded.sort((a, b) => (a.orderIdx ?? 0) - (b.orderIdx ?? 0)))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not load navigation.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { if (canView) void load() }, [canView])

  const addItem = () => { setEditing(blankItem()); setIsNew(true); setError(null) }

  const editItem = (n: CmsNavItem) => { setEditing(fromDto(n)); setIsNew(false); setError(null) }

  const save = async () => {
    if (!editing) return
    setError(null)
    if (!editing.label.trim()) { setError('A label is required.'); return }
    if (!editing.url.trim()) { setError('A URL is required.'); return }

    const req: CmsNavItemUpsert = {
      label: editing.label.trim(),
      url: editing.url.trim(),
      target: editing.target,
      orderIdx: editing.orderIdx,
      parentId: editing.parentId || undefined,
      visible: editing.visible,
    }

    setSaving(true)
    try {
      if (isNew) {
        const created = await createNavItem(req)
        setItems((prev) => [...prev, created].sort((a, b) => (a.orderIdx ?? 0) - (b.orderIdx ?? 0)))
        setEditing(null)
        setIsNew(false)
        toast(`Added "${created.label}".`, 'ok')
      } else {
        const updated = await updateNavItem(editing.id, req)
        setItems((prev) => prev.map((i) => i.id === updated.id ? updated : i))
        setEditing(null)
        toast(`Saved "${updated.label}".`, 'ok')
      }
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not save navigation item.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setSaving(false)
    }
  }

  const move = (id: string, delta: number) => {
    const sorted = [...items].sort((a, b) => (a.orderIdx ?? 0) - (b.orderIdx ?? 0))
    const idx = sorted.findIndex((i) => i.id === id)
    if (idx === -1) return
    const target = idx + delta
    if (target < 0 || target >= sorted.length) return
    const [moved] = sorted.splice(idx, 1)
    sorted.splice(target, 0, moved)
    const reordered = sorted.map((i, i2) => ({ ...i, orderIdx: i2 }))
    setItems(reordered)
    setSaving(true)
    Promise.all(reordered.map((i) => updateNavItem(i.id, { label: i.label, url: i.url, target: i.target, orderIdx: i.orderIdx, parentId: i.parentId || undefined, visible: i.visible })))
      .then(() => { setSaving(false); toast('Order saved.', 'ok') })
      .catch((e) => { setSaving(false); setError(e instanceof Error ? e.message : 'Reorder failed.'); void load() })
  }

  const requestDelete = (id: string, label: string) => {
    setDeleteTarget({ id, label })
    setConfirmDelete(true)
  }

  const doDelete = async () => {
    if (!deleteTarget) return
    setSaving(true)
    try {
      await deleteNavItem(deleteTarget.id)
      setItems((prev) => prev.filter((i) => i.id !== deleteTarget!.id))
      if (editing?.id === deleteTarget.id) setEditing(null)
      toast(`Removed "${deleteTarget.label}".`, 'ok')
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not remove.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setDeleteTarget(null)
      setSaving(false)
    }
  }

  if (!canView) return <ErrorState error="CMS_NAV_EDIT is required to manage navigation." />

  return (
    <>
      <PageHeader
        title="Navigation"
        description="Edit header and footer navigation items for the public site. Drag order is controlled by the Order field."
        actions={(
          <div className="flex flex-wrap gap-2">
            {canEdit && <Button onClick={addItem} disabled={saving}><Plus className="h-4 w-4" />Add item</Button>}
          </div>
        )}
      />

      {error && (
        <div role="alert" className="mb-4 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>
      )}

      <div className="grid gap-4 lg:grid-cols-[24rem_1fr]">
        <Card className="p-2">
          {canEdit && (
            <Button variant="ghost" size="sm" className="w-full justify-start mb-3" onClick={addItem} disabled={saving}>
              <Plus className="h-4 w-4" />Add item
            </Button>
          )}
          <ul className="space-y-1">
            {loading
              ? Array.from({ length: 6 }).map((_, i) => (
                  <li key={i} className="h-10 px-2 rounded-lg bg-surface-2 animate-pulse" />
                ))
              : items.length === 0
              ? <li className="h-10 px-2 text-xs text-ink-3">No navigation items yet.</li>
              : items.map((n) => (
                  <li key={n.id}>
                    <button
                      onClick={() => editItem(n)}
                      className={`w-full flex items-center justify-between rounded-lg px-2 py-2 text-left text-sm transition-colors ${editing?.id === n.id ? 'bg-surface-2 font-medium' : 'hover:bg-surface-2'}`}
                    >
                      <div className="flex items-center gap-2 min-w-0">
                        {n.visible ? <LayoutIcon className="h-4 w-4 text-ink-3" /> : <LayoutIcon className="h-4 w-4 text-ink-3 opacity-50" />}
                        <span className="truncate">{n.label}</span>
                      </div>
                      <Badge tone={n.visible ? 'neutral' : 'danger'}>{n.visible ? 'Visible' : 'Hidden'}</Badge>
                    </button>
                  </li>
                ))}
          </ul>
        </Card>

        {editing && (
          <Card className="space-y-4 p-4">
            <div className="flex items-center gap-2 mb-2">
              <span className="text-xs font-semibold text-ink-3 uppercase tracking-wider">
                {isNew ? 'New nav item' : `Editing: ${editing.label}`}
              </span>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <Field id="nav-label" label="Label" required>
                {(a) => <Input {...a} value={editing.label} onChange={(e) => setEditing(s => s ? { ...s, label: e.target.value } : null)} disabled={!canEdit} />}
              </Field>
              <Field id="nav-url" label="URL" required>
                {(a) => <Input {...a} value={editing.url} onChange={(e) => setEditing(s => s ? { ...s, url: e.target.value } : null)} disabled={!canEdit} />}
              </Field>
              <Field id="nav-target" label="Target">
                {(a) => (
                  <Select {...a} value={editing.target} onChange={(e: React.ChangeEvent<HTMLSelectElement>) => setEditing(s => s ? { ...s, target: e.target.value as 'INTERNAL' | 'EXTERNAL' } : null)} disabled={!canEdit}>
                    {TARGET_OPTIONS.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
                  </Select>
                )}
              </Field>
              <Field id="nav-order" label="Order" hint="Lower numbers appear first.">
                {(a) => <Input {...a} type="number" value={editing.orderIdx} onChange={(e) => setEditing(s => s ? { ...s, orderIdx: Number(e.target.value) || 0 } : null)} disabled={!canEdit} />}
              </Field>
              <Field id="nav-parent" label="Parent (optional)">
                {(a) => (
                  <Select {...a} value={editing.parentId ?? ''} onChange={(e: React.ChangeEvent<HTMLSelectElement>) => setEditing(s => s ? { ...s, parentId: e.target.value || null } : null)} disabled={!canEdit}>
                    <option value="">None (top level)</option>
                    {items.map((i) => (
                      <option key={i.id} value={i.id}>{i.label}</option>
                    ))}
                  </Select>
                )}
              </Field>
              <Field id="nav-visible" label="Visible on public site">
                {(a) => (
                  <select {...a} value={editing.visible ? 'true' : 'false'} onChange={(e) => setEditing(s => s ? { ...s, visible: e.target.value === 'true' } : null)} disabled={!canEdit} className="h-10 w-full rounded-lg border border-line bg-surface px-3 text-sm text-ink">
                    <option value="true">Yes</option>
                    <option value="false">No</option>
                  </select>
                )}
              </Field>
            </div>

            <div className="flex flex-wrap gap-2">
              {canEdit && <Button onClick={save} loading={saving} disabled={!canEdit}><LayoutIcon className="h-4 w-4" />Save</Button>}
              <Button variant="secondary" onClick={() => setEditing(null)}>Cancel</Button>
            </div>
          </Card>
        )}

        <div className="lg:col-span-2">
          <Card>
            <DataTable
              columns={[
                {
                  header: 'Label',
                  cell: (n: CmsNavItem) => <span className="text-sm text-ink">{n.label}</span>,
                  primary: true,
                },
                {
                  header: 'URL',
                  cell: (n: CmsNavItem) => <span className="text-sm text-ink-2 truncate max-w-xs">{n.url}</span>,
                },
                {
                  header: 'Target',
                  cell: (n: CmsNavItem) => <Badge tone="neutral">{n.target}</Badge>,
                  className: 'w-24',
                },
                {
                  header: 'Order',
                  cell: (n: CmsNavItem) => <span className="text-sm text-ink-2 text-right">{n.orderIdx ?? 0}</span>,
                  className: 'w-20',
                },
                {
                  header: 'Visible',
                  cell: (n: CmsNavItem) => <Badge tone={n.visible ? 'neutral' : 'danger'}>{n.visible ? 'Yes' : 'No'}</Badge>,
                  className: 'w-24',
                },
                {
                  header: 'Actions',
                  cell: (n: CmsNavItem) => (
                    <div className="flex items-center gap-2">
                      {canEdit && (
                        <Button size="sm" variant="ghost" onClick={() => editItem(n)}>Edit</Button>
                      )}
                      {canEdit && (
                        <Button size="sm" variant="ghost" onClick={() => requestDelete(n.id, n.label)}>
                          <Trash2 className="h-4 w-4" />
                        </Button>
                      )}
                    </div>
                  ),
                  className: 'w-32',
                },
              ]}
              rows={items}
              rowKey={(n) => n.id}
              loading={loading}
            />
          </Card>
        </div>
      </div>

      <ConfirmDialog
        open={confirmDelete}
        onOpenChange={setConfirmDelete}
        title="Remove navigation item?"
        description={`The item "${deleteTarget?.label}" will be removed from navigation.`}
        confirmLabel="Remove"
        danger
        onConfirm={doDelete}
      />
    </>
  )
}
