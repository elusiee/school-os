import { useEffect, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/primitives'
import { normalizeError } from '@/lib/api/errors'
import { getMySignatorySettings, updateHeadTeacherSignature, updateTeacherSignature, uploadReportCardImage } from '@/lib/api/report-card-signatories'
import { useToasts } from '@/stores/toast'

export function ReportCardSignatorySettings() {
  const query = useQuery({ queryKey: ['report-card-signatory-settings'], queryFn: getMySignatorySettings, retry: false })
  const settings = query.data
  const toast = useToasts((s) => s.push)
  const qc = useQueryClient()
  const [teacherAsset, setTeacherAsset] = useState('')
  const [headAsset, setHeadAsset] = useState('')
  const [busy, setBusy] = useState(false)
  useEffect(() => {
    setTeacherAsset(settings?.teacherSignatureAssetId ?? '')
    setHeadAsset(settings?.signatureAssetId ?? '')
  }, [settings])
  if (query.isError) return <Card className="mb-6 p-4"><p role="alert" className="text-sm text-danger">Signature settings are unavailable. Reload the page or contact an administrator.</p></Card>
  if (!settings || (!settings.canManageTeacherSignature && !settings.canManageHeadTeacherSignature)) return null

  const upload = async (event: React.ChangeEvent<HTMLInputElement>, kind: 'teacher' | 'head') => {
    const file = event.target.files?.[0]
    if (!file) return
    setBusy(true)
    try {
      const url = kind === 'teacher'
        ? '/report-card/signatories/me/teacher-signature/upload'
        : '/report-card/signatories/branch/' + encodeURIComponent(settings.branchId ?? '') + '/signature/upload'
      const asset = await uploadReportCardImage(url, file)
      if (!asset.id) throw new Error('The image upload did not return an asset id')
      if (kind === 'teacher') {
        setTeacherAsset(asset.id)
        await updateTeacherSignature('CUSTOM', asset.id)
      } else {
        setHeadAsset(asset.id)
        await updateHeadTeacherSignature(settings.branchId!, 'CUSTOM', asset.id)
      }
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['report-card-signatory-settings'] }),
        qc.invalidateQueries({ queryKey: ['report-card-render'] }),
      ])
      toast('Signature image saved.', 'ok')
    } catch (error) {
      toast(normalizeError(error).message, 'danger')
    } finally {
      setBusy(false)
      event.target.value = ''
    }
  }

  const useDefault = async (kind: 'teacher' | 'head') => {
    setBusy(true)
    try {
      if (kind === 'teacher') await updateTeacherSignature('DEFAULT')
      else if (settings.branchId) await updateHeadTeacherSignature(settings.branchId, 'DEFAULT')
      await Promise.all([
        qc.invalidateQueries({ queryKey: ['report-card-signatory-settings'] }),
        qc.invalidateQueries({ queryKey: ['report-card-render'] }),
      ])
      toast('Generated signature selected.', 'ok')
    } catch (error) {
      toast(normalizeError(error).message, 'danger')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Card className="mb-6 space-y-4 p-4">
      <div>
        <h2 className="text-sm font-semibold text-ink">Report-card signatures</h2>
        <p className="mt-1 text-xs text-ink-3">Choose the generated script signature or upload a signature image. Finalized report cards keep the version issued with them.</p>
      </div>
      {settings.canManageTeacherSignature && (
        <div className="flex flex-wrap items-center gap-2 border-t border-line pt-3">
          <div className="mr-auto">
            <span className="text-sm font-medium">Your class-teacher signature</span>
            <p className="text-xs text-ink-3">{settings.teacherSignatureMode === 'CUSTOM' && teacherAsset ? 'Custom image uploaded' : 'Generated cursive script'}</p>
          </div>
          <Button type="button" size="sm" variant="secondary" disabled={busy} onClick={() => void useDefault('teacher')}>Use generated</Button>
          <label className="inline-flex cursor-pointer">
            <input className="sr-only" type="file" accept="image/png,image/jpeg" disabled={busy} onChange={(e) => void upload(e, 'teacher')} />
            <span className="rounded-lg border border-line px-3 py-2 text-sm hover:bg-surface-2">{teacherAsset ? 'Replace image' : 'Upload image'}</span>
          </label>
        </div>
      )}
      {settings.canManageHeadTeacherSignature && (
        <div className="flex flex-wrap items-center gap-2 border-t border-line pt-3">
          <div className="mr-auto">
            <span className="text-sm font-medium">Your {settings.title || 'Principal'} signature · {settings.locked ? 'locked' : 'unlocked'}</span>
            <p className="text-xs text-ink-3">{settings.signatureMode === 'CUSTOM' && headAsset ? 'Custom image uploaded' : 'Generated cursive script'}</p>
          </div>
          <Button type="button" size="sm" variant="secondary" disabled={busy || settings.locked} onClick={() => void useDefault('head')}>Use generated</Button>
          <label className="inline-flex cursor-pointer">
            <input className="sr-only" type="file" accept="image/png,image/jpeg" disabled={busy || settings.locked} onChange={(e) => void upload(e, 'head')} />
            <span className="rounded-lg border border-line px-3 py-2 text-sm hover:bg-surface-2">{headAsset ? 'Replace image' : 'Upload image'}</span>
          </label>
        </div>
      )}
    </Card>
  )
}