import { useEffect, useRef, useState } from 'react'
import { useDebounced } from '@/hooks/use-debounced'
import { useSectionOptions } from '@/features/academics/options'
import { useListGateCampus, useGetGateDashboard, useGetGateActivity, useGetLateArrivals, useGetGateSettings, useUpdateGateSettings, useRecordGateArrival, useRecordGateDeparture, useVerifyPickupCredential, useReleasePickup, useExceptionalReleasePickup, useGetGateCampusPhoto, getGateActivity, getGatePickupReport, useGetGatePickupReport, useGetGateReconciliation } from '@/lib/api/gate'
import type { GateActivityResponse, GateCampusEntryResponse, GateEventResponse, GateSettingsResponse, GateSettingsUpdateRequest, PickupCredentialResponse, PickupReleaseReportRow, GateReconciliationItem } from '@/lib/api/gate'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Select, Switch, Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useBranches } from '@/app/workspace'
import { useLocale } from '@/features/settings/brand-context'
import { fullName } from '@/lib/format'
import { normalizeError } from '@/lib/api/errors'
import { useScanStudentIdCard, type StudentIdCardScan } from '@/lib/api/student-id-cards'
import { StudentPicker } from '@/features/shared/student-picker'

type BarcodeDetection = { rawValue: string }
type BrowserBarcodeDetector = { detect: (source: HTMLVideoElement) => Promise<BarcodeDetection[]> }
type BrowserBarcodeDetectorConstructor = new (options: { formats: string[] }) => BrowserBarcodeDetector

type CameraMode = 'arrival' | 'pickup'
function dateBoundary(value: string, exclusiveEnd = false) {
  const date = new Date(`${value}T00:00:00`)
  if (exclusiveEnd) date.setDate(date.getDate() + 1)
  return date.toISOString()
}

type GateTab = 'dashboard' | 'campus' | 'late' | 'early' | 'activity' | 'reports' | 'scanner' | 'settings'

export function GatePage() {
  const { has } = usePermissions()
  const { date: fmt } = useLocale()
  const { active } = useBranches()
  const branchId = active?.id ?? ''
  const [tab, setTab] = useState<GateTab>('dashboard')
  const [arrivalStudentId, setArrivalStudentId] = useState('')
  const [arrivalStudentName, setArrivalStudentName] = useState('')
  const [scanTokenError, setScanTokenError] = useState('')
  const [cardScanResult, setCardScanResult] = useState<StudentIdCardScan | null>(null)
  const [campusSearch, setCampusSearch] = useState('')
  const [campusClassSectionId, setCampusClassSectionId] = useState('')
  const [campusDate, setCampusDate] = useState('')
  const [campusPage, setCampusPage] = useState(0)
  const [activityPage, setActivityPage] = useState(0)
  const [pickupReportPage, setPickupReportPage] = useState(0)
  const [reconciliationPage, setReconciliationPage] = useState(0)
  const [pickupReportSearch, setPickupReportSearch] = useState('')
  const [reconciliationSearch, setReconciliationSearch] = useState('')
  const [pickupReportFrom, setPickupReportFrom] = useState('')
  const [pickupReportTo, setPickupReportTo] = useState('')
  const [pickupReportStatus, setPickupReportStatus] = useState('')
  const [reconciliationDate, setReconciliationDate] = useState('')
  const [reportExporting, setReportExporting] = useState(false)
  const [reportExportError, setReportExportError] = useState('')
  const [activitySearch, setActivitySearch] = useState('')
  const [activityClassSectionId, setActivityClassSectionId] = useState('')
  const [activityEventType, setActivityEventType] = useState('')
  const [activityMethod, setActivityMethod] = useState('')
  const [activityFrom, setActivityFrom] = useState('')
  const [activityTo, setActivityTo] = useState('')
  const [exporting, setExporting] = useState(false)
  const [exportError, setExportError] = useState('')
  const activitySearchDebounced = useDebounced(activitySearch)
  const campusSearchDebounced = useDebounced(campusSearch)
  const pickupReportSearchDebounced = useDebounced(pickupReportSearch)
  const reconciliationSearchDebounced = useDebounced(reconciliationSearch)
  const canViewClassSections = has('CLASS_VIEW')
  const sections = useSectionOptions(canViewClassSections)
  const [scanToken, setScanToken] = useState('')
  const [credentialId, setCredentialId] = useState('')
  const [credentialSecret, setCredentialSecret] = useState('')
  const [pickupQrPayload, setPickupQrPayload] = useState('')
  const [pickupQrError, setPickupQrError] = useState('')
  const [cameraActive, setCameraActive] = useState(false)
  const [cameraMode, setCameraMode] = useState<CameraMode>('pickup')
  const [cameraMessage, setCameraMessage] = useState('')
  const cameraVideo = useRef<HTMLVideoElement>(null)
  const cameraStream = useRef<MediaStream | null>(null)
  const [verifiedPhotoUrl, setVerifiedPhotoUrl] = useState('')
  const [collectorName, setCollectorName] = useState('')
  const [collectorVerificationMethod, setCollectorVerificationMethod] = useState('VISUAL_ID_CHECK')
  const [exceptionAuthorizationId, setExceptionAuthorizationId] = useState('')
  const [exceptionCollectorId, setExceptionCollectorId] = useState('')
  const [exceptionCollectorName, setExceptionCollectorName] = useState('')
  const [exceptionReason, setExceptionReason] = useState('')
  const [verifiedCredential, setVerifiedCredential] = useState<PickupCredentialResponse | null>(null)
  const [departureConfirmStudent, setDepartureConfirmStudent] = useState<{ id: string; name: string } | null>(null)
  const [releaseConfirm, setReleaseConfirm] = useState(false)
  const [exceptionalConfirm, setExceptionalConfirm] = useState(false)
  const scanStudentCard = useScanStudentIdCard()
  const recordArrival = useRecordGateArrival()
  const recordDeparture = useRecordGateDeparture()
  const verifyPickup = useVerifyPickupCredential()
  const releasePickup = useReleasePickup()
  const exceptionalRelease = useExceptionalReleasePickup()
  const verifiedPhoto = useGetGateCampusPhoto(verifiedCredential?.studentProfileId ?? '',
    verifiedCredential?.status === 'VALID' && has('GATE_CAMPUS_VIEW'))

  const dashboard = useGetGateDashboard(undefined, undefined, has('GATE_DASHBOARD_VIEW'))
  const campus = useListGateCampus({
    page: campusPage, size: 20, search: campusSearchDebounced.trim() || undefined,
    classSectionId: campusClassSectionId || undefined, date: campusDate || undefined,
  }, has('GATE_CAMPUS_VIEW'))
  const campusPreview = useListGateCampus({ page: 0, size: 5 }, has('GATE_CAMPUS_VIEW'))
  const lateArrivals = useGetLateArrivals(undefined, undefined, has('GATE_HISTORY_VIEW'))
  const activityParams = {
    page: activityPage, size: 20, search: activitySearchDebounced.trim() || undefined,
    classSectionId: activityClassSectionId || undefined, eventType: activityEventType || undefined,
    method: activityMethod || undefined, from: activityFrom ? dateBoundary(activityFrom) : undefined,
    to: activityTo ? dateBoundary(activityTo, true) : undefined,
  }
  const activity = useGetGateActivity(activityParams, has('GATE_HISTORY_VIEW'))
  const pickupReportParams = {
    page: pickupReportPage, size: 20, fromDate: pickupReportFrom || undefined, toDate: pickupReportTo || undefined,
    status: (pickupReportStatus || undefined) as 'COMPLETED' | 'EXCEPTIONAL' | undefined,
    classSectionId: activityClassSectionId || undefined, search: pickupReportSearchDebounced.trim() || undefined,
  }
  const pickupReport = useGetGatePickupReport(pickupReportParams, has('GATE_REPORT_VIEW'))
  const reconciliationParams = {
    page: reconciliationPage, size: 20, date: reconciliationDate || undefined,
    search: reconciliationSearchDebounced.trim() || undefined, classSectionId: activityClassSectionId || undefined,
  }
  const reconciliation = useGetGateReconciliation(reconciliationParams, has('GATE_REPORT_VIEW'))
  const earlyDepartures = useGetGateActivity({ ...activityParams, eventType: 'DEPARTURE', classification: 'EARLY_DEPARTURE' }, has('GATE_HISTORY_VIEW'))
  const settingsQuery = useGetGateSettings(branchId, !!branchId)
  const updateSettings = useUpdateGateSettings(branchId)
  const settings = settingsQuery.data

  const [form, setForm] = useState<GateSettingsUpdateRequest>({})
  const set = <K extends keyof GateSettingsUpdateRequest>(key: K, value: GateSettingsUpdateRequest[K]) => {
    updateSettings.reset()
    setForm((f) => ({ ...f, ...({ [key]: value } as GateSettingsUpdateRequest) }))
  }

  useEffect(() => {
    if (!settings) return
    setForm({
      arrivalStartTime: settings.arrivalStartTime ? settings.arrivalStartTime.slice(0, 5) : undefined,
      expectedArrivalTime: settings.expectedArrivalTime ? settings.expectedArrivalTime.slice(0, 5) : undefined,
      gracePeriodMinutes: settings.gracePeriodMinutes ?? undefined,
      dismissalTime: settings.dismissalTime ? settings.dismissalTime.slice(0, 5) : undefined,
      earlyDepartureMinutes: settings.earlyDepartureMinutes ?? undefined,
      pickupVerificationRequired: settings.pickupVerificationRequired ?? undefined,
      pickupCredentialTtlMinutes: settings.pickupCredentialTtlMinutes ?? undefined,
      collectorVerificationRequired: settings.collectorVerificationRequired ?? undefined,
      parentNotificationsEnabled: settings.parentNotificationsEnabled ?? undefined,
      exceptionalReleasePolicy: settings.exceptionalReleasePolicy ?? undefined,
      schoolDayStartTime: settings.schoolDayStartTime ? settings.schoolDayStartTime.slice(0, 5) : undefined,
      schoolDayEndTime: settings.schoolDayEndTime ? settings.schoolDayEndTime.slice(0, 5) : undefined,
      isActive: settings.isActive ?? undefined,
    })
  }, [settings])

  useEffect(() => {
    if (!verifiedPhoto.data) {
      setVerifiedPhotoUrl('')
      return
    }
    const url = URL.createObjectURL(verifiedPhoto.data)
    setVerifiedPhotoUrl(url)
    return () => URL.revokeObjectURL(url)
  }, [verifiedPhoto.data])

  const campusRows = campus.data ?? []
  const campusPreviewRows = campusPreview.data ?? []
  const earlyRows = earlyDepartures.data?.content ?? []
  const lateRows = lateArrivals.data ?? []
  const activityRows = activity.data?.content ?? []
  const pickupReportRows = pickupReport.data?.content ?? []
  const reconciliationRows = reconciliation.data?.content ?? []

  useEffect(() => setCampusPage(0), [campusSearchDebounced, campusClassSectionId, campusDate])
  useEffect(() => setActivityPage(0), [activitySearchDebounced, activityClassSectionId, activityEventType, activityMethod, activityFrom, activityTo])
  useEffect(() => setPickupReportPage(0), [pickupReportSearchDebounced, activityClassSectionId, pickupReportFrom, pickupReportTo, pickupReportStatus])
  useEffect(() => setReconciliationPage(0), [reconciliationSearchDebounced, activityClassSectionId, reconciliationDate])

  const stats = [
    { label: 'Eligible students', value: dashboard.data?.eligibleStudents ?? 0 },
    { label: 'Arrived', value: dashboard.data?.arrived ?? 0 },
    { label: 'Not yet arrived', value: dashboard.data?.notYetArrived ?? 0 },
    { label: 'On campus', value: dashboard.data?.currentlyOnCampus ?? 0 },
    { label: 'Late arrivals', value: dashboard.data?.lateArrivals ?? 0 },
    { label: 'Departed', value: dashboard.data?.departed ?? 0 },
    { label: 'Early departures', value: dashboard.data?.earlyDepartures ?? 0 },
    { label: 'Pickup activity', value: dashboard.data?.pickupActivity ?? 0 },
    { label: 'Exceptional releases', value: dashboard.data?.exceptionalReleases ?? 0 },
  ]

  const campusColumns: Column<GateCampusEntryResponse>[] = [
    { header: 'Student', primary: true, cell: (r) => (<div className="flex items-center gap-3"><CampusStudentPhoto studentId={r.studentProfileId ?? ''} name={fullName({ firstName: r.firstName ?? undefined, lastName: r.lastName ?? undefined })} /><div><p className="font-medium text-ink">{fullName({ firstName: r.firstName ?? undefined, lastName: r.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{r.admissionNumber}</p></div></div>) },
    { header: 'Class', cell: (r) => r.classSectionName ?? '—' },
    { header: 'Arrived', cell: (r) => (r.eventTime ? fmt(r.eventTime) : '—') },
    { header: 'Classification', cell: (r) => (r.classification ? <Badge tone={r.classification === 'LATE' ? 'warn' : r.classification === 'EARLY_DEPARTURE' ? 'danger' : 'ok'}>{r.classification}</Badge> : '—') },
    { header: 'Presence', cell: (r) => (r.presenceStatus ? <Badge tone="ok">{r.presenceStatus}</Badge> : '—') },
  ]

  const lateColumns: Column<GateEventResponse>[] = [
    { header: 'Student', primary: true, cell: (r) => (<div><p className="font-medium text-ink">{fullName({ firstName: r.firstName ?? undefined, lastName: r.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{r.admissionNumber}</p></div>) },
    { header: 'Event', cell: (r) => r.eventType ?? '—' },
    { header: 'Time', cell: (r) => (r.eventTime ? fmt(r.eventTime) : '—') },
    { header: 'Classification', cell: (r) => (r.classification ? <Badge tone={r.classification === 'LATE' ? 'warn' : 'danger'}>{r.classification}</Badge> : '—') },
  ]

  const pickupReportColumns: Column<PickupReleaseReportRow>[] = [
    { header: 'Student', primary: true, cell: (r) => (<div><p className="font-medium text-ink">{fullName({ firstName: r.firstName ?? undefined, lastName: r.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{r.admissionNumber}</p></div>) },
    { header: 'Class', cell: (r) => r.classSectionName ?? '—' },
    { header: 'Released to', cell: (r) => (<div><p className="text-ink">{r.collectorName}</p><p className="text-xs text-ink-3">{r.collectorRelationship ?? '—'}</p></div>) },
    { header: 'Type', cell: (r) => r.releaseType === 'EXCEPTIONAL_RELEASE' ? <Badge tone="warn">Exceptional</Badge> : <Badge tone="ok">Verified pickup</Badge> },
    { header: 'Verification', cell: (r) => r.collectorVerificationMethod },
    { header: 'Time', cell: (r) => fmt(r.releaseTime) },
  ]

  const reconciliationColumns: Column<GateReconciliationItem>[] = [
    { header: 'Student', primary: true, cell: (r) => (<div><p className="font-medium text-ink">{fullName({ firstName: r.firstName ?? undefined, lastName: r.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{r.admissionNumber}</p></div>) },
    { header: 'Class', cell: (r) => r.classSectionName ?? '—' },
    { header: 'Last recorded arrival', cell: (r) => fmt(r.lastArrivalAt) },
    { header: 'Review status', cell: () => <Badge tone="warn">No later movement</Badge> },
  ]

  const activityColumns: Column<GateActivityResponse>[] = [
    { header: 'Student', primary: true, cell: (r) => (<div><p className="font-medium text-ink">{fullName({ firstName: r.firstName ?? undefined, lastName: r.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{r.admissionNumber}</p></div>) },
    { header: 'Event', cell: (r) => r.eventType ?? '—' },
    { header: 'Class', cell: (r) => r.classSectionName ?? '—' },
    { header: 'Time', cell: (r) => (r.eventTime ? fmt(r.eventTime) : '—') },
    { header: 'Classification', cell: (r) => r.classification ?? '—' },
  ]

  const buildPayload = (): GateSettingsUpdateRequest => {
    const payload: GateSettingsUpdateRequest = {}
    if (form.arrivalStartTime) payload.arrivalStartTime = `${form.arrivalStartTime}:00`
    if (form.expectedArrivalTime) payload.expectedArrivalTime = `${form.expectedArrivalTime}:00`
    if (form.gracePeriodMinutes != null) payload.gracePeriodMinutes = form.gracePeriodMinutes
    if (form.dismissalTime) payload.dismissalTime = `${form.dismissalTime}:00`
    if (form.earlyDepartureMinutes != null) payload.earlyDepartureMinutes = form.earlyDepartureMinutes
    if (form.pickupVerificationRequired != null) payload.pickupVerificationRequired = form.pickupVerificationRequired
    if (form.pickupCredentialTtlMinutes != null) payload.pickupCredentialTtlMinutes = form.pickupCredentialTtlMinutes
    if (form.collectorVerificationRequired != null) payload.collectorVerificationRequired = form.collectorVerificationRequired
    if (form.parentNotificationsEnabled != null) payload.parentNotificationsEnabled = form.parentNotificationsEnabled
    if (form.exceptionalReleasePolicy) payload.exceptionalReleasePolicy = form.exceptionalReleasePolicy
    if (form.schoolDayStartTime) payload.schoolDayStartTime = `${form.schoolDayStartTime}:00`
    if (form.schoolDayEndTime) payload.schoolDayEndTime = `${form.schoolDayEndTime}:00`
    if (form.isActive != null) payload.isActive = form.isActive
    return payload
  }

  const handleScan = (token: string) => {
    const value = token.trim()
    const cardMatch = /^SCHOOL-OS-ID:([A-Za-z0-9_-]{40,64})$/.exec(value)
    if (cardMatch) {
      setScanTokenError('')
      setCardScanResult(null)
      scanStudentCard.mutate(cardMatch[1], {
        onSuccess: (student) => {
          setCardScanResult(student)
          setArrivalStudentId(student.studentProfileId)
          setArrivalStudentName([student.firstName, student.lastName].filter(Boolean).join(' '))
          setScanToken('')
        },
        onError: (error) => setScanTokenError(normalizeError(error).message),
      })
      return
    }
    const match = /^GATE:([0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12})$/i.exec(value)
    if (!match) {
      setScanTokenError('Enter a SCHOOL-OS-ID card QR, a legacy GATE:<studentId> token, or select the student manually.')
      return
    }
    if (!has('GATE_ARRIVAL_RECORD')) {
      setScanTokenError('You do not have permission to record student arrivals.')
      return
    }
    setScanTokenError('')
    setCardScanResult(null)
    setArrivalStudentId(match[1])
    setArrivalStudentName('')
    recordArrival.mutate({ studentProfileId: match[1], method: 'QR' })
  }

  const loadPickupQrPayload = (payload: string) => {
    const [prefix, code, secret, ...extra] = payload.trim().split(':')
    if (prefix?.toUpperCase() !== 'PICKUP' || !code || !secret || extra.length > 0) {
      setPickupQrError('Use the pickup QR format PICKUP:<code>:<secret>.')
      return false
    }
    setCredentialId(code)
    setCredentialSecret(secret)
    setVerifiedCredential(null)
    setPickupQrError('')
    return true
  }

  const startCamera = async (mode: CameraMode) => {
    setCameraMessage('')
    cameraStream.current?.getTracks().forEach((track) => track.stop())
    cameraStream.current = null
    setCameraMode(mode)
    const Detector = (window as Window & { BarcodeDetector?: BrowserBarcodeDetectorConstructor }).BarcodeDetector
    if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia || !Detector) {
      setCameraMessage(mode === 'arrival' ? 'Camera scanning is not supported here. Enter the student ID QR manually below.' : 'Camera scanning is not supported here. Enter the pickup QR payload manually below.')
      return
    }
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: { ideal: 'environment' } }, audio: false })
      cameraStream.current = stream
      if (!cameraVideo.current) throw new Error('Camera preview is unavailable')
      cameraVideo.current.srcObject = stream
      await cameraVideo.current.play()
      setCameraActive(true)
    } catch {
      cameraStream.current?.getTracks().forEach((track) => track.stop())
      cameraStream.current = null
      setCameraMessage('Could not start the camera. Check browser permission or enter the pickup QR payload manually.')
    }
  }

  useEffect(() => {
    if (!cameraActive || !cameraVideo.current) return
    const Detector = (window as Window & { BarcodeDetector?: BrowserBarcodeDetectorConstructor }).BarcodeDetector
    if (!Detector) return
    const video = cameraVideo.current
    const detector = new Detector({ formats: ['qr_code'] })
    let stopped = false
    let detecting = false
    let frame = 0
    const scan = async () => {
      if (stopped) return
      if (!detecting && video.readyState >= HTMLMediaElement.HAVE_CURRENT_DATA) {
        detecting = true
        try {
          const result = await detector.detect(video)
          const value = result[0]?.rawValue
          if (value) {
            setCameraActive(false)
            if (cameraMode === 'arrival') {
              setScanToken(value)
              handleScan(value)
            } else {
              setPickupQrPayload(value)
              loadPickupQrPayload(value)
            }
            return
          }
        } catch {
          setCameraMessage('QR scanning failed. Enter the pickup QR payload manually below.')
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
      video.srcObject = null
    }
  }, [cameraActive, cameraMode])

  const handleDeparture = (studentId: string, studentName: string, method?: string) => {
    setDepartureConfirmStudent({ id: studentId, name: studentName })
  }

  const tabs: { value: GateTab; label: string }[] = [
    ...(has('GATE_DASHBOARD_VIEW') ? [{ value: 'dashboard' as GateTab, label: 'Dashboard' }] : []),
    ...(has('GATE_CAMPUS_VIEW') ? [{ value: 'campus' as GateTab, label: 'On campus' }] : []),
    ...(has('GATE_HISTORY_VIEW') ? [{ value: 'late' as GateTab, label: 'Late arrivals' }, { value: 'early' as GateTab, label: 'Early departures' }, { value: 'activity' as GateTab, label: 'Activity' }] : []),
    ...(has('GATE_REPORT_VIEW') ? [{ value: 'reports' as GateTab, label: 'Reports & reconciliation' }] : []),
    ...(has('GATE_ARRIVAL_RECORD') || has('GATE_DEPARTURE_RECORD') || has('PICKUP_VERIFY') ? [{ value: 'scanner' as GateTab, label: 'Scanner & pickup' }] : []),
    ...(has('GATE_SETTINGS_MANAGE') ? [{ value: 'settings' as GateTab, label: 'Settings' }] : []),
  ]
  const current = tabs.some((t) => t.value === tab) ? tab : (tabs[0]?.value ?? 'dashboard')

  return (
    <>
      <PageHeader title="Gate & student safety" description="Track arrivals and departures, watch who is on campus, and release verified pickups." />
      {has('GATE_DASHBOARD_VIEW') && (dashboard.isPending ? <Skeleton className="h-40 w-full" /> : dashboard.isError ? <ErrorState error={dashboard.error} onRetry={() => dashboard.refetch()} /> : (
        <div className="mb-5 grid gap-3 sm:grid-cols-3 lg:grid-cols-5">
          {stats.map((s) => (
            <Card key={s.label} className="p-4">
              <p className="text-xs text-ink-3">{s.label}</p>
              <p className="mt-1 text-xl font-semibold tabular-nums text-ink">{s.value}</p>
            </Card>
          ))}
        </div>
      ))}

      <Tabs label="Gate sections" value={current} onChange={setTab} tabs={tabs} />
      {recordArrival.isError && <p role="alert" className="mb-3 text-sm text-danger">Arrival could not be recorded. Check the student and try again.</p>}
      {recordArrival.isSuccess && <p role="status" className="mb-3 text-sm text-ink">Arrival recorded.</p>}
      {recordDeparture.isError && <p role="alert" className="mb-3 text-sm text-danger">Departure could not be recorded. The student remains marked on campus.</p>}
      {recordDeparture.isSuccess && <p role="status" className="mb-3 text-sm text-ink">Departure recorded.</p>}
      {updateSettings.isError && <p role="alert" className="mb-3 text-sm text-danger">Gate settings could not be saved. Review the values and try again.</p>}
      {updateSettings.isSuccess && <p role="status" className="mb-3 text-sm text-ink">Gate settings saved.</p>}
      {exceptionalRelease.isError && <p role="alert" className="mb-3 text-sm text-danger">Exceptional release failed. The student has not been marked as released.</p>}
      {exceptionalRelease.isSuccess && <p role="status" className="mb-3 text-sm text-ink">Exceptional release recorded.</p>}
      {current === 'dashboard' && has('GATE_DASHBOARD_VIEW') && (
        <Card className="divide-y divide-line">
          <div className="p-4">
            <h3 className="text-sm font-semibold text-ink">Currently on campus</h3>
            <div className="mt-4 flex flex-wrap items-end gap-3">
              <Field id="gate-arrival-student" label="Student">{(a) => <StudentPicker id={a.id} value={arrivalStudentId} onChange={(id, name) => { setArrivalStudentId(id); setArrivalStudentName(name); setScanTokenError('') }} />}</Field>
              <span className="flex-1" />
              {has('GATE_ARRIVAL_RECORD') && <Button loading={recordArrival.isPending} disabled={!arrivalStudentId} onClick={() => recordArrival.mutate({ studentProfileId: arrivalStudentId })}>Record arrival</Button>}
            </div>
            {campusPreview.isError ? <ErrorState error={campusPreview.error} onRetry={() => campusPreview.refetch()} /> : campusPreview.isPending ? <Skeleton className="mt-3 h-24 w-full" /> : campusPreviewRows.length === 0 ? <EmptyState title="Nobody on campus" description="No arrivals recorded for this branch yet." /> : (
              <div className="mt-3 divide-y divide-line">
                {campusPreviewRows.map((e) => (
                  <div key={e.studentProfileId} className="flex flex-wrap items-center gap-3 py-2">
                    <CampusStudentPhoto studentId={e.studentProfileId ?? ''} name={fullName({ firstName: e.firstName ?? undefined, lastName: e.lastName ?? undefined })} />
                    <div className="min-w-40 flex-1"><p className="text-sm font-medium text-ink">{fullName({ firstName: e.firstName ?? undefined, lastName: e.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{e.admissionNumber}{e.classSectionName ? ` · ${e.classSectionName}` : ''}</p></div>
                    <Badge tone="ok">INSIDE</Badge>
                    {has('GATE_DEPARTURE_RECORD') && <Button variant="secondary" loading={recordDeparture.isPending} disabled={!e.studentProfileId} onClick={() => e.studentProfileId && handleDeparture(
                      e.studentProfileId,
                      fullName({ firstName: e.firstName ?? undefined, lastName: e.lastName ?? undefined }),
                    )}>Depart</Button>}
                    <span className="text-xs text-ink-3">{e.eventTime ? fmt(e.eventTime) : ''}</span>
                  </div>
                ))}
              </div>
            )}
          </div>
        </Card>
      )}
      {current === 'campus' && (
        <div>
          <div className="mb-4 grid gap-3 sm:grid-cols-3">
            <Field id="gate-campus-search" label="Search students">{(a) => <Input {...a} placeholder="Name or admission number" value={campusSearch} onChange={(event) => setCampusSearch(event.target.value)} />}</Field>
            {canViewClassSections && <Field id="gate-campus-class" label="Class / section">{(a) => <Select {...a} value={campusClassSectionId} onChange={(event) => setCampusClassSectionId(event.target.value)} placeholder="All classes">{sections.options.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}</Select>}</Field>}
            <Field id="gate-campus-date" label="Arrival date">{(a) => <Input {...a} type="date" value={campusDate} onChange={(event) => setCampusDate(event.target.value)} />}</Field>
          </div>
          <p className="mb-3 text-xs text-ink-3">Showing students currently on campus for the active branch{campusDate ? ` who arrived on ${campusDate}` : ''}.</p>
          {campus.isError ? <ErrorState error={campus.error} onRetry={() => campus.refetch()} /> : campus.isPending ? (
            <DataTable columns={campusColumns} rows={campusRows} rowKey={(r) => r.studentProfileId ?? ''} loading />
          ) : campusRows.length === 0 ? <EmptyState title="No matching students on campus" description="Change or clear the search, class or arrival date filters." /> : (
            <DataTable columns={campusColumns} rows={campusRows} rowKey={(r) => r.studentProfileId ?? ''} loading={campus.isPending} />
          )}
          {(campusPage > 0 || campusRows.length === 20) && <nav aria-label="Campus students pagination" className="mt-4 flex items-center justify-between gap-3 text-sm text-ink-2">
            <Button size="sm" variant="secondary" disabled={campusPage === 0 || campus.isPending} onClick={() => setCampusPage((page) => page - 1)}>Previous</Button>
            <span>Page {campusPage + 1}</span>
            <Button size="sm" variant="secondary" disabled={campusRows.length < 20 || campus.isPending} onClick={() => setCampusPage((page) => page + 1)}>Next</Button>
          </nav>}
        </div>
      )}
      {current === 'late' && (
        lateArrivals.isError ? <ErrorState error={lateArrivals.error} onRetry={() => lateArrivals.refetch()} /> : lateArrivals.isPending ? (
          <DataTable columns={lateColumns} rows={lateRows} rowKey={(r) => r.id ?? r.studentProfileId ?? ''} loading />
        ) : lateRows.length === 0 ? <EmptyState title="No late arrivals" description="There are no late arrivals for this school day." /> : (
          <DataTable columns={lateColumns} rows={lateRows} rowKey={(r) => r.id ?? r.studentProfileId ?? ''} loading={lateArrivals.isPending} />
        )
      )}
      {current === 'early' && (
        earlyDepartures.isError ? <ErrorState error={earlyDepartures.error} onRetry={() => earlyDepartures.refetch()} /> : earlyDepartures.isPending ? (
          <DataTable columns={activityColumns} rows={earlyRows} rowKey={(r) => r.id ?? r.studentProfileId ?? ''} loading />
        ) : earlyRows.length === 0 ? <EmptyState title="No early departures" description="There are no early departures matching the selected filters." /> : (
          <DataTable columns={activityColumns} rows={earlyRows} rowKey={(r) => r.id ?? r.studentProfileId ?? ''} />
        )
      )}
      {current === 'activity' && (
        <div>
          <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            <Field id="gate-activity-search" label="Search name or admission number">{(a) => <Input {...a} value={activitySearch} onChange={(event) => setActivitySearch(event.target.value)} />}</Field>
            {canViewClassSections && <Field id="gate-activity-class" label="Class / section">{(a) => <Select {...a} value={activityClassSectionId} onChange={(event) => setActivityClassSectionId(event.target.value)} placeholder="All classes">{sections.options.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}</Select>}</Field>}
            <Field id="gate-activity-event" label="Movement type">{(a) => <Select {...a} value={activityEventType} onChange={(event) => setActivityEventType(event.target.value)} placeholder="All event types"><option value="ARRIVAL">Arrival</option><option value="DEPARTURE">Departure</option><option value="EXCEPTIONAL_RELEASE">Exceptional release</option></Select>}</Field>
            <Field id="gate-activity-method" label="Recorded by method">{(a) => <Select {...a} value={activityMethod} onChange={(event) => setActivityMethod(event.target.value)} placeholder="All methods"><option value="MANUAL">Manual</option><option value="QR">QR</option><option value="CARD">Card</option><option value="OTHER">Other</option></Select>}</Field>
            <Field id="gate-activity-from" label="From date">{(a) => <Input {...a} type="date" value={activityFrom} max={activityTo || undefined} onChange={(event) => setActivityFrom(event.target.value)} />}</Field>
            <Field id="gate-activity-to" label="To date">{(a) => <Input {...a} type="date" value={activityTo} min={activityFrom || undefined} onChange={(event) => setActivityTo(event.target.value)} />}</Field>
          </div>
          <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
            <p className="text-xs text-ink-3">Movement history is scoped to the active branch and your gate-history permission.</p>
            <Button variant="secondary" loading={exporting} onClick={async () => {
              setExporting(true); setExportError('')
              try {
                const rows: GateActivityResponse[] = []
                let page = 0
                let totalPages = 1
                do {
                  const response = await getGateActivity({ ...activityParams, page, size: 200 })
                  rows.push(...response.content)
                  totalPages = response.page.totalPages ?? 0
                  page += 1
                  if (rows.length >= 10000 && page < totalPages) throw new Error('Export exceeds the 10,000 row limit. Narrow the date range.')
                } while (page < totalPages)
                const columns = ['studentName', 'admissionNumber', 'class', 'eventType', 'eventTime', 'method', 'classification', 'gateLocationId', 'recordedByUserId']
                const cell = (value: unknown) => {
                  const text = String(value ?? '')
                  const safe = /^[\t\r\n ]*[=+@-]/.test(text) ? `'${text}` : text
                  return `"${safe.replaceAll('"', '""')}"`
                }
                const csv = [columns.join(','), ...rows.map((row) => [fullName({ firstName: row.firstName ?? undefined, lastName: row.lastName ?? undefined }), row.admissionNumber, row.classSectionName, row.eventType, row.eventTime, row.method, row.classification, row.gateLocationId, row.recordedByUserId].map(cell).join(','))].join('\r\n')
                const link = document.createElement('a')
                const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }))
                link.href = url; link.download = `gate-movements-${new Date().toISOString().slice(0, 10)}.csv`; document.body.appendChild(link); link.click(); link.remove()
                window.setTimeout(() => URL.revokeObjectURL(url), 0)
              } catch {
                setExportError('Export failed. Try a shorter date range and try again.')
              } finally { setExporting(false) }
            }}>Export filtered movements (CSV)</Button>
          </div>
          {exportError && <p role="alert" className="mb-3 text-sm text-danger">{exportError}</p>}
          {activity.isError ? <ErrorState error={activity.error} onRetry={() => activity.refetch()} /> : activity.isPending ? (
            <DataTable columns={activityColumns} rows={activityRows} rowKey={(r) => r.id ?? r.studentProfileId ?? ''} loading />
          ) : activityRows.length === 0 ? <EmptyState title="No gate activity" description="No gate movements match these filters." /> : (
            <><DataTable columns={activityColumns} rows={activityRows} rowKey={(r) => r.id ?? r.studentProfileId ?? ''} />
              <Pagination page={activityPage} meta={activity.data?.page} size={20} onPage={setActivityPage} />
            </>
          )}
        </div>
      )}
      {current === 'reports' && has('GATE_REPORT_VIEW') && (
        <div className="space-y-8">
          <section>
            <div className="mb-4">
              <h3 className="text-sm font-semibold text-ink">Pickup & collector report</h3>
              <p className="mt-1 text-xs text-ink-3">Completed and exceptional releases for the selected school-branch dates. The report excludes private contact details.</p>
            </div>
            <div className="mb-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              <Field id="gate-pickup-report-search" label="Search student or collector">{(a) => <Input {...a} value={pickupReportSearch} onChange={(event) => setPickupReportSearch(event.target.value)} />}</Field>
              {canViewClassSections && <Field id="gate-pickup-report-class" label="Class / section">{(a) => <Select {...a} value={activityClassSectionId} onChange={(event) => setActivityClassSectionId(event.target.value)} placeholder="All classes">{sections.options.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}</Select>}</Field>}
              <Field id="gate-pickup-report-from" label="From date">{(a) => <Input {...a} type="date" max={pickupReportTo || undefined} value={pickupReportFrom} onChange={(event) => setPickupReportFrom(event.target.value)} />}</Field>
              <Field id="gate-pickup-report-to" label="To date">{(a) => <Input {...a} type="date" min={pickupReportFrom || undefined} value={pickupReportTo} onChange={(event) => setPickupReportTo(event.target.value)} />}</Field>
              <Field id="gate-pickup-report-status" label="Release type">{(a) => <Select {...a} value={pickupReportStatus} onChange={(event) => setPickupReportStatus(event.target.value)} placeholder="All releases"><option value="COMPLETED">Completed pickup</option><option value="EXCEPTIONAL">Exceptional release</option></Select>}</Field>
            </div>
            <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
              <p className="text-xs text-ink-3">Results are branch-scoped and require the gate-report permission.</p>
              <Button variant="secondary" loading={reportExporting} onClick={async () => {
                setReportExporting(true); setReportExportError('')
                try {
                  const rows: PickupReleaseReportRow[] = []
                  let page = 0
                  let totalPages = 1
                  do {
                    const response = await getGatePickupReport({ ...pickupReportParams, page, size: 200 })
                    rows.push(...response.content)
                    totalPages = response.page.totalPages ?? 0
                    page += 1
                    if (rows.length >= 10000 && page < totalPages) throw new Error('Export exceeds 10,000 rows')
                  } while (page < totalPages)
                  const headers = ['studentName', 'admissionNumber', 'class', 'releaseType', 'status', 'collectorName', 'collectorRelationship', 'collectorVerification', 'releaseTime', 'gateLocationId', 'recordedByUserId']
                  const cell = (value: unknown) => {
                    const text = String(value ?? '')
                    const safe = /^[\t\r\n ]*[=+@-]/.test(text) ? `'${text}` : text
                    return `"${safe.replaceAll('"', '""')}"`
                  }
                  const csv = [headers.join(','), ...rows.map((row) => [fullName({ firstName: row.firstName ?? undefined, lastName: row.lastName ?? undefined }), row.admissionNumber, row.classSectionName, row.releaseType, row.status, row.collectorName, row.collectorRelationship, row.collectorVerificationMethod, row.releaseTime, row.gateLocationId, row.recordedByUserId].map(cell).join(','))].join('\r\n')
                  const link = document.createElement('a')
                  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }))
                  link.href = url; link.download = `gate-pickups-${new Date().toISOString().slice(0, 10)}.csv`; document.body.appendChild(link); link.click(); link.remove()
                  window.setTimeout(() => URL.revokeObjectURL(url), 0)
                } catch {
                  setReportExportError('Pickup report export failed. Narrow the date range and try again.')
                } finally { setReportExporting(false) }
              }}>Export pickup report (CSV)</Button>
            </div>
            {reportExportError && <p role="alert" className="mb-3 text-sm text-danger">{reportExportError}</p>}
            {pickupReport.isError ? <ErrorState error={pickupReport.error} onRetry={() => pickupReport.refetch()} /> : pickupReport.isPending ? (
              <DataTable columns={pickupReportColumns} rows={pickupReportRows} rowKey={(row) => row.releaseId} loading />
            ) : pickupReportRows.length === 0 ? <EmptyState title="No pickup releases" description="No releases match these dates and filters." /> : (
              <><DataTable columns={pickupReportColumns} rows={pickupReportRows} rowKey={(row) => row.releaseId} /><Pagination page={pickupReportPage} meta={pickupReport.data?.page} size={20} onPage={setPickupReportPage} /></>
            )}
          </section>
          <section>
            <div className="mb-4">
              <h3 className="text-sm font-semibold text-ink">Open arrival reconciliation</h3>
              <p className="mt-1 text-xs text-ink-3">Students whose latest movement is an arrival before the selected school day. Review these records under school policy; this view does not change presence automatically.</p>
            </div>
            <div className="mb-4 grid gap-3 sm:grid-cols-3">
              <Field id="gate-reconciliation-date" label="School day">{(a) => <Input {...a} type="date" value={reconciliationDate} onChange={(event) => setReconciliationDate(event.target.value)} />}</Field>
              <Field id="gate-reconciliation-search" label="Search students">{(a) => <Input {...a} value={reconciliationSearch} onChange={(event) => setReconciliationSearch(event.target.value)} />}</Field>
              {canViewClassSections && <Field id="gate-reconciliation-class" label="Class / section">{(a) => <Select {...a} value={activityClassSectionId} onChange={(event) => setActivityClassSectionId(event.target.value)} placeholder="All classes">{sections.options.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}</Select>}</Field>}
            </div>
            {reconciliation.isError ? <ErrorState error={reconciliation.error} onRetry={() => reconciliation.refetch()} /> : reconciliation.isPending ? (
              <DataTable columns={reconciliationColumns} rows={reconciliationRows} rowKey={(row) => row.studentProfileId} loading />
            ) : reconciliationRows.length === 0 ? <EmptyState title="No open arrivals to review" description="Every recorded arrival before this school day has a later movement." /> : (
              <><DataTable columns={reconciliationColumns} rows={reconciliationRows} rowKey={(row) => row.studentProfileId} /><Pagination page={reconciliationPage} meta={reconciliation.data?.page} size={20} onPage={setReconciliationPage} /></>
            )}
          </section>
        </div>
      )}
      {current === 'settings' && has('GATE_SETTINGS_MANAGE') && (
        <Card className="p-5">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h3 className="text-sm font-semibold text-ink">Gate settings</h3>
              <p className="mt-0.5 text-xs text-ink-3">Arrival window, dismissal time and pickup verification policy.</p>
            </div>
            <Button loading={updateSettings.isPending} onClick={() => updateSettings.mutate(buildPayload())}>Save settings</Button>
          </div>
          {settingsQuery.isPending ? <Skeleton className="mt-5 h-40 w-full" /> : settingsQuery.isError ? <ErrorState error={settingsQuery.error} onRetry={() => settingsQuery.refetch()} /> : (
            <div className="mt-5 grid gap-4 sm:grid-cols-2">
              <Field id="gate-arrival-start" label="Arrival start" required>{(a) => <Input {...a} type="time" value={form.arrivalStartTime ?? ''} onChange={(e) => set('arrivalStartTime', e.target.value)} />}</Field>
              <Field id="gate-expected-arrival" label="Expected arrival">{(a) => <Input {...a} type="time" value={form.expectedArrivalTime ?? ''} onChange={(e) => set('expectedArrivalTime', e.target.value)} />}</Field>
              <Field id="gate-grace" label="Grace period (minutes)">{(a) => <Input {...a} type="number" min={0} value={form.gracePeriodMinutes ?? ''} onChange={(e) => set('gracePeriodMinutes', e.target.value === '' ? undefined : Number(e.target.value))} />}</Field>
              <Field id="gate-dismissal" label="Dismissal time">{(a) => <Input {...a} type="time" value={form.dismissalTime ?? ''} onChange={(e) => set('dismissalTime', e.target.value)} />}</Field>
              <Field id="gate-early-departure" label="Early departure (minutes)">{(a) => <Input {...a} type="number" min={0} value={form.earlyDepartureMinutes ?? ''} onChange={(e) => set('earlyDepartureMinutes', e.target.value === '' ? undefined : Number(e.target.value))} />}</Field>
              <Field id="gate-credential-ttl" label="Pickup credential TTL (minutes)">{(a) => <Input {...a} type="number" min={0} value={form.pickupCredentialTtlMinutes ?? ''} onChange={(e) => set('pickupCredentialTtlMinutes', e.target.value === '' ? undefined : Number(e.target.value))} />}</Field>
              <Field id="gate-school-start" label="School day start">{(a) => <Input {...a} type="time" value={form.schoolDayStartTime ?? ''} onChange={(e) => set('schoolDayStartTime', e.target.value)} />}</Field>
              <Field id="gate-school-end" label="School day end">{(a) => <Input {...a} type="time" value={form.schoolDayEndTime ?? ''} onChange={(e) => set('schoolDayEndTime', e.target.value)} />}</Field>
              <Field id="gate-policy" label="Exceptional release policy">
                {(a) => (
                  <Select {...a} value={form.exceptionalReleasePolicy ?? ''} onChange={(e) => set('exceptionalReleasePolicy', e.target.value)}>
                    <option value="STAFF_ONLY">Staff only</option>
                  </Select>
                )}
              </Field>
            </div>
          )}
          <div className="mt-5 flex flex-wrap items-center gap-6">
            <div className="flex items-center gap-3">
              <Switch checked={form.pickupVerificationRequired ?? false} onCheckedChange={(v) => set('pickupVerificationRequired', v)} label="Pickup verification required" />
              <span className="text-xs text-ink-3">A verified pickup credential is required before releasing a child.</span>
            </div>
            <div className="flex items-center gap-3">
              <Switch checked={form.collectorVerificationRequired ?? false} onCheckedChange={(v) => set('collectorVerificationRequired', v)} label="Collector verification required" />
              <span className="text-xs text-ink-3">The collector must be verified as authorised.</span>
            </div>
            <div className="flex items-center gap-3">
              <Switch checked={form.parentNotificationsEnabled ?? false} onCheckedChange={(v) => set('parentNotificationsEnabled', v)} label="Parent notifications enabled" />
              <span className="text-xs text-ink-3">Notify parents when a pickup is released.</span>
            </div>
            <div className="flex items-center gap-3">
              <Switch checked={form.isActive ?? true} onCheckedChange={(v) => set('isActive', v)} label="Gate active" />
              <span className="text-xs text-ink-3">Inactive gates stop arrival and departure recording.</span>
            </div>
          </div>
        </Card>
      )}
      {current === 'scanner' && (
        <div className="space-y-4">
          {(has('GATE_ARRIVAL_RECORD') || has('GATE_DEPARTURE_RECORD')) && <Card className="p-5">
            <h3 className="text-sm font-semibold text-ink">Student ID card scanner</h3>
            <p className="mt-0.5 text-xs text-ink-3">Scan the front/back QR to identify a student. The card QR is not a pickup credential and cannot authorize a release.</p>
            <div className="mt-5 flex flex-wrap items-end gap-3">
              <Button variant="secondary" onClick={() => cameraActive ? (cameraMode === 'arrival' && setCameraActive(false)) : void startCamera('arrival')}>{cameraActive && cameraMode === 'arrival' ? 'Stop camera' : 'Scan student ID card'}</Button>
              <Field id="gate-scan-token" label="Student ID card QR">{(a) => <Input {...a} autoComplete="off" placeholder="SCHOOL-OS-ID:<token>" value={scanToken} onChange={(e) => { setScanToken(e.target.value); setScanTokenError(''); setCardScanResult(null) }} />}</Field>
              <Button variant="secondary" loading={scanStudentCard.isPending || recordArrival.isPending} disabled={!scanToken} onClick={() => handleScan(scanToken)}>Look up / record QR</Button>
              {has('GATE_ARRIVAL_RECORD') && <Field id="gate-scanner-student" label="Or select a student">{(a) => <StudentPicker id={a.id} value={arrivalStudentId} onChange={(id, name) => { setArrivalStudentId(id); setArrivalStudentName(name); setScanTokenError(''); setCardScanResult(null) }} />}</Field>}
              {has('GATE_ARRIVAL_RECORD') && !cardScanResult && <Button loading={recordArrival.isPending} disabled={!arrivalStudentId} onClick={() => recordArrival.mutate({ studentProfileId: arrivalStudentId })}>Record selected arrival</Button>}
            </div>
            {cameraActive && cameraMode === 'arrival' && <video ref={cameraVideo} autoPlay muted playsInline aria-label="Student ID card QR camera preview" className="mt-3 max-h-72 w-full rounded-lg bg-black object-contain" />}
            {cameraMode === 'arrival' && cameraMessage && <p role="status" className="mt-2 text-sm text-ink-2">{cameraMessage}</p>}
            {scanTokenError && <p role="alert" className="mt-2 text-sm text-danger">{scanTokenError}</p>}
            {cardScanResult && <div className="mt-4 flex flex-wrap items-center gap-3 rounded-lg border border-line bg-surface-2 p-3">
              <CampusStudentPhoto studentId={cardScanResult.studentProfileId} name={`${cardScanResult.firstName} ${cardScanResult.lastName}`} />
              <div className="min-w-40 flex-1"><p className="font-medium text-ink">{cardScanResult.firstName} {cardScanResult.lastName}</p><p className="text-xs text-ink-3">{cardScanResult.admissionNumber}{cardScanResult.classSectionName ? ` · ${cardScanResult.classSectionName}` : ''}{cardScanResult.branchName ? ` · ${cardScanResult.branchName}` : ''}</p><p className="mt-1 text-xs text-ink-2">{cardScanResult.currentlyOnCampus ? 'Currently on campus' : 'Not currently on campus'}</p></div>
              {!cardScanResult.currentlyOnCampus && has('GATE_ARRIVAL_RECORD') && <Button loading={recordArrival.isPending} onClick={() => recordArrival.mutate({ studentProfileId: cardScanResult.studentProfileId, method: 'CARD' }, { onSuccess: () => setCardScanResult((current) => current ? { ...current, currentlyOnCampus: true } : current) })}>Record arrival</Button>}
              {cardScanResult.currentlyOnCampus && cardScanResult.pickupVerificationRequired && <p role="status" className="max-w-md text-xs text-warn">Departure requires the parent or collector’s verified pickup credential. Scan it in the pickup section below; the student ID card cannot release the child.</p>}
              {cardScanResult.currentlyOnCampus && !cardScanResult.pickupVerificationRequired && has('GATE_DEPARTURE_RECORD') && <Button variant="secondary" loading={recordDeparture.isPending} onClick={() => {
                const studentName = `${cardScanResult.firstName} ${cardScanResult.lastName}`
                setDepartureConfirmStudent({ id: cardScanResult.studentProfileId, name: studentName })
              }}>Record departure</Button>}
            </div>}
          </Card>}
          {has('PICKUP_VERIFY') && <Card className="p-5">
            <h3 className="text-sm font-semibold text-ink">Verify pickup credential</h3>
            <p className="mt-0.5 text-xs text-ink-3">Scan or enter the pickup credential presented by the parent or collector. Do not save or share the one-time secret.</p>
            <div className="mt-4 flex flex-wrap items-end gap-3">
              <Button variant="secondary" onClick={() => {
                if (cameraActive) { if (cameraMode === 'pickup') setCameraActive(false) }
                else void startCamera('pickup')
              }}>{cameraActive && cameraMode === 'pickup' ? 'Stop camera' : 'Scan with camera'}</Button>
              <Field id="pickup-qr-payload" label="Scanned QR payload">{(a) => <Input {...a} autoComplete="off" placeholder="PICKUP:<code>:<secret>" value={pickupQrPayload} onChange={(e) => { setPickupQrPayload(e.target.value); setPickupQrError('') }} />}</Field>
              <Button variant="secondary" disabled={!pickupQrPayload} onClick={() => loadPickupQrPayload(pickupQrPayload)}>Load scanned credential</Button>
            </div>
            {cameraActive && cameraMode === 'pickup' && <video ref={cameraVideo} autoPlay muted playsInline aria-label="Pickup QR camera preview" className="mt-3 max-h-72 w-full rounded-lg bg-black object-contain" />}
            {cameraMessage && <p role="status" className="mt-2 text-sm text-ink-2">{cameraMessage}</p>}
            {pickupQrError && <p role="alert" className="mt-2 text-sm text-danger">{pickupQrError}</p>}
            <div className="mt-4 grid gap-3 sm:grid-cols-2">
              <Field id="pickup-credential-id" label="Pickup code">{(a) => <Input {...a} autoComplete="off" value={credentialId} onChange={(e) => { setCredentialId(e.target.value); setVerifiedCredential(null) }} />}</Field>
              <Field id="pickup-credential-secret" label="One-time secret">{(a) => <Input {...a} type="password" autoComplete="off" value={credentialSecret} onChange={(e) => { setCredentialSecret(e.target.value); setVerifiedCredential(null) }} />}</Field>
            </div>
            <Button className="mt-4" loading={verifyPickup.isPending} disabled={!credentialId || !credentialSecret} onClick={() => {
              setVerifiedCredential(null)
              verifyPickup.mutate({ credentialId, secret: credentialSecret }, { onSuccess: (credential) => {
                setVerifiedCredential(credential)
                if (credential.status === 'VALID') {
                  setCollectorName(credential.collectorName ?? '')
                  setExceptionAuthorizationId(credential.authorizationId ?? '')
                  setExceptionCollectorId(credential.authorizedCollectorId ?? '')
                  setExceptionCollectorName(credential.collectorName ?? '')
                }
              } })
            }}>Verify credential</Button>
            {verifiedCredential && verifiedCredential.status !== 'VALID' && <p role="alert" className="mt-3 text-sm text-danger">{verifiedCredential.status === 'EXPIRED' ? 'This pickup authorization has expired.' : verifiedCredential.status === 'CANCELLED' ? 'This pickup authorization was cancelled.' : verifiedCredential.status === 'ALREADY_USED' ? 'This pickup credential has already been used.' : 'Invalid pickup credential. Check the code and secret.'}</p>}
            {verifiedCredential?.status === 'VALID' && (
              <div className="mt-4 rounded-md border border-line p-4">
                <p className="text-sm font-medium text-ink">Credential verified</p>
                {verifiedPhotoUrl && <img src={verifiedPhotoUrl} alt={`Photo of ${verifiedCredential.studentName ?? 'student'}`} className="mt-3 h-24 w-24 rounded-lg object-cover" />}
                <p className="mt-1 text-sm text-ink">
                  Student: {verifiedCredential.studentName ?? 'Unknown'}
                  {verifiedCredential.admissionNumber ? ` (${verifiedCredential.admissionNumber})` : ''}
                </p>
                {verifiedCredential.classSectionName && <p className="mt-1 text-sm text-ink">Class: {verifiedCredential.classSectionName}</p>}
                <p className="mt-1 text-sm text-ink">
                  Authorized collector: {verifiedCredential.collectorName ?? 'Not specified'}
                  {verifiedCredential.collectorRelationship ? ` (${verifiedCredential.collectorRelationship})` : ''}
                </p>
                <p className="mt-1 text-xs text-ink-3">Compare the student's photo and the collector's identity in person before releasing.</p>
                <div className="mt-3 grid gap-3 sm:grid-cols-2">
                  <Field id="pickup-collector-name" label="Collector name">{(a) => <Input {...a} value={collectorName} onChange={(e) => setCollectorName(e.target.value)} />}</Field>
                  <Field id="pickup-collector-check" label="Verification performed">{(a) => <Input {...a} value={collectorVerificationMethod} onChange={(e) => setCollectorVerificationMethod(e.target.value)} />}</Field>
                </div>
                {has('PICKUP_RELEASE') && <Button className="mt-4" loading={releasePickup.isPending} disabled={!verifiedCredential.authorizedCollectorId || !collectorName || !collectorVerificationMethod} onClick={() => {
                  setReleaseConfirm(true)
                }}>Confirm and release</Button>}
              </div>
            )}
            {verifyPickup.isError && <p role="alert" className="mt-3 text-sm text-danger">Credential could not be verified. Check it and try again.</p>}
            {releasePickup.isError && <p role="alert" className="mt-3 text-sm text-danger">Release failed. The student has not been marked as released.</p>}
            {releasePickup.isSuccess && <p role="status" className="mt-3 text-sm text-ink">Pickup release recorded.</p>}
          </Card>}
          {has('PICKUP_EXCEPTIONAL_RELEASE') && <Card className="p-5">
            <h3 className="text-sm font-semibold text-ink">Exceptional release</h3>
            <p className="mt-0.5 text-xs text-ink-3">Staff override requires a valid pickup authorization, collector verification, and a documented reason.</p>
            <div className="mt-4 grid gap-3 sm:grid-cols-2">
              <Field id="exception-authorization-id" label="Authorization ID">{(a) => <Input {...a} value={exceptionAuthorizationId} onChange={(e) => setExceptionAuthorizationId(e.target.value)} />}</Field>
              <Field id="exception-collector-id" label="Authorized collector ID">{(a) => <Input {...a} value={exceptionCollectorId} onChange={(e) => setExceptionCollectorId(e.target.value)} />}</Field>
              <Field id="exception-collector-name" label="Collector name">{(a) => <Input {...a} value={exceptionCollectorName} onChange={(e) => setExceptionCollectorName(e.target.value)} />}</Field>
              <Field id="exception-reason" label="Reason (required)">{(a) => <Input {...a} value={exceptionReason} onChange={(e) => setExceptionReason(e.target.value)} />}</Field>
            </div>
            <Button className="mt-4" variant="secondary" loading={exceptionalRelease.isPending} disabled={!exceptionAuthorizationId || !exceptionCollectorId || !exceptionCollectorName || !exceptionReason} onClick={() => {
              setExceptionalConfirm(true)
            }}>Record exceptional release</Button>
          </Card>}
        </div>
      )}
      <ConfirmDialog open={!!departureConfirmStudent} onOpenChange={(open) => !open && setDepartureConfirmStudent(null)} title="Confirm departure?" description={departureConfirmStudent ? `Confirm departure for ${departureConfirmStudent.name}? This records the student leaving campus.` : ''} confirmLabel="Confirm departure" onConfirm={() => departureConfirmStudent && recordDeparture.mutate({ studentProfileId: departureConfirmStudent.id, method: 'CARD' })} />
      <ConfirmDialog open={releaseConfirm} onOpenChange={setReleaseConfirm} title="Confirm release?" description={`Confirm release to ${collectorName}? Verify the student's identity and collector in person first.`} confirmLabel="Confirm and release" onConfirm={() => releasePickup.mutate({
        credentialId,
        secret: credentialSecret,
        releaseMethod: 'PICKUP_QR',
        collectorId: verifiedCredential?.authorizedCollectorId!,
        collectorName,
        collectorVerificationMethod,
      }, { onSuccess: () => {
        setCredentialId('')
        setCredentialSecret('')
        setCollectorName('')
        setVerifiedCredential(null)
      } })} />
      <ConfirmDialog open={exceptionalConfirm} onOpenChange={setExceptionalConfirm} title="Record exceptional release?" description={`Record an exceptional release for ${exceptionCollectorName}? This action is audited.`} confirmLabel="Record exceptional release" danger onConfirm={() => exceptionalRelease.mutate({
        authorizationId: exceptionAuthorizationId,
        collectorId: exceptionCollectorId,
        collectorName: exceptionCollectorName,
        collectorVerificationMethod: 'VISUAL_ID_CHECK',
        reason: exceptionReason,
      }, { onSuccess: () => {
        setExceptionAuthorizationId('')
        setExceptionCollectorId('')
        setExceptionCollectorName('')
        setExceptionReason('')
      } })} />
    </>
  )
}


function CampusStudentPhoto({ studentId, name }: { studentId: string; name: string }) {
  const photo = useGetGateCampusPhoto(studentId, !!studentId)
  const [url, setUrl] = useState('')
  useEffect(() => {
    if (!photo.data) { setUrl(''); return }
    const objectUrl = URL.createObjectURL(photo.data)
    setUrl(objectUrl)
    return () => URL.revokeObjectURL(objectUrl)
  }, [photo.data])
  const initials = name.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]).join('') || '?'
  return url
    ? <img src={url} alt={`Photo of ${name}`} loading="lazy" className="h-10 w-10 rounded-full object-cover" />
    : <span aria-label={photo.isError ? `Photo unavailable for ${name}` : `No photo for ${name}`} className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-brand-soft text-xs font-semibold text-brand">{initials}</span>
}
