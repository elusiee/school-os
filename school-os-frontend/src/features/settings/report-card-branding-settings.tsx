import { useEffect, useState, type ChangeEvent } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Button } from '@/components/ui/button'
import { Field, Input, Skeleton } from '@/components/ui/primitives'
import { apiRequest } from '@/lib/api/mutator'
import { assignBranchHeadTeacher, getBranchSignatorySettings, setBranchSignatoryLocked, updateHeadTeacherSignature, updateSchoolStamp, uploadReportCardImage } from '@/lib/api/report-card-signatories'
import { normalizeError } from '@/lib/api/errors'
import { useToasts } from '@/stores/toast'

interface StaffDirectoryPage { content?: { id?: string; firstName?: string; lastName?: string; email?: string }[] }

export function ReportCardBrandingSettings({ branchId, canEdit }: { branchId?: string; canEdit: boolean }) {
  const enabled = canEdit && !!branchId
  const qc = useQueryClient()
  const toast = useToasts((s) => s.push)
  const [staffSearch, setStaffSearch] = useState('')
  const settings = useQuery({ queryKey: ['report-card-branch-signatory', branchId], queryFn: () => getBranchSignatorySettings(branchId!), enabled, retry: false })
  const staff = useQuery({ queryKey: ['report-card-signatory-staff', branchId, staffSearch], queryFn: () => apiRequest<StaffDirectoryPage>({ url: '/users', method: 'GET', params: { search: staffSearch || undefined, page: 0, size: 100 } }), enabled, retry: false })
  const [headTeacher, setHeadTeacher] = useState('')
  const [title, setTitle] = useState('Principal')
  const [busy, setBusy] = useState(false)
  useEffect(() => { setHeadTeacher(settings.data?.headTeacherUserId ?? ''); setTitle(settings.data?.title || 'Principal') }, [settings.data])
  if (!canEdit) return null

  const refresh = async () => {
    await Promise.all([
      qc.invalidateQueries({ queryKey: ['report-card-branch-signatory', branchId] }),
      qc.invalidateQueries({ queryKey: ['report-card-signatory-settings'] }),
    ])
  }
  const saveAssignment = async () => {
    if (!branchId) return
    setBusy(true)
    try {
      await assignBranchHeadTeacher(branchId, headTeacher || null, title)
      await refresh()
      toast('Branch report-card signatory saved.', 'ok')
    } catch (error) { toast(normalizeError(error).message, 'danger') } finally { setBusy(false) }
  }
  const uploadHeadSignature = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0]
    if (!file || !branchId) return
    setBusy(true)
    try {
      const asset = await uploadReportCardImage('/report-card/signatories/branch/' + encodeURIComponent(branchId) + '/signature/upload', file)
      if (!asset.id) throw new Error('The image upload did not return an asset id')
      await updateHeadTeacherSignature(branchId, 'CUSTOM', asset.id)
      await refresh()
      toast('Head-teacher / principal signature image saved.', 'ok')
    } catch (error) { toast(normalizeError(error).message, 'danger') } finally { setBusy(false); event.target.value = '' }
  }
  const useGeneratedHeadSignature = async () => {
    if (!branchId) return
    setBusy(true)
    try {
      await updateHeadTeacherSignature(branchId, 'DEFAULT')
      await refresh()
      toast('Generated cursive signature selected.', 'ok')
    } catch (error) { toast(normalizeError(error).message, 'danger') } finally { setBusy(false) }
  }
  const changeLock = async (locked: boolean) => {
    if (!branchId) return
    setBusy(true)
    try {
      await setBranchSignatoryLocked(branchId, locked)
      await refresh()
      toast(locked ? 'Branch signatory locked.' : 'Branch signatory unlocked.', 'ok')
    } catch (error) { toast(normalizeError(error).message, 'danger') } finally { setBusy(false) }
  }
  const uploadStamp = async (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0]
    if (!file) return
    setBusy(true)
    try {
      const asset = await uploadReportCardImage('/report-card/signatories/stamp/upload', file)
      if (!asset.id) throw new Error('The image upload did not return an asset id')
      await updateSchoolStamp(asset.id)
      await refresh()
      toast('School report-card stamp saved.', 'ok')
    } catch (error) { toast(normalizeError(error).message, 'danger') } finally { setBusy(false); event.target.value = '' }
  }
  const removeStamp = async () => {
    setBusy(true)
    try {
      await updateSchoolStamp(null)
      await refresh()
      toast('School report-card stamp removed.', 'ok')
    } catch (error) { toast(normalizeError(error).message, 'danger') } finally { setBusy(false) }
  }

  return (
    <div className="space-y-4">
      <section className="rounded-xl border border-line p-4">
        <h3 className="text-sm font-semibold text-ink">Branch head-teacher signatory</h3>
        <p className="mt-1 text-xs text-ink-3">Delegating a staff member here lets them set their signature for this branch. Lock the approved configuration to prevent changes.</p>
        {!branchId ? <p className="mt-3 text-sm text-warn">Select a branch to manage its signatory.</p> : settings.isPending || staff.isPending ? <Skeleton className="mt-3 h-20 w-full" /> : (
          <div className="mt-3 space-y-3">
            {settings.isError && <p role="alert" className="text-sm text-danger">Could not load this branch's signatory settings.</p>}
            {staff.isError && <p role="alert" className="text-sm text-danger">Organization staff list unavailable. Check that you have permission to view staff.</p>}
            <Field id="report-card-staff-search" label="Find staff member">
              {(a) => <Input {...a} value={staffSearch} placeholder="Search by name or email" disabled={busy || staff.isError} onChange={(e) => setStaffSearch(e.target.value)} />}
            </Field>
            <Field id="report-card-head-teacher" label="Head teacher / principal">
              {(a) => <select {...a} value={headTeacher} disabled={busy || settings.data?.locked || staff.isError} onChange={(e) => setHeadTeacher(e.target.value)} className="h-10 w-full rounded-lg border border-line bg-surface px-3 text-sm">
                <option value="">No branch signatory</option>
                {settings.data?.headTeacherUserId && !(staff.data?.content ?? []).some((person) => person.id === settings.data?.headTeacherUserId) && <option value={settings.data.headTeacherUserId}>{settings.data.headTeacherName || 'Current head teacher'}</option>}
                {(staff.data?.content ?? []).filter((person) => person.id).map((person) => <option key={person.id} value={person.id}>{[person.firstName, person.lastName].filter(Boolean).join(' ') || person.email || person.id}</option>)}
              </select>}
            </Field>
            <Field id="report-card-head-title" label="Printed title">
              {(a) => <Input {...a} value={title} maxLength={80} disabled={busy || settings.data?.locked} onChange={(e) => setTitle(e.target.value)} />}
            </Field>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="text-xs text-ink-3">{settings.data?.locked ? `Locked · configuration v${settings.data.configurationVersion}` : `Unlocked · configuration v${settings.data?.configurationVersion ?? 1}`}</span>
              <div className="flex gap-2">
                <Button size="sm" variant="secondary" disabled={busy || !branchId || settings.data?.locked} onClick={() => void saveAssignment()}>Save assignment</Button>
                {settings.data?.locked
                  ? <Button size="sm" variant="secondary" disabled={busy} onClick={() => void changeLock(false)}>Unlock</Button>
                  : <Button size="sm" variant="secondary" disabled={busy || !settings.data} onClick={() => void changeLock(true)}>Lock approved signature</Button>}
              </div>
            </div>
            {settings.data?.canManageHeadTeacherSignature && (
              <div className="flex flex-wrap items-center gap-2 border-t border-line pt-3">
                <div className="mr-auto">
                  <p className="text-sm font-medium text-ink">{title || 'Principal'} signature image</p>
                  <p className="text-xs text-ink-3">{settings.data.signatureMode === 'CUSTOM' && settings.data.signatureAssetId ? 'Custom image uploaded' : 'Generated cursive script'}</p>
                </div>
                <Button type="button" size="sm" variant="secondary" disabled={busy || settings.data.locked} onClick={() => void useGeneratedHeadSignature()}>Use generated</Button>
                <label className="inline-flex cursor-pointer">
                  <input className="sr-only" type="file" accept="image/png,image/jpeg" disabled={busy || settings.data.locked} onChange={(e) => void uploadHeadSignature(e)} />
                  <span className="rounded-lg border border-line px-3 py-2 text-sm hover:bg-surface-2">{settings.data.signatureAssetId ? 'Replace image' : 'Upload image'}</span>
                </label>
              </div>
            )}
          </div>
        )}
      </section>
      <section className="rounded-xl border border-line p-4">
        <h3 className="text-sm font-semibold text-ink">Organization-wide report-card stamp</h3>
        <p className="mt-1 text-xs text-ink-3">The same school stamp is used on report cards in every branch. Issued cards keep their captured stamp image.</p>
        <div className="mt-3 flex flex-wrap items-center gap-2">
          <label className="inline-flex cursor-pointer">
            <input className="sr-only" type="file" accept="image/png,image/jpeg" disabled={busy} onChange={(e) => void uploadStamp(e)} />
            <span className="rounded-lg border border-line px-3 py-2 text-sm hover:bg-surface-2">{settings.data?.schoolStampAssetId ? 'Replace stamp' : 'Upload stamp'}</span>
          </label>
          {settings.data?.schoolStampAssetId && <><span className="text-xs text-ink-3">Stamp is configured</span><Button type="button" size="sm" variant="secondary" disabled={busy} onClick={() => void removeStamp()}>Remove</Button></>}
        </div>
      </section>
    </div>
  )
}