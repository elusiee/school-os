import { useEffect, useState } from 'react'
import { Plus, Trash2, Image as ImageIcon, EyeOff, RefreshCw } from 'lucide-react'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { Card, Badge, Field, Input } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { DataTable } from '@/components/ui/data-table'
import { useToasts } from '@/stores/toast'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import {
  listMedia, uploadMedia, deleteMedia, togglePublishMedia,
  type CmsMedia, type CmsMediaUpload,
} from '@/lib/api/cms'

export function CmsMediaPage() {
  const { has } = useAdminPermissions()
  const { push: toast } = useToasts()
  const canView = has('CMS_MEDIA_VIEW')
  const canUpload = has('CMS_MEDIA_UPLOAD')
  const canDelete = has('CMS_MEDIA_DELETE')

  const [media, setMedia] = useState<CmsMedia[]>([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [uploadOpen, setUploadOpen] = useState(false)
  const [file, setFile] = useState<File | null>(null)
  const [altText, setAltText] = useState('')
  const [caption, setCaption] = useState('')
  const [publishImmediately, setPublishImmediately] = useState(false)
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [deleteTarget, setDeleteTarget] = useState<{ id: string; filename: string } | null>(null)
  const [confirmPublish, setConfirmPublish] = useState(false)
  const [publishTarget, setPublishTarget] = useState<{ id: string; publish: boolean } | null>(null)

  const load = async () => {
    setLoading(true)
    setError(null)
    try {
      const loaded = await listMedia()
      setMedia(loaded)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not load media.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { if (canView) void load() }, [canView])

  const openUpload = () => { setFile(null); setAltText(''); setCaption(''); setPublishImmediately(false); setUploadOpen(true) }

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const f = e.target.files?.[0] ?? null
    setFile(f)
  }

  const doUpload = async () => {
    if (!file) return
    setSaving(true)
    setError(null)
    try {
      await uploadMedia({
        file,
        altText: altText || undefined,
        caption: caption || undefined,
        publishImmediately,
      })
      setUploadOpen(false)
      setFile(null)
      setAltText('')
      setCaption('')
      setPublishImmediately(false)
      toast('Media uploaded.', 'ok')
      void load()
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Upload failed.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setSaving(false)
    }
  }

  const requestDelete = (id: string, filename: string) => {
    setDeleteTarget({ id, filename })
    setConfirmDelete(true)
  }

  const doDelete = async () => {
    if (!deleteTarget) return
    setSaving(true)
    try {
      await deleteMedia(deleteTarget.id)
      setMedia((prev) => prev.filter((m) => m.id !== deleteTarget!.id))
      toast(`Deleted "${deleteTarget.filename}".`, 'ok')
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not delete.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setDeleteTarget(null)
      setConfirmDelete(false)
      setSaving(false)
    }
  }

  const requestToggle = (id: string, publish: boolean) => {
    setPublishTarget({ id, publish })
    setConfirmPublish(true)
  }

  const doToggle = async () => {
    if (!publishTarget) return
    setSaving(true)
    try {
      await togglePublishMedia(publishTarget.id, publishTarget.publish)
      setMedia((prev) => prev.map((m) => m.id === publishTarget!.id ? { ...m, isPublished: publishTarget!.publish } : m))
      toast(`Media ${publishTarget.publish ? 'published' : 'unpublished'}.`, 'ok')
    } catch (e) {
      const message = e instanceof Error ? e.message : 'Could not update publish state.'
      setError(message)
      toast(message, 'danger')
    } finally {
      setPublishTarget(null)
      setConfirmPublish(false)
      setSaving(false)
    }
  }

  const formatBytes = (b: number | null) => {
    if (!b) return '—'
    const units = ['B', 'KB', 'MB', 'GB']
    let size = b, i = 0
    while (size >= 1024 && i < units.length - 1) { size /= 1024; i++ }
    return `${size.toFixed(1)} ${units[i]}`
  }

  if (!canView) return <ErrorState error="CMS_MEDIA_VIEW is required to open the media library." />

  return (
    <>
      <PageHeader
        title="Media Library"
        description="Upload, preview, replace, and publish website media assets. Unpublished media is not served on the public site."
        actions={(
          <div className="flex flex-wrap gap-2">
            {canUpload && <Button onClick={openUpload} disabled={saving}><Plus className="h-4 w-4" />Upload</Button>}
          </div>
        )}
      />

      {error && (
        <div role="alert" className="mb-4 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</div>
      )}

      <DataTable
        columns={[
          {
            header: 'Preview',
            cell: (m: CmsMedia) => (
              <div className="flex items-center gap-3">
                <img src={m.contentUrl ?? `/api/v1/public/website/media/${m.storageKey}`} alt={m.altText ?? m.originalFilename} className="h-12 w-16 rounded-lg border border-line object-cover bg-surface-2" />
                <span className="truncate text-sm text-ink">{m.originalFilename}</span>
              </div>
            ),
            className: 'w-48',
          },
          {
            header: 'Type',
            cell: (m: CmsMedia) => <span className="text-xs text-ink-2">{m.contentType}</span>,
            className: 'w-24',
          },
          {
            header: 'Size',
            cell: (m: CmsMedia) => <span className="text-xs text-ink-2">{formatBytes(m.sizeBytes)}</span>,
            className: 'w-20 text-right',
          },
          {
            header: 'Storage key',
            cell: (m: CmsMedia) => <span className="text-xs text-ink-3 truncate max-w-xs">{m.storageKey}</span>,
          },
          {
            header: 'Published',
            cell: (m: CmsMedia) => (
              <Badge tone={m.isPublished ? 'ok' : 'neutral'}>{m.isPublished ? 'Yes' : 'No'}</Badge>
            ),
            className: 'w-24',
          },
          {
            header: 'Alt text',
            cell: (m: CmsMedia) => <span className="text-xs text-ink-2">{m.altText ?? '—'}</span>,
          },
          {
            header: 'Actions',
            cell: (m: CmsMedia) => (
              <div className="flex items-center gap-2">
                {canUpload && (
                  <Button size="sm" variant="ghost" onClick={() => requestToggle(m.id, !m.isPublished)}>
                    {m.isPublished ? <EyeOff className="h-4 w-4" /> : <ImageIcon className="h-4 w-4" />}
                  </Button>
                )}
                {canDelete && (
                  <Button size="sm" variant="ghost" onClick={() => requestDelete(m.id, m.originalFilename)}>
                    <Trash2 className="h-4 w-4" />
                  </Button>
                )}
              </div>
            ),
            className: 'w-32',
          },
        ]}
        rows={media}
        rowKey={(m) => m.id}
        loading={loading}
      />

      <ConfirmDialog
        open={confirmDelete}
        onOpenChange={setConfirmDelete}
        title="Delete media?"
        description={`The file "${deleteTarget?.filename}" will be removed from storage. Pages referencing it may show a broken image.`}
        confirmLabel="Delete"
        danger
        onConfirm={doDelete}
      />

      <ConfirmDialog
        open={confirmPublish}
        onOpenChange={setConfirmPublish}
        title={`Media ${publishTarget?.publish ? 'publish' : 'unpublish'}?`}
        description="This changes whether the file is served on the public site."
        confirmLabel={publishTarget?.publish ? 'Publish' : 'Unpublish'}
        onConfirm={doToggle}
      />

      {uploadOpen && (
        <Card className="p-4 space-y-4">
          <div>
            <h3 className="text-sm font-semibold text-ink">Upload file</h3>
            <p className="text-xs text-ink-3">Validated and scanned before publishing.</p>
          </div>
          <Field id="media-file" label="File" required>
            {(a) => (
              <input {...a} type="file" onChange={handleFileChange} disabled={saving} accept="image/*,.pdf" className="block w-full text-sm text-ink file:mr-4 file:py-2 file:px-4 file:rounded-md file:border-0 file:text-sm file:font-semibold file:bg-brand file:text-brand-foreground hover:file:bg-brand/90" />
            )}
          </Field>
          <Field id="media-alt" label="Alt text">
            {(a) => <Input {...a} value={altText} onChange={(e) => setAltText(e.target.value)} disabled={saving} placeholder="Descriptive alt text for accessibility" />}
          </Field>
          <Field id="media-caption" label="Caption">
            {(a) => <Input {...a} value={caption} onChange={(e) => setCaption(e.target.value)} disabled={saving} placeholder="Optional caption" />}
          </Field>
          <div className="flex items-center gap-2">
            <input id="media-publish" type="checkbox" checked={publishImmediately} onChange={(e) => setPublishImmediately(e.target.checked)} disabled={saving} />
            <label htmlFor="media-publish" className="text-sm text-ink">Publish immediately (after scan)</label>
          </div>
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setUploadOpen(false)} disabled={saving}>Cancel</Button>
            <Button onClick={doUpload} loading={saving} disabled={!file || saving}>Upload</Button>
          </div>
        </Card>
      )}
    </>
  )
}
