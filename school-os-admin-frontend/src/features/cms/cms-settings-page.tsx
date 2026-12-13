import { useEffect, useState } from 'react'
import { Save, Sliders as SlidersIcon } from 'lucide-react'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { Card, Badge, Field, Input, Textarea } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { DataTable } from '@/components/ui/data-table'
import { useToasts } from '@/stores/toast'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import {
  listSettings, upsertSetting, deleteSetting,
  type CmsSetting,
} from '@/lib/api/cms'

export function CmsSettingsPage() {
  const { has } = useAdminPermissions()
  const { push: toast } = useToasts()
  const canView = has('CMS_SETTINGS_EDIT')
  const canEdit = has('CMS_SETTINGS_EDIT')

  const [settings, setSettings] = useState<CmsSetting[]>([])
  const [editingKey, setEditingKey] = useState<string | null>(null)
  const [editingValue, setEditingValue] = useState<unknown>(null)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const load = async () => {
    setLoading(true)
    setError(null)
    try {
      const loaded = await listSettings()
      setSettings(loaded.sort((a, b) => a.key.localeCompare(b.key)))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not load settings.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { if (canView) void load() }, [canView])

  const startEdit = (s: CmsSetting) => {
    setEditingKey(s.key)
    setEditingValue(s.value)
  }

  const cancelEdit = () => {
    setEditingKey(null)
    setEditingValue(null)
  }

  const save = async () => {
    if (editingKey === null) return
    setError(null)
    setSaving(true)
    try {
      await upsertSetting(editingKey, editingValue)
      setSettings((prev) => prev.map((s) => s.key === editingKey ? { ...s, value: editingValue } : s))
      toast(`Saved setting "${editingKey}".`, 'ok')
      cancelEdit()
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not save setting.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setSaving(false)
    }
  }

  const remove = async (key: string) => {
    if (!window.confirm(`Delete setting "${key}"?`)) return
    setSaving(true)
    try {
      await deleteSetting(key)
      setSettings((prev) => prev.filter((s) => s.key !== key))
      toast(`Deleted setting "${key}".`, 'ok')
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not delete setting.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setSaving(false)
    }
  }

  const renderValue = (v: unknown): string => {
    if (v === null || v === undefined) return '—'
    if (typeof v === 'string') return v
    if (typeof v === 'boolean') return v ? 'true' : 'false'
    if (typeof v === 'number') return String(v)
    try { return JSON.stringify(v) } catch { return String(v) }
  }

  const parseValue = (v: unknown): unknown => {
    if (typeof v !== 'string') return v
    try { return JSON.parse(v) } catch { return v }
  }

  if (!canView) return <ErrorState error="CMS_SETTINGS_EDIT is required to manage website settings." />

  return (
    <>
      <PageHeader
        title="Website Settings"
        description="Global website settings: contact recipient, social links, SEO defaults. Values are stored as JSON."
        actions={(
          <div className="flex flex-wrap gap-2">
            <SlidersIcon className="h-4 w-4 text-ink-3" aria-hidden />
          </div>
        )}
      />

      {error && (
        <div role="alert" className="mb-4 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>
      )}

      <div className="grid gap-4 lg:grid-cols-[24rem_1fr]">
        <Card className="p-2">
          <ul className="space-y-1">
            {loading
              ? Array.from({ length: 6 }).map((_, i) => (
                  <li key={i} className="h-10 px-2 rounded-lg bg-surface-2 animate-pulse" />
                ))
              : settings.length === 0
              ? <li className="h-10 px-2 text-xs text-ink-3">No settings yet.</li>
              : settings.map((s) => (
                  <li key={s.key}>
                    <button
                      onClick={() => startEdit(s)}
                      className={`w-full flex items-center justify-between rounded-lg px-2 py-2 text-left text-sm transition-colors ${editingKey === s.key ? 'bg-surface-2 font-medium' : 'hover:bg-surface-2'}`}
                    >
                      <div className="flex items-center gap-2 min-w-0">
                        <span className="truncate font-medium text-ink">{s.key}</span>
                        <Badge tone="neutral">{renderValue(s.value)}</Badge>
                      </div>
                    </button>
                  </li>
                ))}
          </ul>
        </Card>

        {editingKey !== null && (
          <Card className="space-y-4 p-4">
            <div className="flex items-center gap-2 mb-2">
              <span className="text-xs font-semibold text-ink-3 uppercase tracking-wider">Setting: {editingKey}</span>
            </div>

            <Field id="cms-setting-value" label="Value (JSON)" hint='Enter a JSON value (string, number, boolean, object, or array).'>
              {(a) => (
                <Textarea
                  {...a}
                  rows={8}
                  className="font-mono text-xs"
                  value={typeof editingValue === 'string' ? editingValue : JSON.stringify(editingValue, null, 2)}
                  onChange={(e) => setEditingValue(parseValue(e.target.value))}
                  disabled={!canEdit}
                />
              )}
            </Field>

            <div className="flex flex-wrap gap-2">
              {canEdit && <Button onClick={save} loading={saving} disabled={!canEdit}><Save className="h-4 w-4" />Save</Button>}
              <Button variant="secondary" onClick={cancelEdit}>Cancel</Button>
              <Button variant="ghost" onClick={() => remove(editingKey)}><SlidersIcon className="h-4 w-4" />Delete</Button>
            </div>
          </Card>
        )}

        {editingKey === null && (
          <Card className="p-4">
            <DataTable
              columns={[
                {
                  header: 'Key',
                  cell: (s: CmsSetting) => <span className="text-sm font-medium text-ink truncate">{s.key}</span>,
                  primary: true,
                },
                {
                  header: 'Value',
                  cell: (s: CmsSetting) => <span className="text-sm text-ink-2 truncate max-w-xs">{renderValue(s.value)}</span>,
                },
                {
                  header: 'Updated',
                  cell: (s: CmsSetting) => <span className="text-xs text-ink-3">{s.updatedAt ?? '—'}</span>,
                },
              ]}
              rows={settings}
              rowKey={(s) => s.key}
              loading={loading}
            />
          </Card>
        )}
      </div>
    </>
  )
}
