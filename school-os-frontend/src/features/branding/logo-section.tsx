import { useEffect, useRef, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { ImageUp, Trash2 } from 'lucide-react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useRun } from '@/features/shared/actions'
import { getBrandingQueryKey, logoBranding, useBranding, useClearLogo, useSetLogo } from '@/lib/api/generated/endpoints/branding-controller/branding-controller'
import { useUploadAsset } from '@/lib/api/generated/endpoints/asset-controller/asset-controller'
import { UploadAssetCategory } from '@/lib/api/generated/model'
import { ConfirmDialog } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/primitives'

export const MAX_LOGO_BYTES = 2 * 1024 * 1024
export const LOGO_TYPES = ['image/png', 'image/jpeg', 'image/webp', 'image/svg+xml']

/** Checks a chosen file before it is sent. The server still has the final say. */
export function logoProblem(file: { type: string; size: number }): string | null {
  if (!LOGO_TYPES.includes(file.type)) return 'Choose a PNG, JPG, WebP or SVG image.'
  if (file.size > MAX_LOGO_BYTES) return 'The image is larger than 2 MB. Choose a smaller one.'
  return null
}

/** The picture itself, fetched with the person's own sign-in (GET /branding/logo returns the file, not JSON). */
function useLogoPreview(enabled: boolean, version: string | undefined) {
  const q = useQuery({
    queryKey: ['branding-logo-preview', version],
    enabled,
    retry: false,
    staleTime: 5 * 60_000,
    queryFn: async () => URL.createObjectURL((await logoBranding({ responseType: 'blob' })) as unknown as Blob),
  })
  const url = q.data
  useEffect(() => () => { if (url) URL.revokeObjectURL(url) }, [url])
  return q
}

export function LogoSection() {
  const { has } = usePermissions()
  const qc = useQueryClient()
  const run = useRun()
  const input = useRef<HTMLInputElement>(null)
  const [problem, setProblem] = useState<string | null>(null)
  const [confirm, setConfirm] = useState(false)
  const info = useBranding({ query: { retry: false } })
  const logo = info.data?.logo
  const preview = useLogoPreview(!!logo, logo?.id)
  const upload = useUploadAsset(), setLogo = useSetLogo(), clear = useClearLogo()
  const canManage = has('BRANDING_MANAGE')
  const canUpload = has('ASSET_UPLOAD')

  const refresh = () => qc.invalidateQueries({ queryKey: getBrandingQueryKey() })
  const onFile = async (file: File | undefined) => {
    if (!file) return
    const bad = logoProblem(file)
    setProblem(bad)
    if (bad) return
    await run(async () => {
      const asset = await upload.mutateAsync({ data: { file }, params: { category: UploadAssetCategory.LOGO, name: file.name } })
      if (!asset.id) throw new Error('The upload did not return an image id.')
      await setLogo.mutateAsync({ data: { assetId: asset.id } })
      await refresh()
    }, 'Logo updated.')
    if (input.current) input.current.value = ''
  }

  return (
    <>
      <div className="flex flex-wrap items-center gap-5">
        <div className="flex h-24 w-24 items-center justify-center overflow-hidden rounded-xl border border-line bg-surface-2" aria-label="Current logo">
          {info.isPending ? <Skeleton className="h-full w-full" />
            : preview.data ? <img src={preview.data} alt="School logo" className="h-full w-full object-contain" />
            : <span className="px-2 text-center text-xs text-ink-3">{logo ? 'Preview unavailable' : 'No logo yet'}</span>}
        </div>
        <div className="space-y-1 text-sm">
          {logo ? <p className="font-medium text-ink">{logo.name || logo.fileName}</p> : <p className="text-ink-2">Your school has no logo. The product mark is shown instead.</p>}
          {logo?.sizeBytes != null && <p className="text-xs text-ink-3">{Math.max(1, Math.round(logo.sizeBytes / 1024))} KB</p>}
          <p className="text-xs text-ink-3">PNG, JPG, WebP or SVG, up to 2 MB. Used on the sign-in page, the sidebar and report cards.</p>
        </div>
      </div>
      {info.isError && <p role="alert" className="text-sm text-danger">The logo could not be loaded.</p>}
      {problem && <p role="alert" className="text-sm font-medium text-danger">{problem}</p>}
      {canManage && (
        <div className="flex flex-wrap gap-2">
{canUpload && (
              <>
                <input ref={input} type="file" accept={LOGO_TYPES.join(',')} aria-label="Choose logo file" className="sr-only" onChange={(e) => void onFile(e.target.files?.[0])} />
                <Button type="button" variant="secondary" loading={upload.isPending || setLogo.isPending} onClick={() => input.current?.click()}><ImageUp className="h-4 w-4" aria-hidden />{logo ? 'Replace logo' : 'Upload logo'}</Button>
              </>
            )}
          {logo && <Button variant="ghost" onClick={() => setConfirm(true)}><Trash2 className="h-4 w-4" aria-hidden />Remove logo</Button>}
        </div>
      )}
      <ConfirmDialog open={confirm} onOpenChange={setConfirm} title="Remove the school logo?" confirmLabel="Remove logo" danger
        description="The sign-in page, sidebar and report cards go back to the product mark. The image file stays in your school's files."
        onConfirm={async () => { await run(async () => { await clear.mutateAsync(); await refresh() }, 'Logo removed.') }} />
    </>
  )
}
