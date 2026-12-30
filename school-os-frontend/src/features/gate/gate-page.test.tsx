import { act, fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ScanCoordinator } from '@/lib/scanning/scan-coordinator'
import { GatePage } from './gate-page'

vi.mock('./dismissal-policy-settings', () => ({
  DismissalPolicySettings: ({ branchId }: { branchId: string }) => (
    <div data-testid="dismissal-policy-settings">Dismissal policies for {branchId}</div>
  ),
}))

const mocks = vi.hoisted(() => ({
  permissions: ['GATE_ARRIVAL_RECORD'],
  onCampusStudents: [] as Array<{
    studentProfileId: string
    pickupVerificationRequired: boolean
    effectivePickupRequired?: boolean
    ordinaryReleaseBlocked?: boolean
    policyEvaluationAvailable?: boolean
    policyExplanation?: string
    firstName?: string
    lastName?: string
    admissionNumber?: string
  }>,
  scanCard: vi.fn(),
  previewDismissal: vi.fn(),
  confirmDismissal: vi.fn(),
  manualDeparture: vi.fn(),
  dismissalPhoto: vi.fn(),
  recordArrival: vi.fn(),
  recordDeparture: vi.fn(),
  verifyPickup: vi.fn(),
  releasePickup: vi.fn(),
  campusPhoto: vi.fn(),
  verifiedPickupPhoto: vi.fn(),
  pickupPhotoRequested: false,
  photoData: undefined as Blob | undefined,
  dismissalPhotoData: undefined as Blob | undefined,
  gateSettings: {
    pickupCredentialCodeLength: 6,
    pickupCredentialSecretLength: 6,
  },
  dismissalPolicy: {
    branchId: 'branch-1',
    branchName: 'North Campus',
    timeZone: 'Africa/Nairobi',
    pickupVerificationRequired: false,
    selfDismissalEnabled: false,
    parentManagementEnabled: false,
    schoolManagementEnabled: false,
    eligibleClassIds: [] as string[],
    eligibleClasses: [] as Array<{ classId: string; className: string }>,
    windows: [{ dayOfWeek: 1, startTime: '15:00:00', endTime: '17:00:00' }],
  },
  updateDismissalPolicy: vi.fn(),
  updateGateSettings: vi.fn(),
}))

vi.mock('@/hooks/use-debounced', () => ({ useDebounced: (value: string) => value }))
vi.mock('@/features/academics/options', () => ({
  useSectionOptions: () => ({ options: [], sections: [], loading: false, error: null, refetch: vi.fn() }),
}))
vi.mock('@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller', () => ({
  useListClasses: () => ({ data: [{ id: 'class-1', name: 'Class 1', isActive: true }], isPending: false, isError: false, refetch: vi.fn() }),
}))
vi.mock('@/app/workspace', () => ({ useBranches: () => ({ active: { id: 'branch-1' } }) }))
vi.mock('@/features/settings/brand-context', () => ({ useLocale: () => ({ date: (value: string) => value }) }))
vi.mock('@/lib/permissions/use-permissions', () => ({
  usePermissions: () => ({ has: (permission: string) => mocks.permissions.includes(permission) }),
}))
vi.mock('@/lib/api/student-id-cards', () => ({
  useScanStudentIdCard: () => ({ mutateAsync: mocks.scanCard }),
}))
vi.mock('@/lib/api/gate', () => {
  const query = () => ({ data: undefined, isPending: false, isError: false, error: null, refetch: vi.fn() })
  return {
    useListGateCampus: () => ({ ...query(), data: mocks.onCampusStudents }),
    useGetGateDashboard: () => ({
      data: { currentlyOnCampus: mocks.onCampusStudents.length, currentlyOnCampusStudents: mocks.onCampusStudents },
      isPending: false,
      isError: false,
      error: null,
      refetch: vi.fn(),
    }),
    useGetGateActivity: query,
    useGetLateArrivals: query,
    useGetGateSettings: () => ({ ...query(), data: mocks.gateSettings }),
    useGetGatePickupReport: query,
    useGetGateReconciliation: query,
    useGetGateCampusPhoto: (studentId: string, enabled: boolean) => {
      mocks.campusPhoto(studentId, enabled)
      return { ...query(), data: enabled ? mocks.photoData : undefined }
    },
    usePreviewGateDismissal: () => ({ mutateAsync: mocks.previewDismissal, reset: vi.fn(), isPending: false }),
    useConfirmGateDismissal: () => ({ mutateAsync: mocks.confirmDismissal, reset: vi.fn(), isPending: false, isSuccess: false }),
    useConfirmManualGateDeparture: () => ({
      mutateAsync: mocks.manualDeparture,
      reset: vi.fn(),
      isPending: false,
      isSuccess: false,
    }),
    useGetGateDismissalStudentPhoto: () => ({
      mutate: mocks.dismissalPhoto,
      reset: vi.fn(),
      isPending: false,
      isError: false,
      data: mocks.dismissalPhotoData,
    }),
    useGetGateDismissalPolicy: () => ({ ...query(), data: mocks.dismissalPolicy }),
    useUpdateGateDismissalPolicy: () => ({ mutateAsync: mocks.updateDismissalPolicy, isPending: false }),
    useGetVerifiedPickupStudentPhoto: () => ({
      mutate: (data: { credentialId: string; secret: string }) => {
        mocks.verifiedPickupPhoto(data)
        mocks.pickupPhotoRequested = true
      },
      reset: () => { mocks.pickupPhotoRequested = false },
      isPending: false,
      isError: false,
      data: mocks.pickupPhotoRequested ? mocks.photoData : undefined,
    }),
    useUpdateGateSettings: () => ({ reset: vi.fn(), mutate: mocks.updateGateSettings, mutateAsync: vi.fn(), isPending: false }),
    useRecordGateArrival: () => ({
      mutate: mocks.recordArrival,
      mutateAsync: mocks.recordArrival,
      isPending: false,
    }),
    useVerifyPickupCredential: () => ({
      mutate: (data: { credentialId: string; secret: string }, options?: { onSuccess?: (credential: unknown) => void }) => {
        const result = mocks.verifyPickup(data, options)
        void Promise.resolve(result).then((credential) => options?.onSuccess?.(credential))
      },
      mutateAsync: mocks.verifyPickup,
      isPending: false,
    }),
    useReleasePickup: () => ({ mutate: mocks.releasePickup, mutateAsync: mocks.releasePickup, isPending: false }),
    useExceptionalReleasePickup: () => ({ mutateAsync: vi.fn(), isPending: false }),
    getGateActivity: vi.fn(),
    getGatePickupReport: vi.fn(),
  }
})

vi.mock('@/components/ui/controls', () => ({
  Tabs: ({ tabs, value, onChange }: { tabs: Array<{ value: string; label: string }>; value: string; onChange: (value: string) => void }) => (
    <div role="tablist">{tabs.map((tab) => <button key={tab.value} role="tab" aria-selected={value === tab.value} onClick={() => onChange(tab.value)}>{tab.label}</button>)}</div>
  ),
  Select: () => null,
  Switch: ({ checked, onCheckedChange, label }: { checked: boolean; onCheckedChange: (value: boolean) => void; label: string }) => (
    <button type="button" role="switch" aria-label={label} aria-checked={checked} onClick={() => onCheckedChange(!checked)} />
  ),
}))
vi.mock('@/features/shared/student-picker', () => ({
  StudentPicker: ({ id, value, onChange, excludeStudentIds }: { id?: string; value: string; onChange: (id: string, label: string) => void; excludeStudentIds?: ReadonlySet<string> }) => {
    const options = [
      { id: 'student-on-campus', label: 'On-campus student' },
      { id: 'student-not-arrived', label: 'Student not yet arrived' },
    ].filter((option) => !excludeStudentIds?.has(option.id))
    return (
      <div data-testid={`student-picker-${id}`} data-value={value} data-excluded-ids={[...(excludeStudentIds ?? [])].join(',')}>
        {options.map((option) => <button key={option.id} type="button" onClick={() => onChange(option.id, option.label)}>{option.label}</button>)}
      </div>
    )
  },
}))

function setupCamera(detect: (video: HTMLVideoElement) => Promise<Array<{ rawValue: string }>>) {
  const track = { stop: vi.fn() }
  const stream = { getTracks: () => [track] } as unknown as MediaStream
  const getUserMedia = vi.fn().mockResolvedValue(stream)
  const detector = vi.fn(detect)
  Object.defineProperty(window, 'isSecureContext', { configurable: true, value: true })
  Object.defineProperty(navigator, 'mediaDevices', {
    configurable: true,
    value: { getUserMedia },
  })
  Object.defineProperty(window, 'BarcodeDetector', {
    configurable: true,
    value: class {
      detect(video: HTMLVideoElement) {
        return detector(video)
      }
    },
  })
  const play = vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
  Object.defineProperty(HTMLMediaElement.prototype, 'readyState', {
    configurable: true,
    get: () => HTMLMediaElement.HAVE_CURRENT_DATA,
  })
  return { track, stream, getUserMedia, detector, play }
}

describe('GatePage shared scanner input', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mocks.permissions = ['GATE_ARRIVAL_RECORD']
    mocks.onCampusStudents = [{
      studentProfileId: 'student-on-campus',
      pickupVerificationRequired: true,
      effectivePickupRequired: false,
      ordinaryReleaseBlocked: false,
      policyEvaluationAvailable: true,
    }]
    mocks.photoData = undefined
    mocks.dismissalPhotoData = undefined
    mocks.pickupPhotoRequested = false
    mocks.gateSettings = { pickupCredentialCodeLength: 6, pickupCredentialSecretLength: 6 }
    mocks.updateGateSettings.mockClear()
    mocks.scanCard.mockResolvedValue({
      studentProfileId: 'student-1',
      firstName: 'Ada',
      lastName: 'Learner',
      admissionNumber: 'A-1',
      currentlyOnCampus: false,
      pickupVerificationRequired: true,
    })
    mocks.previewDismissal.mockResolvedValue({
      qrType: 'STUDENT_ID',
      studentProfileId: 'student-1',
      studentName: 'Ada Learner',
      admissionNumber: 'A-1',
      branchId: 'branch-1',
      branchName: 'Main Branch',
      className: 'Class 4',
      classSectionName: 'Blue',
      profilePhotoUrl: null,
      cardVersion: 1,
      currentlyOnCampus: true,
      decision: { allowed: true, code: 'ALLOWED', explanation: 'Student is eligible to leave.' },
    })
    mocks.confirmDismissal.mockResolvedValue({})
    mocks.manualDeparture.mockResolvedValue({ recorded: true })
  })

  it('loads and saves configurable pickup credential lengths within the supported range', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_SETTINGS_MANAGE']
    render(<GatePage />)

    await user.click(screen.getByRole('tab', { name: 'Settings' }))
    expect(screen.getByTestId('dismissal-policy-settings')).toHaveTextContent('Dismissal policies for branch-1')
    const codeLength = screen.getByLabelText('Pickup code length (characters)')
    const secretLength = screen.getByLabelText('One-time secret length (digits)')
    expect(codeLength).toHaveValue(6)
    expect(codeLength).toHaveAttribute('min', '6')
    expect(codeLength).toHaveAttribute('max', '12')
    expect(secretLength).toHaveValue(6)
    expect(secretLength).toHaveAttribute('min', '6')
    expect(secretLength).toHaveAttribute('max', '12')

    fireEvent.change(codeLength, { target: { value: '9' } })
    fireEvent.change(secretLength, { target: { value: '11' } })
    await user.click(screen.getByRole('button', { name: 'Save settings' }))

    expect(mocks.updateGateSettings).toHaveBeenCalledWith(expect.objectContaining({
      pickupCredentialCodeLength: 9,
      pickupCredentialSecretLength: 11,
    }))
  })

  it('does not expose Gate settings or dismissal policy management without permission', () => {
    mocks.permissions = ['GATE_ARRIVAL_RECORD']
    render(<GatePage />)

    expect(screen.queryByRole('tab', { name: 'Settings' })).not.toBeInTheDocument()
    expect(screen.queryByTestId('dismissal-policy-settings')).not.toBeInTheDocument()
  })

  it('excludes on-campus students from the Dashboard arrival picker', () => {
    mocks.permissions = ['GATE_ARRIVAL_RECORD', 'GATE_DASHBOARD_VIEW']
    render(<GatePage />)

    expect(screen.getByTestId('student-picker-gate-arrival-student')).toHaveAttribute('data-excluded-ids', 'student-on-campus')
    expect(screen.queryByRole('button', { name: 'On-campus student' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Student not yet arrived' })).toBeInTheDocument()
  })

  it('records only a not-yet-arrived Dashboard selection and clears it after success', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_ARRIVAL_RECORD', 'GATE_DASHBOARD_VIEW']
    render(<GatePage />)

    await user.click(screen.getByRole('button', { name: 'Student not yet arrived' }))
    expect(screen.getByTestId('student-picker-gate-arrival-student')).toHaveAttribute('data-value', 'student-not-arrived')
    await user.click(screen.getByRole('button', { name: 'Record arrival' }))

    expect(mocks.recordArrival).toHaveBeenCalledWith(
      { studentProfileId: 'student-not-arrived' },
      expect.objectContaining({ onSuccess: expect.any(Function) }),
    )
    await act(async () => mocks.recordArrival.mock.calls[0][1].onSuccess())
    expect(screen.getByTestId('student-picker-gate-arrival-student')).toHaveAttribute('data-value', '')
  })

  it('opens pickup verification from Dashboard when effective student policy requires it', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_DASHBOARD_VIEW', 'GATE_DEPARTURE_RECORD', 'PICKUP_VERIFY', 'PICKUP_RELEASE']
    mocks.onCampusStudents = [{
      studentProfileId: 'student-on-campus',
      firstName: 'Ada',
      lastName: 'Learner',
      pickupVerificationRequired: false,
      effectivePickupRequired: true,
      ordinaryReleaseBlocked: false,
      policyEvaluationAvailable: true,
    }]
    mocks.verifyPickup.mockResolvedValue({
      status: 'VALID',
      studentProfileId: 'student-on-campus',
      studentName: 'Ada Learner',
      admissionNumber: 'A-1',
      collectorName: 'Grace Guardian',
      collectorRelationship: 'Parent',
      authorizedCollectorId: 'collector-1',
    })
    render(<GatePage />)

    expect(screen.queryByText('Pickup verification on')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Verify pickup and release' }))
    expect(await screen.findByRole('heading', { name: 'Verify pickup before departure' })).toBeInTheDocument()
    const code = screen.getByLabelText('Pickup code')
    const secret = screen.getByLabelText('One-time secret')
    expect(code).toHaveValue('')
    expect(code).toHaveAttribute('autocomplete', 'new-password')
    expect(code).toHaveAttribute('name', 'gate-departure-pickup-reference')
    expect(secret).toHaveValue('')
    expect(secret).toHaveAttribute('autocomplete', 'new-password')
    expect(secret).toHaveAttribute('name', 'gate-departure-pickup-secret')

    await user.type(code, 'pickup-code')
    await user.type(secret, 'one-time-secret')
    await user.click(screen.getByRole('button', { name: 'Verify pickup credential' }))
    expect(await screen.findByText('ALLOWED TO PICKUP')).toBeInTheDocument()
    expect(mocks.verifyPickup).toHaveBeenCalledWith(
      { credentialId: 'pickup-code', secret: 'one-time-secret' },
      expect.objectContaining({ onSuccess: expect.any(Function) }),
    )
    expect(mocks.campusPhoto).toHaveBeenCalledWith('student-on-campus', false)
    expect(mocks.verifiedPickupPhoto).toHaveBeenCalledWith({ credentialId: 'pickup-code', secret: 'one-time-secret' })
    expect(mocks.recordDeparture).not.toHaveBeenCalled()
    expect(screen.getByRole('button', { name: 'Review release' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Review release' }))
    await user.click(await screen.findByRole('button', { name: 'Confirm and release' }))
    expect(mocks.releasePickup).toHaveBeenCalledWith(
      expect.objectContaining({
        credentialId: 'pickup-code',
        secret: 'one-time-secret',
        collectorId: 'collector-1',
        collectorName: 'Grace Guardian',
        releaseMethod: 'PICKUP_QR',
      }),
      expect.objectContaining({ onSuccess: expect.any(Function) }),
    )
  })

  it('rejects a valid pickup credential that belongs to a different Dashboard student', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_DASHBOARD_VIEW', 'GATE_DEPARTURE_RECORD', 'PICKUP_VERIFY', 'PICKUP_RELEASE']
    mocks.onCampusStudents = [{
      studentProfileId: 'student-on-campus',
      firstName: 'Ada',
      lastName: 'Learner',
      pickupVerificationRequired: false,
      effectivePickupRequired: true,
      ordinaryReleaseBlocked: false,
      policyEvaluationAvailable: true,
    }]
    mocks.verifyPickup.mockResolvedValue({ status: 'VALID', studentProfileId: 'another-student' })
    render(<GatePage />)

    await user.click(screen.getByRole('button', { name: 'Verify pickup and release' }))
    await user.type(screen.getByLabelText('Pickup code'), 'pickup-code')
    await user.type(screen.getByLabelText('One-time secret'), 'one-time-secret')
    await user.click(screen.getByRole('button', { name: 'Verify pickup credential' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('This credential is for a different student')
    expect(screen.queryByRole('button', { name: 'Review release' })).not.toBeInTheDocument()
    expect(mocks.recordDeparture).not.toHaveBeenCalled()
    expect(mocks.releasePickup).not.toHaveBeenCalled()
  })

  it('renders the verified student photo when the pickup-photo request returns an image', async () => {
    const user = userEvent.setup()
    const originalCreateObjectUrl = Object.getOwnPropertyDescriptor(URL, 'createObjectURL')
    const originalRevokeObjectUrl = Object.getOwnPropertyDescriptor(URL, 'revokeObjectURL')
    Object.defineProperty(URL, 'createObjectURL', { configurable: true, value: () => 'blob:verified-student-photo' })
    Object.defineProperty(URL, 'revokeObjectURL', { configurable: true, value: vi.fn() })
    mocks.permissions = ['GATE_DASHBOARD_VIEW', 'GATE_DEPARTURE_RECORD', 'PICKUP_VERIFY', 'PICKUP_RELEASE']
    mocks.onCampusStudents = [{
      studentProfileId: 'student-on-campus',
      firstName: 'Ada',
      lastName: 'Learner',
      pickupVerificationRequired: false,
      effectivePickupRequired: true,
      ordinaryReleaseBlocked: false,
      policyEvaluationAvailable: true,
    }]
    mocks.photoData = new Blob(['student-photo'], { type: 'image/png' })
    mocks.verifyPickup.mockResolvedValue({
      status: 'VALID',
      studentProfileId: 'student-on-campus',
      studentName: 'Ada Learner',
      authorizedCollectorId: 'collector-1',
    })
    const view = render(<GatePage />)

    try {
      await user.click(screen.getByRole('button', { name: 'Verify pickup and release' }))
      await user.type(screen.getByLabelText('Pickup code'), 'pickup-code')
      await user.type(screen.getByLabelText('One-time secret'), 'one-time-secret')
      await user.click(screen.getByRole('button', { name: 'Verify pickup credential' }))

      const photos = await screen.findAllByAltText('Photo of Ada Learner')
      expect(photos.find((photo) => photo.className.includes('h-28'))).toHaveAttribute('src', 'blob:verified-student-photo')
    } finally {
      view.unmount()
      if (originalCreateObjectUrl) Object.defineProperty(URL, 'createObjectURL', originalCreateObjectUrl)
      else Reflect.deleteProperty(URL, 'createObjectURL')
      if (originalRevokeObjectUrl) Object.defineProperty(URL, 'revokeObjectURL', originalRevokeObjectUrl)
      else Reflect.deleteProperty(URL, 'revokeObjectURL')
    }
  })

  it('opens a student-card modal for Dashboard departure and closes both modals after confirmation', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_DASHBOARD_VIEW', 'GATE_DEPARTURE_RECORD']
    mocks.onCampusStudents = [{
      studentProfileId: 'student-on-campus',
      firstName: 'Ada',
      lastName: 'Learner',
      pickupVerificationRequired: true,
      effectivePickupRequired: false,
      ordinaryReleaseBlocked: false,
      policyEvaluationAvailable: true,
    }]
    mocks.previewDismissal.mockResolvedValue({
      qrType: 'STUDENT_ID',
      studentProfileId: 'student-on-campus',
      studentName: 'Ada Learner',
      admissionNumber: 'A-1',
      branchId: 'branch-1',
      branchName: 'Main Branch',
      className: 'Class 4',
      classSectionName: 'Blue',
      profilePhotoUrl: null,
      cardVersion: 1,
      currentlyOnCampus: true,
      decision: { allowed: true, code: 'ALLOWED', explanation: 'Student is eligible to leave.' },
    })
    render(<GatePage />)

    expect(screen.queryByText('Off (default)')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Depart' }))
    expect(await screen.findByRole('heading', { name: 'Depart student' })).toBeInTheDocument()
    const cardQr = 'SCHOOL-OS-ID:'.concat('A'.repeat(44))
    await user.type(screen.getByRole('textbox', { name: 'Student ID card QR' }), cardQr)
    await user.click(screen.getByRole('button', { name: 'Check student ID' }))

    expect(await screen.findByRole('status')).toHaveTextContent('ALLOWED TO LEAVE')
    expect(mocks.previewDismissal).toHaveBeenCalledWith('A'.repeat(44))
    await user.click(screen.getByRole('button', { name: 'Review departure' }))
    expect(await screen.findByRole('heading', { name: 'Confirm student dismissal?' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(await screen.findByRole('heading', { name: 'Depart student' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Review departure' }))
    await user.click(screen.getByRole('button', { name: 'Confirm dismissal' }))

    await waitFor(() => expect(mocks.confirmDismissal).toHaveBeenCalledWith({ token: 'A'.repeat(44) }))
    await waitFor(() => expect(screen.queryByRole('heading', { name: 'Depart student' })).not.toBeInTheDocument())
    expect(mocks.recordDeparture).not.toHaveBeenCalled()
  })

  it('rejects a Dashboard departure card that belongs to another student', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_DASHBOARD_VIEW', 'GATE_DEPARTURE_RECORD']
    mocks.onCampusStudents = [{
      studentProfileId: 'student-on-campus',
      firstName: 'Ada',
      lastName: 'Learner',
      pickupVerificationRequired: true,
      effectivePickupRequired: false,
      ordinaryReleaseBlocked: false,
      policyEvaluationAvailable: true,
    }]
    mocks.previewDismissal.mockResolvedValue({
      qrType: 'STUDENT_ID',
      studentProfileId: 'different-student',
      studentName: 'Different Student',
      admissionNumber: 'B-2',
      branchId: 'branch-1',
      branchName: 'Main Branch',
      className: 'Class 4',
      classSectionName: 'Blue',
      profilePhotoUrl: null,
      cardVersion: 1,
      currentlyOnCampus: true,
      decision: { allowed: true, code: 'ALLOWED', explanation: 'Student is eligible to leave.' },
    })
    render(<GatePage />)

    await user.click(screen.getByRole('button', { name: 'Depart' }))
    await user.type(screen.getByRole('textbox', { name: 'Student ID card QR' }), `SCHOOL-OS-ID:${'B'.repeat(44)}`)
    await user.click(screen.getByRole('button', { name: 'Check student ID' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('This card belongs to a different student')
    expect(screen.queryByRole('button', { name: 'Review departure' })).not.toBeInTheDocument()
    expect(mocks.confirmDismissal).not.toHaveBeenCalled()
    expect(mocks.recordDeparture).not.toHaveBeenCalled()
  })

  it('records an audited manual departure only after a reason is entered', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_DASHBOARD_VIEW', 'GATE_DEPARTURE_RECORD']
    mocks.onCampusStudents = [{
      studentProfileId: 'student-on-campus',
      firstName: 'Ada',
      lastName: 'Learner',
      pickupVerificationRequired: true,
      effectivePickupRequired: false,
      ordinaryReleaseBlocked: false,
      policyEvaluationAvailable: true,
    }]
    render(<GatePage />)

    await user.click(screen.getByRole('button', { name: 'Depart without ID' }))
    expect(screen.getByRole('heading', { name: 'Depart without student ID' })).toBeInTheDocument()
    const confirm = screen.getByRole('button', { name: 'Confirm departure' })
    expect(confirm).toBeDisabled()
    await user.type(screen.getByRole('textbox', { name: /Reason for departure without ID/ }), 'Student has not received an ID card.')
    expect(confirm).toBeEnabled()
    await user.click(confirm)

    await waitFor(() => expect(mocks.manualDeparture).toHaveBeenCalledWith({
      studentProfileId: 'student-on-campus',
      reason: 'Student has not received an ID card.',
    }))
    expect(mocks.recordDeparture).not.toHaveBeenCalled()
  })

  it('does not offer departure actions when school policy blocks ordinary release', () => {
    mocks.permissions = ['GATE_DASHBOARD_VIEW', 'GATE_DEPARTURE_RECORD']
    mocks.onCampusStudents = [{
      studentProfileId: 'student-on-campus',
      firstName: 'Ada',
      lastName: 'Learner',
      pickupVerificationRequired: false,
      effectivePickupRequired: false,
      ordinaryReleaseBlocked: true,
      policyEvaluationAvailable: true,
      policyExplanation: 'A school restriction blocks departure.',
    }]
    render(<GatePage />)

    expect(screen.getByText('A school restriction blocks departure.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Depart' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Verify pickup and release' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Depart without ID' })).not.toBeInTheDocument()
  })

  it('separates camera, HID, manual QR and student selection into individual tabs', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_ARRIVAL_RECORD', 'GATE_DASHBOARD_VIEW']
    render(<GatePage />)

    await user.click(screen.getByRole('tab', { name: 'Scanner & pickup' }))
    expect(screen.getByRole('button', { name: 'Scan student ID card' })).toBeInTheDocument()
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    expect(screen.getByRole('textbox', { name: 'Scanner input' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Scan student ID card' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('tab', { name: 'Enter card QR' }))
    const manualInput = screen.getByLabelText('Student ID card QR')
    expect(manualInput).toHaveValue('')
    expect(manualInput).toHaveAttribute('name', 'gate-student-card-payload')
    expect(manualInput).toHaveAttribute('autocomplete', 'new-password')
    expect(screen.queryByRole('textbox', { name: 'Scanner input' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('tab', { name: 'Select student' }))
    expect(screen.getByTestId('student-picker-gate-scanner-student')).toHaveAttribute('data-excluded-ids', 'student-on-campus')
    expect(screen.queryByRole('button', { name: 'On-campus student' })).not.toBeInTheDocument()
  })

  it('routes a camera scan through the existing student-card validation handler', async () => {
    const user = userEvent.setup()
    const { track } = setupCamera(async () => [{ rawValue: `SCHOOL-OS-ID:${'A'.repeat(44)}` }])

    render(<GatePage />)
    await user.click(screen.getByRole('button', { name: 'Scan student ID card' }))

    await waitFor(() => expect(mocks.scanCard).toHaveBeenCalledWith('A'.repeat(44)))
    expect(await screen.findByText('Ada Learner')).toBeInTheDocument()
    expect(mocks.recordArrival).not.toHaveBeenCalled()
    expect(track.stop).toHaveBeenCalled()
  })

  it('reports camera startup failure and safely retries through the camera path', async () => {
    const user = userEvent.setup()
    const camera = setupCamera(async () => [{ rawValue: `SCHOOL-OS-ID:${'K'.repeat(44)}` }])
    camera.getUserMedia.mockReset()
      .mockRejectedValueOnce(new Error('permission denied'))
      .mockResolvedValueOnce(camera.stream)
    render(<GatePage />)

    await user.click(screen.getByRole('button', { name: 'Scan student ID card' }))
    expect(await screen.findByText(/Could not start the camera\. Check browser permission/)).toBeInTheDocument()
    expect(mocks.scanCard).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Scan student ID card' }))
    await waitFor(() => expect(mocks.scanCard).toHaveBeenCalledWith('K'.repeat(44)))
    expect(camera.getUserMedia).toHaveBeenCalledTimes(2)
    await waitFor(() => expect(camera.track.stop).toHaveBeenCalledOnce())
    expect(mocks.recordArrival).not.toHaveBeenCalled()
  })

  it('cleans up a stream when preview playback fails and allows a later retry', async () => {
    const user = userEvent.setup()
    const camera = setupCamera(async () => [{ rawValue: `SCHOOL-OS-ID:${'L'.repeat(44)}` }])
    camera.play.mockRejectedValueOnce(new Error('video play failed'))
    render(<GatePage />)

    await user.click(screen.getByRole('button', { name: 'Scan student ID card' }))
    expect(await screen.findByText(/Could not start the camera/)).toBeInTheDocument()
    await waitFor(() => expect(camera.track.stop).toHaveBeenCalledOnce())
    expect(mocks.scanCard).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Scan student ID card' }))
    await waitFor(() => expect(mocks.scanCard).toHaveBeenCalledWith('L'.repeat(44)))
    expect(camera.getUserMedia).toHaveBeenCalledTimes(2)
    expect(mocks.recordArrival).not.toHaveBeenCalled()
  })

  it('stops the media stream and scheduled detection when camera scanning is stopped', async () => {
    const user = userEvent.setup()
    const camera = setupCamera(async () => [])
    const requestFrame = vi.spyOn(window, 'requestAnimationFrame').mockReturnValue(42)
    const cancelFrame = vi.spyOn(window, 'cancelAnimationFrame')
    render(<GatePage />)

    await user.click(screen.getByRole('button', { name: 'Scan student ID card' }))
    await waitFor(() => expect(camera.detector).toHaveBeenCalledOnce())
    const video = screen.getByLabelText('Student ID card QR camera preview') as HTMLVideoElement
    expect(video.srcObject).toBe(camera.stream)
    await user.click(screen.getByRole('button', { name: 'Stop camera' }))

    expect(camera.track.stop).toHaveBeenCalledOnce()
    expect(video.srcObject).toBeNull()
    expect(cancelFrame).toHaveBeenCalledWith(42)
    requestFrame.mockRestore()
    cancelFrame.mockRestore()
  })

  it('stops a late camera stream when the page unmounts during permission request', async () => {
    const user = userEvent.setup()
    const camera = setupCamera(async () => [])
    let resolveStream: ((stream: MediaStream) => void) | undefined
    camera.getUserMedia.mockReset().mockReturnValue(new Promise((resolve) => { resolveStream = resolve }))
    const view = render(<GatePage />)

    await user.click(screen.getByRole('button', { name: 'Scan student ID card' }))
    await waitFor(() => expect(camera.getUserMedia).toHaveBeenCalledOnce())
    view.unmount()
    resolveStream?.(camera.stream)

    await waitFor(() => expect(camera.track.stop).toHaveBeenCalledOnce())
    expect(camera.detector).not.toHaveBeenCalled()
    expect(mocks.scanCard).not.toHaveBeenCalled()
  })

  it('routes HID scans to the existing card handler and leaves arrival explicit', async () => {
    const user = userEvent.setup()
    render(<GatePage />)
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${'B'.repeat(44)}` } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

    await waitFor(() => expect(mocks.scanCard).toHaveBeenCalledWith('B'.repeat(44)))
    expect(await screen.findByText('Ada Learner')).toBeInTheDocument()
    expect(mocks.recordArrival).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Record arrival' }))
    expect(mocks.recordArrival).toHaveBeenCalledWith(
      { studentProfileId: 'student-1', method: 'CARD' },
      expect.objectContaining({ onSuccess: expect.any(Function) }),
    )
  })

  it('keeps duplicate suppression and accepts a rapid distinct card scan', async () => {
    const user = userEvent.setup()
    render(<GatePage />)
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))

    for (const token of ['D'.repeat(44), 'D'.repeat(44), 'E'.repeat(44)]) {
      fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${token}` } })
      fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
      if (token === 'D'.repeat(44)) {
        await waitFor(() => expect(mocks.scanCard).toHaveBeenCalledOnce())
      }
    }

    await waitFor(() => expect(mocks.scanCard).toHaveBeenCalledTimes(2))
    expect(mocks.scanCard).toHaveBeenNthCalledWith(1, 'D'.repeat(44))
    expect(mocks.scanCard).toHaveBeenNthCalledWith(2, 'E'.repeat(44))
  })

  it('keeps legacy Gate IDs as arrival references when dismissal preview permission is absent', async () => {
    const user = userEvent.setup()
    render(<GatePage />)
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: 'GATE:123e4567-e89b-12d3-a456-426614174000' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

    await waitFor(() => expect(mocks.recordArrival).toHaveBeenCalledWith({
      studentProfileId: '123e4567-e89b-12d3-a456-426614174000',
      method: 'QR',
    }))
    expect(mocks.scanCard).not.toHaveBeenCalled()
    expect(mocks.verifyPickup).not.toHaveBeenCalled()
  })

  it('previews the complete legacy Gate QR payload but never offers or confirms departure', async () => {
    const user = userEvent.setup()
    const legacyPayload = 'GATE:123e4567-e89b-12d3-a456-426614174000'
    mocks.permissions = ['GATE_DEPARTURE_RECORD']
    mocks.previewDismissal.mockResolvedValueOnce({
      qrType: 'LEGACY_STUDENT_LOOKUP',
      studentProfileId: 'student-1',
      studentName: 'Ada Learner',
      admissionNumber: 'A-1',
      branchId: 'branch-1',
      branchName: 'Main Branch',
      className: 'Class 4',
      classSectionName: 'Blue',
      profilePhotoUrl: null,
      cardVersion: 0,
      currentlyOnCampus: true,
      decision: {
        allowed: false,
        code: 'STUDENT_CARD_REQUIRED',
        explanation: 'A current student card is required for self dismissal.',
      },
    })
    render(<GatePage />)
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: legacyPayload } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

    expect(await screen.findByText('NOT ALLOWED TO LEAVE')).toBeInTheDocument()
    expect(screen.getByText('A current student card is required for self dismissal.')).toBeInTheDocument()
    expect(mocks.previewDismissal).toHaveBeenCalledWith(legacyPayload)
    expect(screen.queryByRole('button', { name: 'Review and confirm dismissal' })).not.toBeInTheDocument()
    expect(mocks.confirmDismissal).not.toHaveBeenCalled()
    expect(mocks.recordDeparture).not.toHaveBeenCalled()
  })

  it('routes legacy references to dismissal preview rather than bypassing departure eligibility', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_DEPARTURE_RECORD']
    mocks.previewDismissal.mockResolvedValueOnce({
      qrType: 'LEGACY_STUDENT_LOOKUP',
      studentProfileId: 'student-1',
      studentName: 'Ada Learner',
      admissionNumber: 'A-1',
      branchId: 'branch-1',
      branchName: 'Main Branch',
      className: 'Class 4',
      classSectionName: 'Blue',
      profilePhotoUrl: null,
      cardVersion: 0,
      currentlyOnCampus: true,
      decision: { allowed: false, code: 'STUDENT_CARD_REQUIRED', explanation: 'Current student card required.' },
    })
    render(<GatePage />)
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: 'GATE:123e4567-e89b-12d3-a456-426614174000' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

    expect(await screen.findByText('NOT ALLOWED TO LEAVE')).toBeInTheDocument()
    expect(mocks.previewDismissal).toHaveBeenCalledWith('GATE:123e4567-e89b-12d3-a456-426614174000')
    expect(mocks.recordArrival).not.toHaveBeenCalled()
    expect(mocks.scanCard).not.toHaveBeenCalled()
  })

  it('rejects invalid and backend-denied card scans without recording movement', async () => {
    const user = userEvent.setup()
    render(<GatePage />)
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))

    fireEvent.change(input, { target: { value: 'not-a-card' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    expect(await screen.findByRole('alert')).toHaveTextContent('scan could not be processed')
    expect(mocks.scanCard).not.toHaveBeenCalled()
    expect(mocks.recordArrival).not.toHaveBeenCalled()

    mocks.scanCard.mockRejectedValueOnce(new Error('forbidden'))
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${'F'.repeat(44)}` } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    expect(await screen.findByRole('alert')).toHaveTextContent('scan could not be processed')
    expect(mocks.recordArrival).not.toHaveBeenCalled()
  })

  it('keeps student-card scanning separate from pickup authorization', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_ARRIVAL_RECORD', 'PICKUP_VERIFY']
    mocks.scanCard.mockResolvedValue({
      studentProfileId: 'student-1',
      firstName: 'Ada',
      lastName: 'Learner',
      admissionNumber: 'A-1',
      currentlyOnCampus: true,
      pickupVerificationRequired: true,
    })
    render(<GatePage />)
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${'G'.repeat(44)}` } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

    expect(await screen.findByText(/student ID card identifies the student but cannot release them/)).toBeInTheDocument()
    expect(screen.getByText('Verify pickup credential')).toBeInTheDocument()
    expect(mocks.verifyPickup).not.toHaveBeenCalled()
    expect(mocks.releasePickup).not.toHaveBeenCalled()
  })

  it('previews student dismissal and requires staff confirmation before recording it', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_DEPARTURE_RECORD']
    render(<GatePage />)
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${'H'.repeat(44)}` } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })
    expect(await screen.findByText('ALLOWED TO LEAVE')).toBeInTheDocument()
    expect(screen.getByText('Student is eligible to leave.')).toBeInTheDocument()
    expect(mocks.previewDismissal).toHaveBeenCalledWith('H'.repeat(44))
    expect(mocks.scanCard).not.toHaveBeenCalled()
    expect(mocks.dismissalPhoto).toHaveBeenCalledWith('student-1')
    expect(mocks.recordDeparture).not.toHaveBeenCalled()

    await user.click(screen.getByRole('button', { name: 'Review and confirm dismissal' }))
    expect(await screen.findByRole('heading', { name: 'Confirm student dismissal?' })).toBeInTheDocument()
    expect(mocks.confirmDismissal).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Confirm dismissal' }))
    await waitFor(() => expect(mocks.confirmDismissal).toHaveBeenCalledWith({ token: 'H'.repeat(44) }))
    expect(mocks.recordDeparture).not.toHaveBeenCalled()
  })

  it('renders the private student photo returned for dismissal preview', async () => {
    const user = userEvent.setup()
    const originalCreateObjectUrl = Object.getOwnPropertyDescriptor(URL, 'createObjectURL')
    const originalRevokeObjectUrl = Object.getOwnPropertyDescriptor(URL, 'revokeObjectURL')
    Object.defineProperty(URL, 'createObjectURL', { configurable: true, value: () => 'blob:dismissal-student-photo' })
    Object.defineProperty(URL, 'revokeObjectURL', { configurable: true, value: vi.fn() })
    mocks.permissions = ['GATE_DEPARTURE_RECORD']
    mocks.dismissalPhotoData = new Blob(['student-photo'], { type: 'image/png' })
    const view = render(<GatePage />)

    try {
      await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
      const input = screen.getByRole('textbox', { name: 'Scanner input' })
      await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
      fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${'M'.repeat(44)}` } })
      fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

      expect(await screen.findByAltText('Photo of Ada Learner')).toHaveAttribute('src', 'blob:dismissal-student-photo')
      expect(screen.getByText(/Class 4\s+· Blue/)).toBeInTheDocument()
      expect(screen.getByText('Student is eligible to leave.')).toBeInTheDocument()
    } finally {
      view.unmount()
      if (originalCreateObjectUrl) Object.defineProperty(URL, 'createObjectURL', originalCreateObjectUrl)
      else Reflect.deleteProperty(URL, 'createObjectURL')
      if (originalRevokeObjectUrl) Object.defineProperty(URL, 'revokeObjectURL', originalRevokeObjectUrl)
      else Reflect.deleteProperty(URL, 'revokeObjectURL')
    }
  })

  it('shows denied dismissal decisions without offering confirmation', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_DEPARTURE_RECORD']
    mocks.previewDismissal.mockResolvedValueOnce({
      qrType: 'STUDENT_ID',
      studentProfileId: 'student-1',
      studentName: 'Ada Learner',
      admissionNumber: 'A-1',
      branchId: 'branch-1',
      branchName: 'Main Branch',
      className: 'Class 4',
      classSectionName: 'Blue',
      profilePhotoUrl: null,
      cardVersion: 1,
      currentlyOnCampus: true,
      decision: { allowed: false, code: 'SUSPENDED', explanation: 'Dismissal is suspended.' },
    })
    render(<GatePage />)
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: `SCHOOL-OS-ID:${'J'.repeat(44)}` } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

    expect(await screen.findByText('NOT ALLOWED TO LEAVE')).toBeInTheDocument()
    expect(screen.getByText('Dismissal is suspended.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Review and confirm dismissal' })).not.toBeInTheDocument()
    expect(mocks.confirmDismissal).not.toHaveBeenCalled()
  })

  it('dispatches scanned pickup QR payloads to existing code/secret verification without releasing', async () => {
    const user = userEvent.setup()
    mocks.permissions = ['GATE_ARRIVAL_RECORD', 'PICKUP_VERIFY']
    mocks.verifyPickup.mockResolvedValue({ status: 'INVALID' })
    render(<GatePage />)
    await user.click(screen.getByRole('tab', { name: 'Scanner & pickup' }))
    await user.click(screen.getByRole('tab', { name: 'USB/Bluetooth scanner' }))
    const input = screen.getByRole('textbox', { name: 'Scanner input' })
    await user.click(screen.getByRole('button', { name: 'Focus scanner input' }))
    fireEvent.change(input, { target: { value: 'PICKUP:pickup-code:one-time-secret' } })
    fireEvent.keyDown(input, { key: 'Enter', code: 'Enter' })

    expect(await screen.findByLabelText('Pickup code')).toHaveValue('pickup-code')
    expect(screen.getByLabelText('One-time secret')).toHaveValue('one-time-secret')
    expect(mocks.verifyPickup).not.toHaveBeenCalled()
    expect(mocks.releasePickup).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Verify credential' }))
    await waitFor(() => expect(mocks.verifyPickup).toHaveBeenCalledWith(
      { credentialId: 'pickup-code', secret: 'one-time-secret' },
      expect.objectContaining({ onSuccess: expect.any(Function) }),
    ))
    expect(await screen.findByText(/NOT ALLOWED TO PICKUP/)).toBeInTheDocument()
    expect(mocks.releasePickup).not.toHaveBeenCalled()
  })

  it('disposes the workflow coordinator when the Gate page unmounts', () => {
    const dispose = vi.spyOn(ScanCoordinator.prototype, 'dispose')
    const { unmount } = render(<GatePage />)
    unmount()
    expect(dispose).toHaveBeenCalledOnce()
  })
})
