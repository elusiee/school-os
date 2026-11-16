import { useEffect } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Download, Trash2 } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Badge, Skeleton } from '@/components/ui/primitives'
import { ErrorState } from '@/components/ui/states'
import { useLocale } from '@/features/settings/brand-context'
import { useRun } from '@/features/shared/actions'
import { formatBytes } from '@/features/support/support-model'
import { content, useGetAsset } from '@/lib/api/generated/endpoints/asset-controller/asset-controller'
import type { AssetResponse } from '@/lib/api/generated/model'
import { downloadAsset } from './asset-files'
import { assetTitle, canDeleteAsset, categoryLabel, isImage } from './files-model'

function Fact({ label, children, mono }: { label: string; children: React.ReactNode; mono?: boolean }) {
  return <div><dt className="text-xs font-medium uppercase tracking-wide text-ink-3">{label}</dt><dd className={mono ? 'mt-0.5 break-all font-mono text-xs text-ink' : 'mt-0.5 break-words text-sm text-ink'}>{children || '-'}</dd></div>
}

/** The picture itself, fetched with the person's own sign-in (GET /assets/{id}/content?inline=true returns the file, not JSON). */
function useAssetPreview(id: string | undefined, enabled: boolean) {
  const q = useQuery({
    queryKey: ['asset-preview', id],
    enabled: enabled && !!id,
    retry: false,
    staleTime: 0,
    gcTime: 0,
    queryFn: async () => URL.createObjectURL((await content(id!, { inline: true }, { responseType: 'blob' })) as unknown as Blob),
  })
  const url = q.data
  useEffect(() => () => { if (url) URL.revokeObjectURL(url) }, [url])
  return q
}

/** One file, read fresh from the server (GET /assets/{id}), with a preview for pictures. */
export function AssetDetailDialog({ assetId, onClose, canDelete, onDelete }: { assetId: string | null; onClose: () => void; canDelete: boolean; onDelete: (a: AssetResponse) => void }) {
  const { dateTime } = useLocale()
  const run = useRun()
  const q = useGetAsset(assetId ?? '', { query: { enabled: !!assetId, retry: false } })
  const a = q.data
  const preview = useAssetPreview(a?.id, !!a && isImage(a.contentType))
  return (
    <Modal open={!!assetId} onOpenChange={(o) => !o && onClose()} size="md" title={a ? assetTitle(a) : 'File'}
      footer={<>
        {a && canDelete && canDeleteAsset(a) && <Button variant="secondary" className="mr-auto text-danger" onClick={() => onDelete(a)}><Trash2 className="h-4 w-4" aria-hidden />Delete</Button>}
        <Button variant="secondary" onClick={onClose}>Close</Button>
        {a && <Button onClick={() => void run(() => downloadAsset(a))}><Download className="h-4 w-4" aria-hidden />Download</Button>}
      </>}>
      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : !a ? <div className="space-y-2"><Skeleton className="h-4 w-1/2" /><Skeleton className="h-4 w-full" /><Skeleton className="h-4 w-2/3" /></div>
        : (
          <div className="space-y-4">
            {isImage(a.contentType) && preview.data && <div className="flex max-h-64 items-center justify-center overflow-hidden rounded-lg border border-line bg-surface-2 p-2"><img src={preview.data} alt={`Preview of ${assetTitle(a)}`} className="max-h-60 object-contain" /></div>}
            {a.schoolLogo && <p role="status" className="text-sm text-ink-2"><Badge tone="brand">School logo</Badge> This file is the school's logo, so it cannot be deleted here.</p>}
            <dl className="grid gap-4 sm:grid-cols-2">
              <Fact label="Name">{a.name}</Fact>
              <Fact label="File name">{a.fileName}</Fact>
              <Fact label="Category">{categoryLabel(a.category)}</Fact>
              <Fact label="Type">{a.contentType}</Fact>
              <Fact label="Size">{formatBytes(a.sizeBytes)}</Fact>
              <Fact label="Uploaded">{dateTime(a.createdAt)}</Fact>
              <Fact label="Uploaded by">{a.uploadedBy?.name}</Fact>
              <div className="sm:col-span-2"><Fact label="Checksum (SHA-256)" mono>{a.sha256}</Fact></div>
            </dl>
          </div>
        )}
    </Modal>
  )
}
