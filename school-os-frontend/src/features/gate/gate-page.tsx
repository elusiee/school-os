import { useEffect, useMemo, useRef, useState } from 'react'
import { Eye, EyeOff } from 'lucide-react'
import { useDebounced } from '@/hooks/use-debounced'
import { useSectionOptions } from '@/features/academics/options'
import { useListGateCampus, useGetGateDashboard, useGetGateActivity, useGetLateArrivals, useGetGateSettings, useUpdateGateSettings, useRecordGateArrival, usePreviewGateDismissal, useConfirmGateDismissal, useConfirmManualGateDeparture, useGetGateDismissalStudentPhoto, useVerifyPickupCredential, useGetVerifiedPickupStudentPhoto, useReleasePickup, useExceptionalReleasePickup, useGetGateCampusPhoto, getGateActivity, getGatePickupReport, useGetGatePickupReport, useGetGateReconciliation } from '@/lib/api/gate'
import type { GateActivityResponse, GateCampusEntryResponse, GateDismissalPreview, GateEventResponse, GateSettingsResponse, GateSettingsUpdateRequest, PickupCredentialResponse, PickupReleaseReportRow, GateReconciliationItem } from '@/lib/api/gate'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Select, Switch, Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useBranches } from '@/app/workspace'
import { useLocale } from '@/features/settings/brand-context'
import { fullName } from '@/lib/format'
import { useScanStudentIdCard, type StudentIdCardScan } from '@/lib/api/student-id-cards'
import { StudentPicker } from '@/features/shared/student-picker'
import { HidScanInput } from '@/lib/scanning/hid-scan-input'
import { ScanCoordinator, type ScanInputSource } from '@/lib/scanning/scan-coordinator'
import { DismissalPolicySettings } from './dismissal-policy-settings'

type BarcodeDetection = { rawValue: string }
type BrowserBarcodeDetector = { detect: (source: HTMLVideoElement) => Promise<BarcodeDetection[]> }
type BrowserBarcodeDetectorConstructor = new (options: { formats: string[] }) => BrowserBarcodeDetector

type CameraMode = 'arrival' | 'pickup'
type StudentInputMode = 'camera' | 'hid' | 'manual' | 'select'
const cameraFallbackMessage = (mode: CameraMode) =>
  mode === 'arrival'
    ? 'Switch to USB/Bluetooth scanner or enter card QR.'
    : 'Enter the pickup QR payload in the pickup section.'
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
  const [studentInputMode, setStudentInputMode] = useState<StudentInputMode>('camera')
  const scanCoordinator = useMemo(() => new ScanCoordinator({ suffix: 'enter' }), [])
  const [arrivalStudentId, setArrivalStudentId] = useState('')
  const [arrivalStudentName, setArrivalStudentName] = useState('')
  const [scanTokenError, setScanTokenError] = useState('')
  const [cardScanResult, setCardScanResult] = useState<StudentIdCardScan | null>(null)
  const [dismissalPreview, setDismissalPreview] = useState<{ token: string; preview: GateDismissalPreview } | null>(null)
  const [dismissalConfirmOpen, setDismissalConfirmOpen] = useState(false)
  const [manualDepartureStudent, setManualDepartureStudent] = useState<{ id: string; name: string } | null>(null)
  const [manualDepartureReason, setManualDepartureReason] = useState('')
  const [manualDepartureError, setManualDepartureError] = useState('')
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
  const [showCredentialSecret, setShowCredentialSecret] = useState(false)
  const [pickupQrPayload, setPickupQrPayload] = useState('')
  const [pickupQrError, setPickupQrError] = useState('')
  const [cameraActive, setCameraActive] = useState(false)
  const [cameraReady, setCameraReady] = useState(false)
  const [cameraMode, setCameraMode] = useState<CameraMode>('pickup')
  const [cameraMessage, setCameraMessage] = useState('')
  const cameraVideo = useRef<HTMLVideoElement>(null)
  const cameraStream = useRef<MediaStream | null>(null)
  const [verifiedPhotoUrl, setVerifiedPhotoUrl] = useState('')
  const [verifiedPickupPhotoUrl, setVerifiedPickupPhotoUrl] = useState('')
  const [collectorName, setCollectorName] = useState('')
  const [collectorVerificationMethod, setCollectorVerificationMethod] = useState('VISUAL_ID_CHECK')
  const [exceptionAuthorizationId, setExceptionAuthorizationId] = useState('')
  const [exceptionCollectorId, setExceptionCollectorId] = useState('')
  const [exceptionCollectorName, setExceptionCollectorName] = useState('')
  const [exceptionReason, setExceptionReason] = useState('')
  const [verifiedCredential, setVerifiedCredential] = useState<PickupCredentialResponse | null>(null)
  const [departurePickupStudent, setDeparturePickupStudent] = useState<{ id: string; name: string } | null>(null)
  const [studentCardDepartureStudent, setStudentCardDepartureStudent] = useState<{ id: string; name: string } | null>(null)
  const [departureActionError, setDepartureActionError] = useState('')
  const [dismissalConfirmError, setDismissalConfirmError] = useState('')
  const [releaseConfirm, setReleaseConfirm] = useState(false)
  const [exceptionalConfirm, setExceptionalConfirm] = useState(false)
  const scanStudentCard = useScanStudentIdCard()
  const scanHandlerRef = useRef<(token: string) => Promise<boolean>>(async () => false)
  const submitScanPayloadRef = useRef<(payload: string, source: ScanInputSource) => Promise<void>>(async () => {})
  const recordArrival = useRecordGateArrival()
  const previewDismissal = usePreviewGateDismissal()
  const confirmDismissal = useConfirmGateDismissal()
  const confirmManualDeparture = useConfirmManualGateDeparture()
  const dismissalPhoto = useGetGateDismissalStudentPhoto()
  const verifyPickup = useVerifyPickupCredential()
  const verifiedPickupPhoto = useGetVerifiedPickupStudentPhoto()
  const releasePickup = useReleasePickup()
  const exceptionalRelease = useExceptionalReleasePickup()
  const verifiedPhoto = useGetGateCampusPhoto(verifiedCredential?.studentProfileId ?? '',
    verifiedCredential?.status === 'VALID' && has('GATE_CAMPUS_VIEW'))

  useEffect(() => {
    scanCoordinator.reset()
    setScanToken('')
    setScanTokenError('')
    setCardScanResult(null)
    setDismissalPreview(null)
    setDismissalConfirmOpen(false)
    setStudentCardDepartureStudent(null)
    previewDismissal.reset()
    dismissalPhoto.reset()
  }, [branchId, scanCoordinator])

  useEffect(() => () => scanCoordinator.dispose(), [scanCoordinator])

  const dashboard = useGetGateDashboard(undefined, undefined, has('GATE_DASHBOARD_VIEW'))
  const campus = useListGateCampus({
    page: campusPage, size: 20, search: campusSearchDebounced.trim() || undefined,
    classSectionId: campusClassSectionId || undefined, date: campusDate || undefined,
  }, has('GATE_CAMPUS_VIEW'))
  const campusPreview = useListGateCampus({ page: 0, size: 200 }, has('GATE_CAMPUS_VIEW'))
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
  const canConfirmDismissal = !!dismissalPreview
    && dismissalPreview.preview.qrType !== 'LEGACY_STUDENT_LOOKUP'
    && dismissalPreview.preview.currentlyOnCampus
    && dismissalPreview.preview.decision.allowed
  const verifiedDepartureCredentialMatches = !!departurePickupStudent
    && verifiedCredential?.studentProfileId === departurePickupStudent.id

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
      pickupCredentialTtlMinutes: settings.pickupCredentialTtlMinutes ?? undefined,
      pickupCredentialCodeLength: settings.pickupCredentialCodeLength ?? undefined,
      pickupCredentialSecretLength: settings.pickupCredentialSecretLength ?? undefined,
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

  useEffect(() => {
    if (!verifiedPickupPhoto.data) {
      setVerifiedPickupPhotoUrl('')
      return
    }
    const url = URL.createObjectURL(verifiedPickupPhoto.data)
    setVerifiedPickupPhotoUrl(url)
    return () => URL.revokeObjectURL(url)
  }, [verifiedPickupPhoto.data])

  const [dismissalPhotoUrl, setDismissalPhotoUrl] = useState('')
  useEffect(() => {
    if (!dismissalPhoto.data) {
      setDismissalPhotoUrl('')
      return
    }
    const url = URL.createObjectURL(dismissalPhoto.data)
    setDismissalPhotoUrl(url)
    return () => URL.revokeObjectURL(url)
  }, [dismissalPhoto.data])

  const studentPhotoUrl = has('GATE_CAMPUS_VIEW') ? verifiedPhotoUrl : verifiedPickupPhotoUrl
  const studentPhotoPending = has('GATE_CAMPUS_VIEW') ? verifiedPhoto.isPending : verifiedPickupPhoto.isPending
  const studentPhotoError = has('GATE_CAMPUS_VIEW') ? verifiedPhoto.isError : verifiedPickupPhoto.isError

  const campusRows = campus.data ?? []
  const campusPreviewRows = campusPreview.data ?? []
  const onCampusStudentIds = useMemo(() => new Set(
    [...(dashboard.data?.currentlyOnCampusStudents ?? []), ...campusPreviewRows]
      .map((student) => student.studentProfileId)
      .filter((studentId): studentId is string => !!studentId),
  ), [dashboard.data?.currentlyOnCampusStudents, campusPreviewRows])
  const canFilterCurrentCampus = has('GATE_DASHBOARD_VIEW') && dashboard.data
    ? (dashboard.data.currentlyOnCampus ?? 0) <= onCampusStudentIds.size
    : has('GATE_CAMPUS_VIEW') && !campusPreview.isPending && campusPreviewRows.length < 200
  const campusRosterPending = (has('GATE_DASHBOARD_VIEW') && dashboard.isPending)
    || (has('GATE_CAMPUS_VIEW') && campusPreview.isPending)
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
    if (form.pickupCredentialTtlMinutes != null) payload.pickupCredentialTtlMinutes = form.pickupCredentialTtlMinutes
    if (form.pickupCredentialCodeLength != null) payload.pickupCredentialCodeLength = form.pickupCredentialCodeLength
    if (form.pickupCredentialSecretLength != null) payload.pickupCredentialSecretLength = form.pickupCredentialSecretLength
    if (form.collectorVerificationRequired != null) payload.collectorVerificationRequired = form.collectorVerificationRequired
    if (form.parentNotificationsEnabled != null) payload.parentNotificationsEnabled = form.parentNotificationsEnabled
    if (form.exceptionalReleasePolicy) payload.exceptionalReleasePolicy = form.exceptionalReleasePolicy
    if (form.schoolDayStartTime) payload.schoolDayStartTime = `${form.schoolDayStartTime}:00`
    if (form.schoolDayEndTime) payload.schoolDayEndTime = `${form.schoolDayEndTime}:00`
    if (form.isActive != null) payload.isActive = form.isActive
    return payload
  }

  const handleScan = async (token: string): Promise<boolean> => {
    const value = token.trim()
    if (/^PICKUP:/i.test(value)) return loadPickupQrPayload(value)
    const cardMatch = /^SCHOOL-OS-ID:([A-Za-z0-9_-]{40,64})$/.exec(value)
    if (cardMatch) {
      setScanTokenError('')
      setCardScanResult(null)
      setDismissalPreview(null)
      setDismissalConfirmOpen(false)
      setDismissalConfirmError('')
      dismissalPhoto.reset()
      if (has('GATE_DEPARTURE_RECORD')) {
        return requestDismissalPreview(cardMatch[1])
      }
      if (!has('GATE_ARRIVAL_RECORD')) {
        setScanTokenError('You do not have permission to preview dismissal or record student arrivals.')
        return false
      }
      try {
        const student = await scanStudentCard.mutateAsync(cardMatch[1])
        setCardScanResult(student)
        setArrivalStudentId('')
        setArrivalStudentName('')
        setScanToken('')
        return true
      } catch {
        setScanTokenError('The student ID card could not be verified. Check the card and retry.')
        return false
      }
    }
    const match = /^GATE:([0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12})$/i.exec(value)
    if (!match) {
      setScanTokenError('Enter a SCHOOL-OS-ID card QR, a legacy GATE:<studentId> reference, or select the student manually.')
      return false
    }
    if (has('GATE_DEPARTURE_RECORD')) return requestDismissalPreview(value)
    if (!has('GATE_ARRIVAL_RECORD')) {
      setScanTokenError('You do not have permission to record student arrivals.')
      return false
    }
    setScanTokenError('')
    setCardScanResult(null)
    setArrivalStudentId(match[1])
    setArrivalStudentName('')
    try {
      await recordArrival.mutateAsync({ studentProfileId: match[1], method: 'QR' })
      return true
    } catch {
      setScanTokenError('The student reference could not be processed. Check permissions and retry.')
      return false
    }
  }

  scanHandlerRef.current = handleScan

  const requestDismissalPreview = async (token: string): Promise<boolean> => {
    setScanTokenError('')
    setCardScanResult(null)
    setDismissalPreview(null)
    setDismissalConfirmOpen(false)
    setDismissalConfirmError('')
    dismissalPhoto.reset()
    try {
      const preview = await previewDismissal.mutateAsync(token)
      if (studentCardDepartureStudent && preview.studentProfileId !== studentCardDepartureStudent.id) {
        setScanTokenError(`This card belongs to a different student. Scan the ID card for ${studentCardDepartureStudent.name}.`)
        return false
      }
      setDismissalPreview({ token, preview })
      dismissalPhoto.mutate(preview.studentProfileId)
      setArrivalStudentId('')
      setArrivalStudentName('')
      setScanToken('')
      return true
    } catch {
      setScanTokenError('The student ID could not be previewed. Check the card or QR and retry.')
      return false
    }
  }

  const submitScanPayload = async (payload: string, source: ScanInputSource) => {
    const event = scanCoordinator.offerPayload(payload, source, Date.now())
    if (event.kind === 'accepted') {
      try {
        if (await scanHandlerRef.current(event.result.payload)) scanCoordinator.complete(event.submissionId, Date.now())
        else scanCoordinator.fail(event.submissionId)
      } catch {
        scanCoordinator.fail(event.submissionId)
        setScanTokenError('The scan could not be processed. Check the card and retry.')
      }
    } else if (event.kind === 'backpressure') {
      setScanTokenError('Wait for the current scan to finish, then retry.')
    } else if (event.kind === 'rejected') {
      setScanTokenError('The scan was incomplete or malformed. Clear it and retry.')
    }
  }
  submitScanPayloadRef.current = submitScanPayload

  const loadPickupQrPayload = (payload: string) => {
    const [prefix, code, secret, ...extra] = payload.trim().split(':')
    if (prefix?.toUpperCase() !== 'PICKUP' || !code || !secret || extra.length > 0) {
      setPickupQrError('Use the pickup QR format PICKUP:<code>:<secret>.')
      return false
    }
    if (!has('PICKUP_VERIFY')) {
      setPickupQrError('You do not have permission to verify pickup credentials.')
      return false
    }
    setCredentialId(code)
    setCredentialSecret(secret)
    setShowCredentialSecret(false)
    setVerifiedCredential(null)
    setCardScanResult(null)
    setDismissalPreview(null)
    setDismissalConfirmOpen(false)
    setDismissalConfirmError('')
    dismissalPhoto.reset()
    setScanToken('')
    setScanTokenError('')
    setPickupQrError('')
    return true
  }

  const startCamera = (mode: CameraMode) => {
    setCameraMessage('')
    setCameraReady(false)
    setCameraMode(mode)
    const Detector = (window as Window & { BarcodeDetector?: BrowserBarcodeDetectorConstructor }).BarcodeDetector
    if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia || !Detector) {
      setCameraActive(false)
      setCameraMessage(`Camera scanning is not supported here. ${cameraFallbackMessage(mode)}`)
      return
    }
    setCameraActive(true)
  }

  useEffect(() => {
    if (!cameraActive) {
      setCameraReady(false)
      return
    }

    const video = cameraVideo.current
    if (!video) {
      setCameraActive(false)
      setCameraMessage(`Could not start the camera. ${cameraFallbackMessage(cameraMode)}`)
      return
    }

    let stopped = false
    let stream: MediaStream | null = null
    const releaseStream = () => {
      if (!stream) return
      stream.getTracks().forEach((track) => track.stop())
      if (cameraStream.current === stream) cameraStream.current = null
      if (video.srcObject === stream) video.srcObject = null
      stream = null
    }
    const start = async () => {
      try {
        const acquiredStream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: { ideal: 'environment' } },
          audio: false,
        })
        if (stopped) {
          acquiredStream.getTracks().forEach((track) => track.stop())
          return
        }

        stream = acquiredStream
        cameraStream.current = acquiredStream
        video.srcObject = acquiredStream
        await video.play()
        if (!stopped) setCameraReady(true)
      } catch {
        releaseStream()
        if (!stopped) {
          setCameraActive(false)
          setCameraReady(false)
          setCameraMessage(`Could not start the camera. Check browser permission or ${cameraFallbackMessage(cameraMode)}`)
        }
      }
    }

    void start()
    return () => {
      stopped = true
      releaseStream()
    }
  }, [cameraActive, cameraMode])

  useEffect(() => {
    if (!cameraActive || !cameraReady || !cameraVideo.current) return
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
            if (/^PICKUP:/i.test(value)) {
              setPickupQrPayload(value)
              setScanToken('')
            } else {
              setScanToken(value)
              setPickupQrPayload('')
            }
            void submitScanPayloadRef.current(value, 'camera')
            return
          }
        } catch {
          setCameraMessage(`QR scanning failed. ${cameraFallbackMessage(cameraMode)}`)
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
    }
  }, [cameraActive, cameraMode, cameraReady])

  const handleDeparture = (studentId: string, studentName: string, pickupRequired = true) => {
    setDepartureActionError('')
    if (pickupRequired) {
      if (!has('PICKUP_VERIFY') || !has('PICKUP_RELEASE')) {
        setDepartureActionError('This student requires verified pickup. Ask a staff member with pickup verification and release permissions to complete departure.')
        return
      }
      setCredentialId('')
      setCredentialSecret('')
      setVerifiedCredential(null)
      setDeparturePickupStudent({ id: studentId, name: studentName })
      return
    }
    setScanToken('')
    setScanTokenError('')
    scanCoordinator.reset()
    setCameraActive(false)
    setDismissalPreview(null)
    setDismissalConfirmError('')
    setDismissalConfirmOpen(false)
    setStudentCardDepartureStudent({ id: studentId, name: studentName })
    previewDismissal.reset()
    dismissalPhoto.reset()
  }

  const verifyPickupCredential = () => {
    setVerifiedCredential(null)
    verifiedPickupPhoto.reset()
    verifyPickup.mutate({ credentialId, secret: credentialSecret }, { onSuccess: (credential) => {
      setVerifiedCredential(credential)
      if (credential.status === 'VALID') {
        if (!has('GATE_CAMPUS_VIEW')) {
          verifiedPickupPhoto.mutate({ credentialId, secret: credentialSecret })
        }
        setCollectorName(credential.collectorName ?? '')
        setExceptionAuthorizationId(credential.authorizationId ?? '')
        setExceptionCollectorId(credential.authorizedCollectorId ?? '')
        setExceptionCollectorName(credential.collectorName ?? '')
      }
    } })
  }

  const recordSelectedArrival = (studentProfileId: string) => {
    recordArrival.mutate({ studentProfileId }, {
      onSuccess: () => {
        setArrivalStudentId('')
        setArrivalStudentName('')
      },
    })
  }

  const studentInputTabs: { value: StudentInputMode; label: string }[] = [
    { value: 'camera', label: 'Camera' },
    { value: 'hid', label: 'USB/Bluetooth scanner' },
    { value: 'manual', label: 'Enter card QR' },
    ...(has('GATE_ARRIVAL_RECORD') ? [{ value: 'select' as StudentInputMode, label: 'Select student' }] : []),
  ]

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
      {confirmDismissal.isSuccess && <p role="status" className="mb-3 text-sm text-ink">Student dismissal recorded.</p>}
      {confirmManualDeparture.isSuccess && <p role="status" className="mb-3 text-sm text-ink">Manual departure recorded.</p>}
      {departureActionError && <p role="alert" className="mb-3 text-sm text-danger">{departureActionError}</p>}
      {updateSettings.isError && <p role="alert" className="mb-3 text-sm text-danger">Gate settings could not be saved. Review the values and try again.</p>}
      {updateSettings.isSuccess && <p role="status" className="mb-3 text-sm text-ink">Gate settings saved.</p>}
      {exceptionalRelease.isError && <p role="alert" className="mb-3 text-sm text-danger">Exceptional release failed. The student has not been marked as released.</p>}
      {exceptionalRelease.isSuccess && <p role="status" className="mb-3 text-sm text-ink">Exceptional release recorded.</p>}
      {current === 'dashboard' && has('GATE_DASHBOARD_VIEW') && (
        <Card className="divide-y divide-line">
          <div className="p-4">
            <h3 className="text-sm font-semibold text-ink">Record an arrival</h3>
            <div className="mt-4 flex flex-wrap items-end gap-3">
              {has('GATE_ARRIVAL_RECORD') && canFilterCurrentCampus && <Field id="gate-arrival-student" label="Student not currently on campus">{(a) => <StudentPicker id={a.id} value={arrivalStudentId} excludeStudentIds={onCampusStudentIds} onChange={(id, name) => { setArrivalStudentId(id); setArrivalStudentName(name); setScanTokenError('') }} />}</Field>}
              {has('GATE_ARRIVAL_RECORD') && !canFilterCurrentCampus && <p role="status" className="text-sm text-ink-2">{campusRosterPending ? 'Loading the current campus list before allowing manual arrival selection…' : 'The current campus list is incomplete, so manual arrival selection is unavailable. Use the student ID card scanner instead.'}</p>}
              <span className="flex-1" />
              {has('GATE_ARRIVAL_RECORD') && canFilterCurrentCampus && <Button loading={recordArrival.isPending} disabled={!arrivalStudentId || onCampusStudentIds.has(arrivalStudentId)} onClick={() => recordSelectedArrival(arrivalStudentId)}>Record arrival</Button>}
            </div>
            {campusPreview.isError ? <ErrorState error={campusPreview.error} onRetry={() => campusPreview.refetch()} /> : campusPreview.isPending ? <Skeleton className="mt-3 h-24 w-full" /> : campusPreviewRows.length === 0 ? <EmptyState title="Nobody on campus" description="No arrivals recorded for this branch yet." /> : (
              <div className="mt-3 divide-y divide-line">
                {campusPreviewRows.map((e) => (
                  <div key={e.studentProfileId} className="flex flex-wrap items-center gap-3 py-2">
                    <CampusStudentPhoto studentId={e.studentProfileId ?? ''} name={fullName({ firstName: e.firstName ?? undefined, lastName: e.lastName ?? undefined })} enabled={has('GATE_CAMPUS_VIEW')} />
                    <div className="min-w-40 flex-1"><p className="text-sm font-medium text-ink">{fullName({ firstName: e.firstName ?? undefined, lastName: e.lastName ?? undefined })}</p><p className="text-xs text-ink-3">{e.admissionNumber}{e.classSectionName ? ` · ${e.classSectionName}` : ''}</p></div>
                    <Badge tone="ok">INSIDE</Badge>
                    {has('GATE_DEPARTURE_RECORD') && (
                      typeof e.effectivePickupRequired !== 'boolean'
                        || typeof e.ordinaryReleaseBlocked !== 'boolean'
                        || e.policyEvaluationAvailable !== true
                        ? <p role="status" className="text-sm text-warn">Pickup policy is unavailable. Refresh before releasing this student.</p>
                        : e.ordinaryReleaseBlocked
                          ? <p role="status" className="max-w-sm text-sm text-warn">{e.policyExplanation || 'Ordinary departure is blocked by current policy.'}</p>
                          : e.effectivePickupRequired
                            ? <Button variant="secondary" disabled={!e.studentProfileId} onClick={() => e.studentProfileId && handleDeparture(
                              e.studentProfileId,
                              fullName({ firstName: e.firstName ?? undefined, lastName: e.lastName ?? undefined }),
                              true,
                            )}>Verify pickup and release</Button>
                            : <div className="flex flex-wrap gap-2">
                              <Button variant="secondary" disabled={!e.studentProfileId} onClick={() => e.studentProfileId && handleDeparture(
                                e.studentProfileId,
                                fullName({ firstName: e.firstName ?? undefined, lastName: e.lastName ?? undefined }),
                                false,
                              )}>Depart</Button>
                              <Button
                                variant="secondary"
                                disabled={!e.studentProfileId}
                                onClick={() => {
                                  if (!e.studentProfileId) return
                                  setManualDepartureStudent({
                                    id: e.studentProfileId,
                                    name: fullName({ firstName: e.firstName ?? undefined, lastName: e.lastName ?? undefined }),
                                  })
                                  setManualDepartureReason('')
                                  setManualDepartureError('')
                                  confirmManualDeparture.reset()
                                }}
                              >Depart without ID</Button>
                            </div>
                    )}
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
        <>
        <Card className="p-5">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <h3 className="text-sm font-semibold text-ink">Gate settings</h3>
              <p className="mt-0.5 text-xs text-ink-3">Arrival window, dismissal time and pickup/release operations.</p>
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
              <Field id="gate-credential-code-length" label="Pickup code length (characters)">{(a) => <Input {...a} type="number" min={6} max={12} value={form.pickupCredentialCodeLength ?? ''} onChange={(e) => set('pickupCredentialCodeLength', e.target.value === '' ? undefined : Number(e.target.value))} />}</Field>
              <Field id="gate-credential-secret-length" label="One-time secret length (digits)">{(a) => <Input {...a} type="number" min={6} max={12} value={form.pickupCredentialSecretLength ?? ''} onChange={(e) => set('pickupCredentialSecretLength', e.target.value === '' ? undefined : Number(e.target.value))} />}</Field>
              <p className="text-xs text-ink-3 sm:col-span-2">Pickup codes use uppercase letters and numbers. One-time secrets use decimal digits. Lengths must be between 6 and 12.</p>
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
        <DismissalPolicySettings branchId={branchId} />
        </>
      )}
      {current === 'scanner' && (
        <div className="space-y-4">
          {(has('GATE_ARRIVAL_RECORD') || has('GATE_DEPARTURE_RECORD')) && <Card className="p-5">
            <h3 className="text-sm font-semibold text-ink">Student ID card scanner</h3>
            <p className="mt-0.5 text-xs text-ink-3">Scan a student ID to preview dismissal or record an arrival, or scan a pickup QR to load its one-time credential. A student card QR never authorizes pickup or dismissal by itself.</p>
            <Tabs
              label="Student ID input method"
              value={studentInputMode}
              onChange={(mode) => {
                if (cameraActive) setCameraActive(false)
                setStudentInputMode(mode)
                setScanTokenError('')
              }}
              tabs={studentInputTabs}
            />
            {studentInputMode === 'camera' && <div role="tabpanel" aria-labelledby="tab-camera" className="space-y-3">
              <p className="text-sm text-ink-2">Use the device camera to read the student ID card QR.</p>
              <Button variant="secondary" onClick={() => cameraActive && cameraMode === 'arrival' ? setCameraActive(false) : void startCamera('arrival')}>{cameraActive && cameraMode === 'arrival' ? 'Stop camera' : 'Scan student ID card'}</Button>
              {cameraActive && cameraMode === 'arrival' && <video ref={cameraVideo} autoPlay muted playsInline aria-label="Student ID card QR camera preview" className="max-h-72 w-full rounded-lg bg-black object-contain" />}
              {cameraMode === 'arrival' && cameraMessage && <p role="status" className="text-sm text-ink-2">{cameraMessage}</p>}
            </div>}
            {studentInputMode === 'hid' && <div role="tabpanel" aria-labelledby="tab-hid" className="space-y-3">
              <p className="text-sm text-ink-2">Focus the field before scanning. Standard USB/Bluetooth keyboard-mode scanners type into this field.</p>
              <HidScanInput
                key={branchId}
                id="gate-hid-scan"
                label="USB/Bluetooth HID scanner"
                coordinator={scanCoordinator}
                enabled={!cameraActive}
                onScan={async (result) => {
                  if (!await scanHandlerRef.current(result.payload)) throw new Error('Scan could not be processed')
                }}
                onError={() => setScanTokenError('The scan could not be processed. Check the card and retry.')}
              />
            </div>}
            {studentInputMode === 'manual' && <div role="tabpanel" aria-labelledby="tab-manual" className="grid gap-3 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-end">
              <Field id="gate-scan-token" label="Student ID card QR">
                {(a) => <Input {...a} type="text" name="gate-student-card-payload" autoComplete="new-password" autoCapitalize="off" spellCheck={false} placeholder="SCHOOL-OS-ID:<token>" value={scanToken} onChange={(e) => { setScanToken(e.target.value); setScanTokenError(''); setCardScanResult(null) }} />}
              </Field>
              <Button variant="secondary" loading={scanStudentCard.isPending} disabled={!scanToken} onClick={() => void submitScanPayload(scanToken, 'unknown')}>Look up student card</Button>
            </div>}
            {studentInputMode === 'select' && has('GATE_ARRIVAL_RECORD') && <div role="tabpanel" aria-labelledby="tab-select" className="space-y-3">
              {canFilterCurrentCampus ? <div className="grid gap-3 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-end">
                <Field id="gate-scanner-student" label="Student not currently on campus">
                  {(a) => <StudentPicker id={a.id} value={arrivalStudentId} excludeStudentIds={onCampusStudentIds} onChange={(id, name) => { setArrivalStudentId(id); setArrivalStudentName(name); setScanTokenError(''); setCardScanResult(null) }} />}
                </Field>
                <Button loading={recordArrival.isPending} disabled={!arrivalStudentId || onCampusStudentIds.has(arrivalStudentId)} onClick={() => recordSelectedArrival(arrivalStudentId)}>Record selected arrival</Button>
              </div> : <p role="status" className="text-sm text-ink-2">{campusRosterPending ? 'Loading the current campus list before allowing manual arrival selection…' : 'The current campus list is incomplete, so manual arrival selection is unavailable. Use the student ID card scanner instead.'}</p>}
            </div>}
            {scanTokenError && <p role="alert" className="mt-2 text-sm text-danger">{scanTokenError}</p>}
            {dismissalPreview && <div className="mt-4 flex flex-wrap items-center gap-3 rounded-lg border border-line bg-surface-2 p-3">
              {dismissalPhotoUrl
                ? <img src={dismissalPhotoUrl} alt={`Photo of ${dismissalPreview.preview.studentName}`} className="h-16 w-16 rounded-lg object-cover" />
                : <span aria-label={dismissalPhoto.isPending ? `Loading photo for ${dismissalPreview.preview.studentName}` : dismissalPhoto.isError ? `Photo unavailable for ${dismissalPreview.preview.studentName}` : `No photo for ${dismissalPreview.preview.studentName}`} className="flex h-16 w-16 shrink-0 items-center justify-center rounded-lg bg-brand-soft text-sm font-semibold text-brand">
                  {dismissalPreview.preview.studentName.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]).join('') || '?'}
                </span>}
              <div className="min-w-40 flex-1">
                <p className="font-medium text-ink">{dismissalPreview.preview.studentName}</p>
                <p className="text-xs text-ink-3">
                  {dismissalPreview.preview.admissionNumber}
                  {dismissalPreview.preview.className ? ` · ${dismissalPreview.preview.className}` : ''}
                  {dismissalPreview.preview.classSectionName ? ` · ${dismissalPreview.preview.classSectionName}` : ''}
                  {dismissalPreview.preview.branchName ? ` · ${dismissalPreview.preview.branchName}` : ''}
                </p>
                <p role="status" className={`mt-1 text-sm font-semibold ${dismissalPreview.preview.decision.allowed ? 'text-ok' : 'text-danger'}`}>
                  {dismissalPreview.preview.decision.allowed ? 'ALLOWED TO LEAVE' : 'NOT ALLOWED TO LEAVE'}
                </p>
                <p className="mt-1 text-sm text-ink-2">{dismissalPreview.preview.decision.explanation}</p>
                {!dismissalPreview.preview.currentlyOnCampus && <p className="mt-1 text-xs text-ink-3">Not currently on campus.</p>}
              </div>
              {canConfirmDismissal && <Button
                variant="secondary"
                onClick={() => { setDismissalConfirmError(''); setDismissalConfirmOpen(true) }}
              >Review and confirm dismissal</Button>}
              {!dismissalPreview.preview.currentlyOnCampus && has('GATE_ARRIVAL_RECORD') && <Button
                loading={recordArrival.isPending}
                onClick={() => recordArrival.mutate({ studentProfileId: dismissalPreview.preview.studentProfileId, method: 'CARD' }, {
                  onSuccess: () => setDismissalPreview(null),
                })}
              >Record arrival</Button>}
            </div>}
            {cardScanResult && <div className="mt-4 flex flex-wrap items-center gap-3 rounded-lg border border-line bg-surface-2 p-3">
              <CampusStudentPhoto studentId={cardScanResult.studentProfileId} name={`${cardScanResult.firstName} ${cardScanResult.lastName}`} enabled={has('GATE_CAMPUS_VIEW')} />
              <div className="min-w-40 flex-1"><p className="font-medium text-ink">{cardScanResult.firstName} {cardScanResult.lastName}</p><p className="text-xs text-ink-3">{cardScanResult.admissionNumber}{cardScanResult.classSectionName ? ` · ${cardScanResult.classSectionName}` : ''}{cardScanResult.branchName ? ` · ${cardScanResult.branchName}` : ''}</p><p className="mt-1 text-xs text-ink-2">{cardScanResult.currentlyOnCampus ? 'Currently on campus' : 'Not currently on campus'}</p></div>
              {!cardScanResult.currentlyOnCampus && has('GATE_ARRIVAL_RECORD') && <Button loading={recordArrival.isPending} onClick={() => recordArrival.mutate({ studentProfileId: cardScanResult.studentProfileId, method: 'CARD' }, { onSuccess: () => setCardScanResult((current) => current ? { ...current, currentlyOnCampus: true } : current) })}>Record arrival</Button>}
              {cardScanResult.currentlyOnCampus && has('PICKUP_VERIFY') && <div className="flex flex-wrap items-center gap-2">
                <p role="status" className="max-w-md text-xs text-warn">A student ID card identifies the student but cannot release them. Use verified pickup when the server requires a collector.</p>
                <Button variant="secondary" onClick={() => handleDeparture(cardScanResult.studentProfileId, `${cardScanResult.firstName} ${cardScanResult.lastName}`)}>Check pickup policy</Button>
              </div>}
            </div>}
          </Card>}
          {has('PICKUP_VERIFY') && !departurePickupStudent && <Card className="p-5">
            <h3 className="text-sm font-semibold text-ink">Verify pickup credential</h3>
            <p className="mt-0.5 text-xs text-ink-3">Scan or enter the pickup credential presented by the parent or collector. Do not save or share the one-time secret.</p>
            {!has('GATE_ARRIVAL_RECORD') && !has('GATE_DEPARTURE_RECORD') && <HidScanInput
              key={`pickup-${branchId}`}
              id="gate-pickup-hid-scan"
              label="USB/Bluetooth pickup QR scanner"
              coordinator={scanCoordinator}
              enabled={!cameraActive}
              onScan={async (result) => {
                if (!await scanHandlerRef.current(result.payload)) throw new Error('Scan could not be processed')
              }}
              onError={() => setPickupQrError('The pickup QR could not be processed. Check the code and retry.')}
            />}
            <div className="mt-4 flex flex-wrap items-end gap-3">
              <Button variant="secondary" onClick={() => {
                if (cameraActive) { if (cameraMode === 'pickup') setCameraActive(false) }
                else void startCamera('pickup')
              }}>{cameraActive && cameraMode === 'pickup' ? 'Stop camera' : 'Scan with camera'}</Button>
              <Field id="pickup-qr-payload" label="Scanned QR payload">{(a) => <Input {...a} name="gate-pickup-qr-payload" autoComplete="new-password" placeholder="PICKUP:<code>:<secret>" value={pickupQrPayload} onChange={(e) => { setPickupQrPayload(e.target.value); setPickupQrError('') }} />}</Field>
              <Button variant="secondary" disabled={!pickupQrPayload} onClick={() => loadPickupQrPayload(pickupQrPayload)}>Load scanned credential</Button>
            </div>
            {cameraActive && cameraMode === 'pickup' && <video ref={cameraVideo} autoPlay muted playsInline aria-label="Pickup QR camera preview" className="mt-3 max-h-72 w-full rounded-lg bg-black object-contain" />}
            {cameraMessage && <p role="status" className="mt-2 text-sm text-ink-2">{cameraMessage}</p>}
            {pickupQrError && <p role="alert" className="mt-2 text-sm text-danger">{pickupQrError}</p>}
            <div className="mt-4 grid gap-3 sm:grid-cols-2">
              <Field id="pickup-credential-id" label="Pickup code">{(a) => <Input {...a} name="gate-pickup-reference" autoComplete="new-password" value={credentialId} onChange={(e) => { setCredentialId(e.target.value); setVerifiedCredential(null) }} />}</Field>
              <Field id="pickup-credential-secret" label="One-time secret">{(a) => <div className="flex gap-2"><Input {...a} name="gate-pickup-secret" type={showCredentialSecret ? 'text' : 'password'} autoComplete="new-password" value={credentialSecret} onChange={(e) => { setCredentialSecret(e.target.value); setVerifiedCredential(null) }} /><Button type="button" variant="secondary" size="sm" aria-label={showCredentialSecret ? 'Hide one-time secret' : 'Show one-time secret'} onClick={() => setShowCredentialSecret((visible) => !visible)}>{showCredentialSecret ? <EyeOff aria-hidden="true" /> : <Eye aria-hidden="true" />}</Button></div>}</Field>
            </div>
            <Button className="mt-4" loading={verifyPickup.isPending} disabled={!credentialId || !credentialSecret} onClick={verifyPickupCredential}>Verify credential</Button>
            {verifiedCredential && verifiedCredential.status !== 'VALID' && <p role="alert" className="mt-3 text-sm text-danger">NOT ALLOWED TO PICKUP. {verifiedCredential.status === 'EXPIRED' ? 'This pickup authorization has expired.' : verifiedCredential.status === 'CANCELLED' ? 'This pickup authorization was cancelled.' : verifiedCredential.status === 'ALREADY_USED' ? 'This pickup credential has already been used.' : 'Invalid pickup credential. Check the code and secret.'}</p>}
            {verifiedCredential?.status === 'VALID' && (
              <div className="mt-4 rounded-md border border-line p-4">
                <p role="status" className="text-sm font-semibold text-ok">ALLOWED TO PICKUP</p>
                {studentPhotoUrl
                  ? <img src={studentPhotoUrl} alt={`Photo of ${verifiedCredential.studentName ?? 'student'}`} className="mt-3 h-24 w-24 rounded-lg object-cover" />
                  : <p role="status" className="mt-3 text-sm text-warn">{studentPhotoPending ? 'Loading the student profile photo…' : studentPhotoError ? 'The student profile photo is unavailable.' : 'No student profile photo is on file.'}</p>}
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
            {verifyPickup.isError && <p role="alert" className="mt-3 text-sm text-danger">NOT ALLOWED TO PICKUP. Credential could not be verified. Check it and try again.</p>}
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
      <Modal
        open={!!studentCardDepartureStudent && !dismissalConfirmOpen}
        onOpenChange={(open) => {
          if (!open && !previewDismissal.isPending && !scanStudentCard.isPending) {
            setStudentCardDepartureStudent(null)
            setScanToken('')
            setScanTokenError('')
            setDismissalPreview(null)
            setCameraActive(false)
            dismissalPhoto.reset()
          }
        }}
        title="Depart student"
        description={studentCardDepartureStudent
          ? `Scan ${studentCardDepartureStudent.name}'s school ID card or enter the QR code to review departure.`
          : undefined}
        size="md"
        dismissible={!previewDismissal.isPending && !scanStudentCard.isPending}
        footer={<Button
          variant="secondary"
          disabled={previewDismissal.isPending || scanStudentCard.isPending}
          onClick={() => {
            setStudentCardDepartureStudent(null)
            setScanToken('')
            setScanTokenError('')
            setDismissalPreview(null)
            setCameraActive(false)
            dismissalPhoto.reset()
          }}
        >Cancel</Button>}
      >
        {studentCardDepartureStudent && <div className="space-y-4">
          <div className="flex flex-wrap items-end gap-3">
            <Button
              variant="secondary"
              onClick={() => cameraActive && cameraMode === 'arrival'
                ? setCameraActive(false)
                : void startCamera('arrival')}
            >{cameraActive && cameraMode === 'arrival' ? 'Stop camera' : 'Scan with camera'}</Button>
            <Field id="dashboard-departure-card-qr" label="Student ID card QR">
              {(aria) => <Input
                {...aria}
                type="text"
                name="gate-dashboard-departure-card-payload"
                autoComplete="new-password"
                autoCapitalize="off"
                spellCheck={false}
                placeholder="SCHOOL-OS-ID:<card code>"
                value={scanToken}
                onChange={(event) => {
                  setScanToken(event.target.value)
                  setScanTokenError('')
                  setDismissalPreview(null)
                }}
              />}
            </Field>
            <Button
              variant="secondary"
              loading={previewDismissal.isPending || scanStudentCard.isPending}
              disabled={!scanToken.trim()}
              onClick={() => void submitScanPayload(scanToken, 'unknown')}
            >Check student ID</Button>
          </div>
          {cameraActive && cameraMode === 'arrival' && <video
            ref={cameraVideo}
            autoPlay
            muted
            playsInline
            aria-label="Student ID card QR camera preview"
            className="max-h-72 w-full rounded-lg bg-black object-contain"
          />}
          {cameraMode === 'arrival' && cameraMessage && <p role="status" className="text-sm text-ink-2">{cameraMessage}</p>}
          {scanTokenError && <p role="alert" className="text-sm text-danger">{scanTokenError}</p>}
          {dismissalPreview && <div className="rounded-lg border border-line bg-surface-2 p-3">
            <p className="font-medium text-ink">{dismissalPreview.preview.studentName}</p>
            <p className="text-xs text-ink-3">{dismissalPreview.preview.admissionNumber}</p>
            <p role="status" className={`mt-2 text-sm font-semibold ${dismissalPreview.preview.decision.allowed ? 'text-ok' : 'text-danger'}`}>
              {dismissalPreview.preview.decision.allowed ? 'ALLOWED TO LEAVE' : 'NOT ALLOWED TO LEAVE'}
            </p>
            <p className="mt-1 text-sm text-ink-2">{dismissalPreview.preview.decision.explanation}</p>
            {!dismissalPreview.preview.currentlyOnCampus && <p className="mt-1 text-xs text-ink-3">Not currently on campus.</p>}
            {canConfirmDismissal && <Button
              className="mt-3"
              variant="secondary"
              onClick={() => {
                setDismissalConfirmError('')
                setDismissalConfirmOpen(true)
              }}
            >Review departure</Button>}
          </div>}
        </div>}
      </Modal>
      <Modal
        open={!!departurePickupStudent}
        onOpenChange={(open) => {
          if (!open) {
            setDeparturePickupStudent(null)
            setCredentialId('')
            setCredentialSecret('')
            setVerifiedCredential(null)
          }
        }}
        title="Verify pickup before departure"
        description={departurePickupStudent ? `Verify the pickup credential for ${departurePickupStudent.name}, then review the student and collector before release.` : undefined}
        size="md"
        dismissible={!verifyPickup.isPending && !releasePickup.isPending}
        footer={<Button variant="secondary" disabled={verifyPickup.isPending || releasePickup.isPending} onClick={() => {
          setDeparturePickupStudent(null)
          setCredentialId('')
          setCredentialSecret('')
          setVerifiedCredential(null)
        }}>Cancel</Button>}
      >
        {departurePickupStudent && <>
          <div className="mb-4 rounded-lg border border-line bg-surface-2 p-3">
            <p className="text-sm font-medium text-ink">Student to release</p>
            <p className="mt-1 text-sm text-ink-2">{departurePickupStudent.name}</p>
            <p className="mt-2 text-xs text-ink-3">A student ID or QR is only an identifier. Departure requires a valid pickup credential and explicit staff confirmation.</p>
          </div>
          <div className="grid gap-3 sm:grid-cols-2">
            <Field id="departure-pickup-code" label="Pickup code">{(a) => <Input {...a} name="gate-departure-pickup-reference" autoComplete="new-password" value={credentialId} onChange={(e) => { setCredentialId(e.target.value); setVerifiedCredential(null) }} />}</Field>
            <Field id="departure-pickup-secret" label="One-time secret">{(a) => <div className="flex gap-2"><Input {...a} name="gate-departure-pickup-secret" type={showCredentialSecret ? 'text' : 'password'} autoComplete="new-password" value={credentialSecret} onChange={(e) => { setCredentialSecret(e.target.value); setVerifiedCredential(null) }} /><Button type="button" variant="secondary" size="sm" aria-label={showCredentialSecret ? 'Hide one-time secret' : 'Show one-time secret'} onClick={() => setShowCredentialSecret((visible) => !visible)}>{showCredentialSecret ? <EyeOff aria-hidden="true" /> : <Eye aria-hidden="true" />}</Button></div>}</Field>
          </div>
          <Button className="mt-4" loading={verifyPickup.isPending} disabled={!credentialId || !credentialSecret} onClick={verifyPickupCredential}>Verify pickup credential</Button>
          {verifyPickup.isError && <p role="alert" className="mt-3 text-sm text-danger">NOT ALLOWED TO PICKUP. Credential could not be verified. Check the code and secret.</p>}
          {verifiedCredential && verifiedCredential.status !== 'VALID' && <p role="alert" className="mt-3 text-sm text-danger">NOT ALLOWED TO PICKUP. {verifiedCredential.status === 'EXPIRED' ? 'This pickup authorization has expired.' : verifiedCredential.status === 'CANCELLED' ? 'This pickup authorization was cancelled.' : verifiedCredential.status === 'ALREADY_USED' ? 'This pickup credential has already been used.' : 'Invalid pickup credential. Check the code and secret.'}</p>}
          {verifiedCredential?.status === 'VALID' && !verifiedDepartureCredentialMatches && <p role="alert" className="mt-3 text-sm text-danger">NOT ALLOWED TO PICKUP. This credential is for a different student. It cannot authorize departure for {departurePickupStudent.name}.</p>}
          {verifiedCredential?.status === 'VALID' && verifiedDepartureCredentialMatches && (
            <div className="mt-4 rounded-lg border border-line p-4">
              <p role="status" className="text-sm font-semibold text-ok">ALLOWED TO PICKUP</p>
              {studentPhotoUrl
                ? <img src={studentPhotoUrl} alt={`Photo of ${verifiedCredential.studentName ?? 'student'}`} className="mt-3 h-28 w-28 rounded-lg object-cover" />
                : <p role="status" className="mt-3 text-sm text-warn">{studentPhotoPending || verifiedPickupPhoto.isPending ? 'Loading the student profile photo…' : studentPhotoError || verifiedPickupPhoto.isError ? 'The student profile photo is unavailable.' : 'No student profile photo is on file.'}</p>}
              <p className="mt-2 text-sm text-ink">Student: {verifiedCredential.studentName ?? 'Unknown'}{verifiedCredential.admissionNumber ? ` (${verifiedCredential.admissionNumber})` : ''}</p>
              {verifiedCredential.classSectionName && <p className="mt-1 text-sm text-ink-2">Class: {verifiedCredential.classSectionName}</p>}
              <p className="mt-1 text-sm text-ink">Authorized collector: {verifiedCredential.collectorName ?? 'Not specified'}{verifiedCredential.collectorRelationship ? ` (${verifiedCredential.collectorRelationship})` : ''}</p>
              <p className="mt-2 text-xs text-ink-3">Compare the student's photo and the collector's identity in person before releasing.</p>
              <div className="mt-3 grid gap-3 sm:grid-cols-2">
                <Field id="departure-pickup-collector-name" label="Collector name">{(a) => <Input {...a} value={collectorName} onChange={(e) => setCollectorName(e.target.value)} />}</Field>
                <Field id="departure-pickup-collector-check" label="Verification performed">{(a) => <Input {...a} value={collectorVerificationMethod} onChange={(e) => setCollectorVerificationMethod(e.target.value)} />}</Field>
              </div>
              {has('PICKUP_RELEASE') && <Button className="mt-4" loading={releasePickup.isPending} disabled={!verifiedDepartureCredentialMatches || !verifiedCredential.authorizedCollectorId || !collectorName || !collectorVerificationMethod} onClick={() => setReleaseConfirm(true)}>Review release</Button>}
            </div>
          )}
        </>}
      </Modal>
      <Modal
        open={dismissalConfirmOpen && !!dismissalPreview}
        onOpenChange={(open) => {
          if (!confirmDismissal.isPending) setDismissalConfirmOpen(open)
        }}
        title="Confirm student dismissal?"
        description="Review the student and dismissal decision. The server will revalidate the active card and current eligibility when you confirm."
        size="md"
        dismissible={!confirmDismissal.isPending}
        footer={<>
          <Button variant="secondary" disabled={confirmDismissal.isPending} onClick={() => setDismissalConfirmOpen(false)}>Cancel</Button>
          <Button
            loading={confirmDismissal.isPending}
            disabled={!canConfirmDismissal}
            onClick={async () => {
              if (!canConfirmDismissal || !dismissalPreview) return
              setDismissalConfirmError('')
              try {
                await confirmDismissal.mutateAsync({ token: dismissalPreview.token })
                setDismissalConfirmOpen(false)
                setDismissalPreview(null)
                setStudentCardDepartureStudent(null)
                dismissalPhoto.reset()
              } catch {
                setDismissalConfirmError('Dismissal could not be recorded. The student remains on campus; scan the card and retry.')
              }
            }}
          >Confirm dismissal</Button>
        </>}
      >
        {dismissalPreview && <div className="space-y-3">
          <div className="flex items-center gap-3 rounded-lg border border-line bg-surface-2 p-3">
            {dismissalPhotoUrl
              ? <img src={dismissalPhotoUrl} alt={`Photo of ${dismissalPreview.preview.studentName}`} className="h-16 w-16 rounded-lg object-cover" />
              : <span aria-label={dismissalPhoto.isPending ? `Loading photo for ${dismissalPreview.preview.studentName}` : dismissalPhoto.isError ? `Photo unavailable for ${dismissalPreview.preview.studentName}` : `No photo for ${dismissalPreview.preview.studentName}`} className="flex h-16 w-16 shrink-0 items-center justify-center rounded-lg bg-brand-soft text-sm font-semibold text-brand">
                {dismissalPreview.preview.studentName.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]).join('') || '?'}
              </span>}
            <div>
              <p className="font-semibold text-ink">{dismissalPreview.preview.studentName}</p>
              <p className="text-sm text-ink-2">{dismissalPreview.preview.admissionNumber}</p>
              <p className="text-xs text-ink-3">{[dismissalPreview.preview.className, dismissalPreview.preview.classSectionName, dismissalPreview.preview.branchName].filter(Boolean).join(' · ')}</p>
            </div>
          </div>
          <p className={`text-sm font-semibold ${dismissalPreview.preview.decision.allowed ? 'text-ok' : 'text-danger'}`}>
            {dismissalPreview.preview.decision.allowed ? 'ALLOWED TO LEAVE' : 'NOT ALLOWED TO LEAVE'}
          </p>
          <p className="text-sm text-ink-2">{dismissalPreview.preview.decision.explanation}</p>
          {dismissalConfirmError && <p role="alert" className="text-sm text-danger">{dismissalConfirmError}</p>}
        </div>}
      </Modal>
      <Modal
        open={!!manualDepartureStudent}
        onOpenChange={(open) => {
          if (!confirmManualDeparture.isPending && !open) setManualDepartureStudent(null)
        }}
        title="Depart without student ID"
        description="Use this only when the student has lost their ID or has not received one. A reason is required, and the server will check pickup policy again before recording departure."
        size="md"
        dismissible={!confirmManualDeparture.isPending}
        footer={<>
          <Button
            variant="secondary"
            disabled={confirmManualDeparture.isPending}
            onClick={() => setManualDepartureStudent(null)}
          >Cancel</Button>
          <Button
            loading={confirmManualDeparture.isPending}
            disabled={!manualDepartureStudent || !manualDepartureReason.trim()}
            onClick={async () => {
              if (!manualDepartureStudent || !manualDepartureReason.trim()) return
              setManualDepartureError('')
              try {
                await confirmManualDeparture.mutateAsync({
                  studentProfileId: manualDepartureStudent.id,
                  reason: manualDepartureReason.trim(),
                })
                setManualDepartureStudent(null)
                setManualDepartureReason('')
              } catch {
                setManualDepartureError('Manual departure could not be recorded. The student remains on campus; review the policy and try again.')
              }
            }}
          >Confirm departure</Button>
        </>}
      >
        {manualDepartureStudent && <div className="space-y-3">
          <p className="font-medium text-ink">{manualDepartureStudent.name}</p>
          <Field id="manual-departure-reason" label="Reason for departure without ID" required>
            {(aria) => (
              <Textarea
                {...aria}
                maxLength={2000}
                value={manualDepartureReason}
                onChange={(event) => setManualDepartureReason(event.target.value)}
              />
            )}
          </Field>
          {manualDepartureError && <p role="alert" className="text-sm text-danger">{manualDepartureError}</p>}
        </div>}
      </Modal>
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
        setDeparturePickupStudent(null)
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


function CampusStudentPhoto({ studentId, name, enabled = true }: { studentId: string; name: string; enabled?: boolean }) {
  const photo = useGetGateCampusPhoto(studentId, !!studentId && enabled)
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
