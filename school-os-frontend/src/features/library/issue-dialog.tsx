import { useEffect, useMemo, useRef, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Card, Field, Input } from '@/components/ui/primitives'
import { Segmented } from '@/components/ui/controls'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useRefresh, useRun } from '@/features/shared/actions'
import { StudentPicker } from '@/features/shared/student-picker'
import { PersonPicker } from '@/features/communication/person-picker'
import { getBooksQueryKey, getBookQueryKey, getLoansQueryKey, getReportLibraryQueryKey, useIssue } from '@/lib/api/generated/endpoints/library-controller/library-controller'
import type { BookResponse } from '@/lib/api/generated/model'
import { normalizeLibraryStudentIdentifier, todayISO } from './library-model'
import { apiRequest } from '@/lib/api/mutator'
import { HidScanInput } from '@/lib/scanning/hid-scan-input'
import { ScanCoordinator, type ScanInputSource } from '@/lib/scanning/scan-coordinator'

type Kind = 'STUDENT' | 'USER'
type BarcodeDetection = { rawValue: string }
type BrowserBarcodeDetector = { detect: (source: HTMLVideoElement) => Promise<BarcodeDetection[]> }
type BrowserBarcodeDetectorConstructor = new (options: { formats: string[] }) => BrowserBarcodeDetector
type LibraryStudentScanResponse = { studentProfileId: string; firstName: string; lastName: string; admissionNumber: string }

/** Lend one copy to a student or a member of staff. */
export function IssueDialog({ open, onOpenChange, book }: { open: boolean; onOpenChange: (o: boolean) => void; book: BookResponse | null }) {
  const { has } = usePermissions()
  const issue = useIssue(), run = useRun(), refresh = useRefresh()
  const kinds = [...(has('STUDENT_VIEW') ? [{ value: 'STUDENT' as Kind, label: 'Student' }] : []), ...(has('USER_VIEW') ? [{ value: 'USER' as Kind, label: 'Staff member' }] : [])]
  const [kind, setKind] = useState<Kind>('STUDENT'), [borrowerId, setBorrowerId] = useState(''), [due, setDue] = useState(''), [touched, setTouched] = useState(false), [busy, setBusy] = useState(false)
  const scanCoordinator = useMemo(() => new ScanCoordinator({ suffix: 'enter' }), [])
  const cameraVideo = useRef<HTMLVideoElement>(null)
  const cameraStream = useRef<MediaStream | null>(null)
  const [cameraActive, setCameraActive] = useState(false)
  const [cameraMessage, setCameraMessage] = useState('')
  const [scanError, setScanError] = useState('')
  const [scannedName, setScannedName] = useState('')
  useEffect(() => { if (open) { setKind(kinds[0]?.value ?? 'STUDENT'); setBorrowerId(''); setDue(''); setTouched(false); setScanError(''); setScannedName(''); setCameraActive(false); scanCoordinator.reset() } else { setCameraActive(false); cameraStream.current?.getTracks().forEach((track) => track.stop()); cameraStream.current = null } }, [open]) // eslint-disable-line react-hooks/exhaustive-deps
  const today = todayISO()
  const dueError = due && due < today ? 'Pick today or a later date' : undefined
  const borrowerError = touched && !borrowerId ? 'Choose who is borrowing the book' : undefined

  const resolveScan = async (payload: string, signal?: AbortSignal): Promise<boolean> => {
    if (kind !== 'STUDENT') {
      setScanError('Student ID scans are available only while issuing to a student.')
      return false
    }
    setScanError('')
    try {
      const student = await apiRequest<LibraryStudentScanResponse>({
        url: '/library/student-scan',
        method: 'POST',
        data: { identifier: normalizeLibraryStudentIdentifier(payload) },
        signal,
      })
      setBorrowerId(student.studentProfileId)
      setScannedName([student.firstName, student.lastName].filter(Boolean).join(' ') || student.admissionNumber)
      return true
    } catch {
      setScanError('The student identifier could not be resolved. Check the card or barcode and retry.')
      return false
    }
  }

  const submitScanPayload = async (payload: string, source: ScanInputSource) => {
    const event = scanCoordinator.offerPayload(payload, source, Date.now())
    if (event.kind !== 'accepted') {
      if (event.kind === 'duplicate') setScanError('Duplicate scan ignored.')
      else if (event.kind === 'backpressure') setScanError('Wait for the current scan to finish, then retry.')
      else setScanError('The scan was incomplete or malformed. Resume scanning and try again.')
      return
    }
    try {
      if (await resolveScan(event.result.payload)) scanCoordinator.complete(event.submissionId, Date.now())
      else scanCoordinator.fail(event.submissionId)
    } catch {
      scanCoordinator.fail(event.submissionId)
    }
  }

  const startCamera = async () => {
    setCameraMessage('')
    setCameraActive(false)
    const Detector = (window as Window & { BarcodeDetector?: BrowserBarcodeDetectorConstructor }).BarcodeDetector
    if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia || !Detector) {
      setCameraMessage('Camera scanning is not supported here. Use the HID scanner or select the student manually.')
      return
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false })
      cameraStream.current = stream
      if (!cameraVideo.current) throw new Error('Camera preview unavailable')
      cameraVideo.current.srcObject = stream
      await cameraVideo.current.play()
      setCameraActive(true)
    } catch {
      cameraStream.current?.getTracks().forEach((track) => track.stop())
      cameraStream.current = null
      setCameraMessage('Could not start the camera. Check permission or use the HID scanner.')
    }
  }

  useEffect(() => {
    if (!cameraActive || !cameraVideo.current) return
    const Detector = (window as Window & { BarcodeDetector?: BrowserBarcodeDetectorConstructor }).BarcodeDetector
    if (!Detector) return
    const video = cameraVideo.current
    const detector = new Detector({ formats: ['qr_code', 'code_128', 'ean_13'] })
    let stopped = false
    let detecting = false
    let frame = 0
    const scan = async () => {
      if (stopped) return
      if (!detecting && video.readyState >= HTMLMediaElement.HAVE_CURRENT_DATA) {
        detecting = true
        try {
          const value = (await detector.detect(video))[0]?.rawValue
          if (value) {
            setCameraActive(false)
            await submitScanPayload(value, 'camera')
            return
          }
        } catch {
          setCameraMessage('Camera scanning failed. Retry or use the HID scanner.')
          setCameraActive(false)
          return
        } finally {
          detecting = false
        }
      }
      frame = requestAnimationFrame(() => { void scan() })
    }
    void scan()
    return () => {
      stopped = true
      cancelAnimationFrame(frame)
      cameraStream.current?.getTracks().forEach((track) => track.stop())
      cameraStream.current = null
      if (video.srcObject) video.srcObject = null
    }
  }, [cameraActive])

  useEffect(() => () => {
    scanCoordinator.dispose()
    cameraStream.current?.getTracks().forEach((track) => track.stop())
  }, [scanCoordinator])

  const submit = async () => {
    setTouched(true)
    if (!book?.id || !borrowerId || dueError) return
    setBusy(true)
    const ok = await run(async () => {
      await issue.mutateAsync({ id: book.id!, data: { borrowerId, borrowerType: kind, dueDate: due || undefined } })
      await refresh(getBooksQueryKey(), getBookQueryKey(book.id!), getLoansQueryKey(), getReportLibraryQueryKey())
    }, `"${book.title}" lent out.`)
    setBusy(false)
    if (ok) onOpenChange(false)
  }

  return (
    <Modal open={open} onOpenChange={(o) => !busy && onOpenChange(o)} size="md" title="Lend this book" description={book ? `${book.title} · ${book.availableCopies ?? 0} of ${book.totalCopies ?? 0} copies in` : undefined}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)} disabled={busy}>Cancel</Button><Button onClick={submit} loading={busy} disabled={kinds.length === 0}>Lend book</Button></>}>
      {kinds.length === 0 ? (
        <p className="text-sm text-ink-2">To choose who borrows a book you need permission to view students or staff. Ask a school administrator.</p>
      ) : (
        <div className="space-y-4">
          {kinds.length > 1 && <Segmented label="Borrower type" value={kind} onChange={(k) => { setKind(k); setBorrowerId('') }} options={kinds} />}
          {kind === 'STUDENT' && has('STUDENT_VIEW') && has('BOOK_ISSUE') && (
            <Card className="space-y-3 p-4">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <h3 className="text-sm font-semibold text-ink">Identify student by ID scan</h3>
                  <p className="mt-1 text-xs text-ink-3">Camera/HID input only selects the borrower. It never lends the book.</p>
                </div>
                <Button type="button" variant="secondary" onClick={() => cameraActive ? setCameraActive(false) : void startCamera()}>
                  {cameraActive ? 'Stop camera' : 'Scan with camera'}
                </Button>
              </div>
              {cameraActive && <video ref={cameraVideo} autoPlay muted playsInline aria-label="Library student ID camera preview" className="max-h-72 w-full rounded-lg bg-black object-contain" />}
              {cameraMessage && <p role="status" className="text-xs text-ink-2">{cameraMessage}</p>}
              <HidScanInput
                id="library-student-hid-scan"
                label="Library student ID scanner"
                coordinator={scanCoordinator}
                enabled={open && !busy && !cameraActive}
                onScan={async (result, signal) => {
                  if (!await resolveScan(result.payload, signal)) throw new Error('Student identifier could not be resolved')
                }}
                onError={() => setScanError('The student identifier could not be processed. Resume scanning and retry.')}
              />
              {scannedName && <p className="text-sm text-ink-2">Scanned student: <span className="font-medium text-ink">{scannedName}</span></p>}
              {scanError && <p role="alert" className="text-sm text-danger">{scanError}</p>}
            </Card>
          )}
          <Field id="loan-borrower" label={kind === 'STUDENT' ? 'Student' : 'Staff member'} required error={borrowerError}>
            {(a) => kind === 'STUDENT'
              ? <StudentPicker id={a.id} value={borrowerId} onChange={(id) => setBorrowerId(id)} invalid={!!borrowerError} />
              : <PersonPicker id={a.id} value={borrowerId} onChange={(id) => setBorrowerId(id)} invalid={!!borrowerError} />}
          </Field>
          <Field id="loan-due" label="Due date (optional)" error={dueError}>{(a) => <Input {...a} type="date" min={today} value={due} onChange={(e) => setDue(e.target.value)} />}</Field>
        </div>
      )}
    </Modal>
  )
}
