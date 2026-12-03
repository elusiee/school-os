import { useEffect, useRef, useState } from 'react'
import { QRCodeSVG } from 'qrcode.react'
import { Button } from '@/components/ui/button'
import { Card } from '@/components/ui/primitives'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { normalizeError } from '@/lib/api/errors'
import { getGetProfileQueryKey } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import {
  getStudentIdCardAsset,
  useGetStudentIdCardStatus,
  useGetStudentProfilePhoto,
  useIssueStudentIdCard,
  useRemoveStudentProfilePhoto,
  useRevokeStudentIdCard,
  useUploadStudentProfilePhoto,
  useViewStudentIdCard,
  type StudentIdCardIssue,
} from '@/lib/api/student-id-cards'
import { useQueryClient } from '@tanstack/react-query'
import { useToasts } from '@/stores/toast'

type StudentCardProfile = {
  id: string
  firstName?: string | null
  lastName?: string | null
  otherNames?: string | null
  profilePhotoUrl?: string | null
  enrollmentStatus?: string | null
}

export function StudentIdCardTools({ student, canManage, canUploadPhoto }: { student: StudentCardProfile; canManage: boolean; canUploadPhoto: boolean }) {
  const queryClient = useQueryClient()
  const toast = useToasts((state) => state.push)
  const cardStatus = useGetStudentIdCardStatus(student.id, true)
  const photo = useGetStudentProfilePhoto(student.id, !!student.profilePhotoUrl)
  const uploadPhoto = useUploadStudentProfilePhoto(student.id)
  const removePhoto = useRemoveStudentProfilePhoto(student.id)
  const issueCard = useIssueStudentIdCard(student.id)
  const viewCard = useViewStudentIdCard(student.id)
  const revokeCard = useRevokeStudentIdCard(student.id)
  const fileInput = useRef<HTMLInputElement>(null)
  const printContent = useRef<HTMLDivElement>(null)
  const [photoUrl, setPhotoUrl] = useState('')
  const [issuedCard, setIssuedCard] = useState<StudentIdCardIssue | null>(null)
  const [printOpen, setPrintOpen] = useState(false)
  const [removeConfirm, setRemoveConfirm] = useState(false)
  const [replaceConfirm, setReplaceConfirm] = useState(false)
  const [revokeConfirm, setRevokeConfirm] = useState(false)
  const name = [student.firstName, student.otherNames, student.lastName].filter(Boolean).join(' ') || 'Student'
  const signatories = [
    { title: 'Class Teacher', name: issuedCard?.classTeacherName, mode: issuedCard?.teacherSignatureMode, assetId: issuedCard?.teacherSignatureAssetId },
    { title: issuedCard?.headTeacherTitle || 'Head Teacher', name: issuedCard?.headTeacherName, mode: issuedCard?.headTeacherSignatureMode, assetId: issuedCard?.headTeacherSignatureAssetId },
  ]

  useEffect(() => {
    if (!photo.data) { setPhotoUrl(''); return }
    const url = URL.createObjectURL(photo.data)
    setPhotoUrl(url)
    return () => URL.revokeObjectURL(url)
  }, [photo.data])

  const [signatoryImageUrls, setSignatoryImageUrls] = useState<Record<string, string>>({})
  useEffect(() => {
    if (!issuedCard) { setSignatoryImageUrls({}); return }
    let cancelled = false
    const urls: string[] = []
    const assetIds = [...new Set([
      issuedCard.schoolLogoAssetId,
      issuedCard.teacherSignatureAssetId,
      issuedCard.headTeacherSignatureAssetId,
      issuedCard.schoolStampAssetId,
    ].filter((assetId): assetId is string => !!assetId))]
    if (assetIds.length === 0) { setSignatoryImageUrls({}); return }
    void Promise.allSettled(assetIds.map(async (assetId) => {
      const blob = await getStudentIdCardAsset(student.id, assetId)
      const url = URL.createObjectURL(blob)
      urls.push(url)
      return [assetId, url] as const
    })).then((results) => {
      if (cancelled) { urls.forEach(URL.revokeObjectURL); return }
      const entries = results.flatMap((result) => result.status === 'fulfilled' ? [result.value] : [])
      const failures = results.filter((result) => result.status === 'rejected')
      setSignatoryImageUrls(Object.fromEntries(entries))
      if (failures.length > 0) {
        toast(`Some ID card images could not be loaded: ${normalizeError(failures[0].reason).message}`, 'danger')
      }
    })
    return () => {
      cancelled = true
      urls.forEach(URL.revokeObjectURL)
    }
  }, [issuedCard, student.id, toast])

  const upload = async (file?: File) => {
    if (!file) return
    if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
      toast('Choose a JPG, PNG or WebP image.', 'danger')
      return
    }
    try {
      await uploadPhoto.mutateAsync(file)
      await queryClient.invalidateQueries({ queryKey: getGetProfileQueryKey(student.id) })
      toast('Student photo updated.', 'ok')
    } catch (error) {
      toast(normalizeError(error).message, 'danger')
    } finally {
      if (fileInput.current) fileInput.current.value = ''
    }
  }

  const remove = async () => {
    setRemoveConfirm(true)
  }

  const issue = async () => {
    if (cardStatus.data?.active) {
      setReplaceConfirm(true)
      return
    }
    try {
      const card = await issueCard.mutateAsync()
      setIssuedCard(card)
      setPrintOpen(true)
      toast(`Student ID card v${card.cardVersion} issued.`, 'ok')
    } catch (error) {
      toast(normalizeError(error).message, 'danger')
    }
  }

  const confirmRemove = async () => {
    try {
      await removePhoto.mutateAsync()
      await queryClient.invalidateQueries({ queryKey: getGetProfileQueryKey(student.id) })
      toast('Student photo removed.', 'ok')
    } catch (error) {
      toast(normalizeError(error).message, 'danger')
    } finally {
      setRemoveConfirm(false)
    }
  }

  const confirmReplace = async () => {
    try {
      const card = await issueCard.mutateAsync()
      setIssuedCard(card)
      setPrintOpen(true)
      toast(`Student ID card v${card.cardVersion} issued.`, 'ok')
    } catch (error) {
      toast(normalizeError(error).message, 'danger')
    } finally {
      setReplaceConfirm(false)
    }
  }

  const confirmRevoke = async () => {
    try {
      await revokeCard.mutateAsync()
      setIssuedCard(null)
      toast('Student ID card revoked.', 'ok')
    } catch (error) {
      toast(normalizeError(error).message, 'danger')
    } finally {
      setRevokeConfirm(false)
    }
  }

  const viewCardAgain = async () => {
    try {
      const card = await viewCard.mutateAsync()
      setIssuedCard(card)
      setPrintOpen(true)
    } catch (error) {
      toast(normalizeError(error).message, 'danger')
    }
  }

  const revoke = async () => {
    setRevokeConfirm(true)
  }

  const print = () => {
    const source = printContent.current
    if (!source) return
    const printWindow = window.open('', '_blank')
    if (!printWindow) {
      toast('Allow pop-ups to print the student ID card.', 'danger')
      return
    }
    printWindow.opener = null
    printWindow.document.open()
    printWindow.document.write(`<!doctype html><html><head><title>Student ID card</title><style>
      @page { size: letter portrait; margin: 0; }
      * { box-sizing: border-box; }
      html, body { margin: 0; padding: 0; color: #0f172a; font-family: Arial, sans-serif; -webkit-print-color-adjust: exact; print-color-adjust: exact; }
      .id-card-sheet { width: 8.5in; height: 11in; display: flex; align-items: center; justify-content: center; gap: .24in; }
      .id-card-face { width: 3.375in; height: 2.125in; overflow: hidden; border: 1px solid #cbd5e1; border-radius: .13in; position: relative; }
      .id-card-front { padding: .16in; display: grid; grid-template-rows: .48in minmax(0, 1fr); gap: .07in; color: white; }
      .id-card-front-header { display: flex; min-width: 0; align-items: center; gap: .08in; border-bottom: 1px solid rgba(255,255,255,.35); padding-bottom: .05in; }
      .id-card-logo { width: .44in; height: .44in; object-fit: contain; flex: none; border-radius: .06in; background: white; padding: .025in; }
      .id-card-school { min-width: 0; font-size: 8pt; font-weight: 700; line-height: 1.1; }
      .id-card-front-body { min-height: 0; display: grid; grid-template-columns: minmax(0,1fr) 1.02in; align-items: center; gap: .12in; }
      .id-card-photo { width: 1.02in; height: 1.3in; object-fit: cover; object-position: center; border-radius: .06in; background: white; }
      .id-card-name { font-size: 10pt; font-weight: 700; line-height: 1.1; margin: 0 0 .1in; overflow-wrap: anywhere; }
      .id-card-meta { font-size: 6.5pt; line-height: 1.2; margin: .055in 0; overflow-wrap: anywhere; }
      .id-card-back { padding: .14in; display: grid; grid-template-columns: 1.18in minmax(0, 1fr); align-items: center; gap: .12in; }
      .id-card-qr { width: 1.18in; height: 1.18in; }
      .id-card-qr svg { width: 100%; height: 100%; }
      .id-card-back-content { min-width: 0; height: 100%; display: grid; grid-template-rows: minmax(0, 1fr) auto; position: relative; }
      .id-card-instructions { min-width: 0; padding-right: .32in; font-size: 5.2pt; line-height: 1.12; overflow-wrap: anywhere; word-break: break-word; }
      .id-card-instructions p { margin: .025in 0; overflow-wrap: anywhere; word-break: break-word; }
      .id-card-signatories { min-width: 0; display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); align-items: end; gap: .06in; }
      .id-card-signatory { min-width: 0; overflow: visible; }
      .id-card-signature { display: flex; height: .28in; align-items: center; justify-content: center; overflow: visible; position: relative; border-bottom: .5px solid #94a3b8; }
      .id-card-signature img { max-width: 100%; max-height: .26in; object-fit: contain; }
      .id-card-signature-default { font-family: 'Dancing Script', cursive; font-size: 10pt; font-style: italic; line-height: 1; }
      .id-card-signatory-name { margin-top: .025in; font-size: 4.8pt; font-weight: 600; line-height: 1.1; overflow-wrap: anywhere; }
      .id-card-signatory-title { font-size: 4.3pt; line-height: 1.1; overflow-wrap: anywhere; }
      .id-card-stamp { position: absolute; z-index: 1; right: -.02in; top: -.13in; width: .56in; height: .56in; object-fit: contain; opacity: .78; transform: rotate(-12deg); pointer-events: none; }
      .id-card-chip { position: absolute; right: .16in; bottom: .14in; font-size: 6pt; letter-spacing: .08em; opacity: .8; }
      @media screen { body { background: #e2e8f0; } .id-card-sheet { width: auto; height: auto; margin: 0 auto; flex-wrap: wrap; } }
    </style></head><body>${source.innerHTML}</body></html>`)
    printWindow.document.close()
    printWindow.focus()
    window.setTimeout(() => printWindow.print(), 250)
  }

  return (
    <>
      <Card className="p-5">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <h2 className="text-sm font-semibold text-ink">Student photo & ID card</h2>
            <p className="mt-0.5 text-sm text-ink-2">The ID card QR identifies the student only. It never replaces verified pickup authorization.</p>
          </div>
          {student.enrollmentStatus === 'ACTIVE' && canManage && <>
            {cardStatus.data?.active && <Button type="button" variant="secondary" onClick={viewCardAgain} disabled={cardStatus.isPending || cardStatus.isError} loading={viewCard.isPending}>View / reprint current card</Button>}
            <Button type="button" onClick={issue} disabled={cardStatus.isPending || cardStatus.isError} loading={issueCard.isPending}>
              {cardStatus.data?.active ? `Replace card${cardStatus.data.cardVersion ? ` v${cardStatus.data.cardVersion}` : ''}` : 'Issue ID card'}
            </Button>
          </>}
        </div>
        <div className="mt-5 flex flex-wrap items-center gap-4">
          {photoUrl
            ? <img src={photoUrl} alt={`Photo of ${name}`} className="h-24 w-24 rounded-xl border border-line object-cover" />
            : <span aria-label={`No photo for ${name}`} className="flex h-24 w-24 items-center justify-center rounded-xl bg-brand-soft text-2xl font-semibold text-brand">{name.split(/\s+/).slice(0, 2).map((part) => part[0]).join('') || '?'}</span>}
          {canManage && <div className="flex flex-wrap gap-2">
            {canUploadPhoto && <>
              <input ref={fileInput} type="file" accept="image/jpeg,image/png,image/webp" className="sr-only" aria-label="Choose student photo" onChange={(event) => void upload(event.target.files?.[0])} />
              <Button type="button" variant="secondary" onClick={() => fileInput.current?.click()} loading={uploadPhoto.isPending}>Upload photo</Button>
            </>}
            {student.profilePhotoUrl && <Button type="button" variant="secondary" onClick={() => void remove()} loading={removePhoto.isPending}>Remove photo</Button>}
            {cardStatus.data?.active && <Button type="button" variant="secondary" onClick={() => void revoke()} loading={revokeCard.isPending}>Revoke card</Button>}
          </div>}
        </div>
        {!canManage && <p className="mt-3 text-xs text-ink-3">You can view the student photo. Ask a staff member with student update and asset upload permissions to manage the photo or issue a card.</p>}
        {cardStatus.isError && <p role="alert" className="mt-3 text-sm text-danger">Could not check the active card. Refresh before issuing or replacing one.</p>}
        {cardStatus.data?.active && <p className="mt-3 text-xs text-ink-3">Active card version {cardStatus.data.cardVersion ?? '—'}. Issuing a replacement immediately revokes the previous QR credential.</p>}
      </Card>

      <Modal open={printOpen} onOpenChange={setPrintOpen} size="lg" title="Student ID card" description="The front and back are shown together and print side-by-side on one letter-size page. The QR contains a revocable, non-personal credential.">
        {issuedCard && <>
          <div ref={printContent} className="id-card-sheet flex flex-wrap items-center justify-center gap-4">
              <style>{`
                .id-card-face { width: min(100%, 324px); aspect-ratio: 27 / 17; height: auto; overflow: hidden; border: 1px solid #cbd5e1; border-radius: .13in; position: relative; }
                .id-card-front { padding: .16in; display: grid; grid-template-rows: .48in minmax(0, 1fr); gap: .07in; color: white; }
                .id-card-front-header { display: flex; min-width: 0; align-items: center; gap: .08in; border-bottom: 1px solid rgba(255,255,255,.35); padding-bottom: .05in; }
                .id-card-logo { width: .44in; height: .44in; object-fit: contain; flex: none; border-radius: .06in; background: white; padding: .025in; }
                .id-card-school { min-width: 0; font-size: 8pt; font-weight: 700; line-height: 1.1; }
                .id-card-front-body { min-height: 0; display: grid; grid-template-columns: minmax(0,1fr) 1.02in; align-items: center; gap: .12in; }
                .id-card-photo { width: 1.02in; height: 1.3in; object-fit: cover; object-position: center; border-radius: .06in; background: white; }
                .id-card-name { font-size: 10pt; font-weight: 700; line-height: 1.1; margin: 0 0 .1in; overflow-wrap: anywhere; }
                .id-card-meta { font-size: 6.5pt; line-height: 1.2; margin: .055in 0; overflow-wrap: anywhere; }
                .id-card-back { padding: .14in; display: grid; grid-template-columns: 1.18in minmax(0, 1fr); align-items: center; gap: .12in; }
                .id-card-qr { width: 1.18in; height: 1.18in; }
                .id-card-qr svg { display: block; width: 100%; height: 100%; }
                .id-card-back-content { min-width: 0; height: 100%; display: grid; grid-template-rows: minmax(0, 1fr) auto; position: relative; }
                .id-card-instructions { min-width: 0; padding-right: .32in; font-size: 5.2pt; line-height: 1.12; overflow-wrap: anywhere; word-break: break-word; }
                .id-card-instructions p { margin: .025in 0; overflow-wrap: anywhere; word-break: break-word; }
                .id-card-signatories { min-width: 0; display: grid; grid-template-columns: minmax(0,1fr) minmax(0,1fr); align-items: end; gap: .06in; }
                .id-card-signatory { min-width: 0; overflow: visible; }
                .id-card-signature { display: flex; height: .28in; align-items: center; justify-content: center; overflow: visible; position: relative; border-bottom: .5px solid #94a3b8; }
                .id-card-signature img { max-width: 100%; max-height: .26in; object-fit: contain; }
                .id-card-signature-default { font-family: 'Dancing Script', cursive; font-size: 10pt; font-style: italic; line-height: 1; }
                .id-card-signatory-name { margin-top: .025in; font-size: 4.8pt; font-weight: 600; line-height: 1.1; overflow-wrap: anywhere; }
                .id-card-signatory-title { font-size: 4.3pt; line-height: 1.1; overflow-wrap: anywhere; }
                .id-card-stamp { position: absolute; z-index: 1; right: -.02in; top: -.13in; width: .56in; height: .56in; object-fit: contain; opacity: .78; transform: rotate(-12deg); pointer-events: none; }
                @media (max-width: 700px) { .id-card-sheet { gap: .12in; } }
              `}</style>
              <div className="id-card-face id-card-front relative aspect-[27/17] w-full max-w-[324px] flex-[0_1_324px] overflow-hidden rounded-xl p-4 text-white shadow-sm" style={{ backgroundColor: issuedCard.config.primaryColor }}>
                <div className="id-card-front-header">
                  {issuedCard.schoolLogoAssetId && signatoryImageUrls[issuedCard.schoolLogoAssetId] && <img className="id-card-logo" src={signatoryImageUrls[issuedCard.schoolLogoAssetId]} alt="" />}
                  <p className="id-card-school">{issuedCard.schoolName}</p>
                </div>
                <div className="id-card-front-body">
                  <div className="min-w-0">
                    <p className="id-card-name">{issuedCard.studentName}</p>
                    <p className="id-card-meta">Admission no. <strong>{issuedCard.admissionNumber}</strong></p>
                    {issuedCard.config.showClass && issuedCard.classSectionName && <p className="id-card-meta">Class: {issuedCard.classSectionName}</p>}
                    {issuedCard.config.showBranch && issuedCard.branchName && <p className="id-card-meta">Campus: {issuedCard.branchName}</p>}
                    <p className="id-card-meta">Student identity card · v{issuedCard.cardVersion}</p>
                  </div>
                  {photoUrl
                    ? <img src={photoUrl} alt={`Photo of ${issuedCard.studentName}`} className="id-card-photo" />
                    : <div className="id-card-photo flex items-center justify-center text-xl font-bold text-slate-500">{issuedCard.studentName.split(/\s+/).slice(0, 2).map((part) => part[0]).join('')}</div>}
                </div>
              </div>
              <div className="id-card-face id-card-back grid aspect-[27/17] w-full max-w-[324px] flex-[0_1_324px] grid-cols-[1.18in_minmax(0,1fr)] items-center gap-2 overflow-hidden rounded-xl border border-line bg-white p-3 shadow-sm">
                <div className="id-card-qr h-[1.18in] w-[1.18in] rounded-lg p-1" style={{ backgroundColor: issuedCard.config.accentColor }}>
                  <QRCodeSVG value={`SCHOOL-OS-ID:${issuedCard.token}`} size={150} level="M" aria-label={`Student ID QR code for ${issuedCard.studentName}`} />
                </div>
                <div className="id-card-back-content">
                  <div className="id-card-instructions">
                    <p className="font-bold">{issuedCard.schoolName}</p>
                    <p>{issuedCard.config.returnInstructions}</p>
                    {issuedCard.schoolAddress && <p>{issuedCard.schoolAddress}</p>}
                    {issuedCard.schoolPhone && <p>Tel: {issuedCard.schoolPhone}</p>}
                    {issuedCard.schoolEmail && <p>{issuedCard.schoolEmail}</p>}
                  </div>
                  <div className="id-card-signatories">
                    {signatories.map((signatory, index) => <div className="id-card-signatory" key={signatory.title}>
                      <div className="id-card-signature">
                        {signatory.assetId && signatoryImageUrls[signatory.assetId]
                          ? <img src={signatoryImageUrls[signatory.assetId]} alt={`${signatory.title} signature`} />
                          : signatory.name && <span className="id-card-signature-default">{signatory.name}</span>}
                        {index === 1 && issuedCard.schoolStampAssetId && signatoryImageUrls[issuedCard.schoolStampAssetId]
                          && <img className="id-card-stamp" src={signatoryImageUrls[issuedCard.schoolStampAssetId]} alt="School stamp" />}
                      </div>
                      <p className="id-card-signatory-name">{signatory.name || 'Not assigned'}</p>
                      <p className="id-card-signatory-title">{signatory.title}</p>
                    </div>)}
                  </div>
                </div>
              </div>
          </div>
          <div className="mt-4 flex justify-end"><Button onClick={print}>Print front and back</Button></div>
        </>}
      </Modal>

      <ConfirmDialog open={removeConfirm} onOpenChange={setRemoveConfirm} title="Remove profile photo?" description={`This will remove ${name}’s profile photo.`} confirmLabel="Remove photo" danger onConfirm={confirmRemove} />
      <ConfirmDialog open={replaceConfirm} onOpenChange={setReplaceConfirm} title="Replace active ID card?" description="The old printed card will stop working at the Gate." confirmLabel="Replace card" onConfirm={confirmReplace} />
      <ConfirmDialog open={revokeConfirm} onOpenChange={setRevokeConfirm} title="Revoke ID card?" description="Its QR code will no longer identify the student at the Gate." confirmLabel="Revoke card" danger onConfirm={confirmRevoke} />
    </>
  )
}
