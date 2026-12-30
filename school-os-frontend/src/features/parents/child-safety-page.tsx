import { useEffect, useState, type FormEvent } from 'react'
import { Check, Copy, Eye, EyeOff } from 'lucide-react'
import { useQueryClient } from '@tanstack/react-query'
import { QRCodeSVG } from 'qrcode.react'
import { useGetMyChildSummariesCrossBranch } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import type { ParentChildSummaryResponse } from '@/lib/api/generated/model'
import {
  authorizeParentPickup,
  getParentPickupCredential,
  useCancelParentPickupAuthorization,
  useGetParentGateAuthorizations,
  useGetParentGatePhoto,
  useGetParentGateSummary,
  useGetParentGateTimeline,
  type PickupAuthorizationResponse,
} from '@/lib/api/gate'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { Select, Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { ConfirmDialog } from '@/components/ui/dialog'
import { fullName } from '@/lib/format'
import { ParentPickupPreferencePanel } from './parent-pickup-preference-panel'

type SafetyTab = 'pickup' | 'preference' | 'history'

function formatTime(value?: string | null, timeZone?: string | null) {
  if (!value) return '—'
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: 'medium',
    timeStyle: 'short',
    ...(timeZone ? { timeZone } : {}),
  }).format(new Date(value))
}

function label(value?: string | null) {
  return value ? value.replaceAll('_', ' ').toLowerCase().replace(/^\w/, (letter) => letter.toUpperCase()) : '—'
}

function parentTimelineLabel(value?: string | null) {
  const labels: Record<string, string> = {
    ARRIVAL: 'Arrived at school',
    LATE_ARRIVAL: 'Arrived late',
    DEPARTURE: 'Left school',
    EXCEPTIONAL_RELEASE: 'Left school early',
    CHILD_RELEASED: 'Picked up from school',
    PICKUP_AUTHORIZATION_CREATED: 'Pickup code created',
    PICKUP_AUTHORIZATION_CANCELLED: 'Pickup code cancelled',
  }
  return value ? labels[value] ?? 'School activity' : 'School activity'
}

function parentClassificationLabel(value?: string | null) {
  const labels: Record<string, string> = {
    ON_TIME: 'On time',
    LATE: 'Late',
    EARLY_DEPARTURE: 'Left before the usual time',
  }
  return value ? labels[value] ?? '' : ''
}

export function ChildSafetyPage() {
  const queryClient = useQueryClient()
  const childrenQuery = useGetMyChildSummariesCrossBranch({ query: { retry: false } })
  const children = (childrenQuery.data ?? []) as ParentChildSummaryResponse[]
  const [selectedChildId, setSelectedChildId] = useState('')
  const [activeTab, setActiveTab] = useState<SafetyTab>('pickup')
  const child = children.find((item) => item.studentProfileId === selectedChildId) ?? children[0]
  const childId = child?.studentProfileId ?? ''
  const summary = useGetParentGateSummary(childId, !!childId)
  const timeline = useGetParentGateTimeline(childId, !!childId)
  const authorizations = useGetParentGateAuthorizations(childId, !!childId)
  const photo = useGetParentGatePhoto(childId, !!childId)
  const cancelAuthorization = useCancelParentPickupAuthorization()
  const [photoUrl, setPhotoUrl] = useState('')
  const [authorizationType, setAuthorizationType] = useState<'SELF' | 'DELEGATED'>('SELF')
  const [collectorName, setCollectorName] = useState('')
  const [collectorRelationship, setCollectorRelationship] = useState('')
  const [collectorPhone, setCollectorPhone] = useState('')
  const [validDays, setValidDays] = useState(1)
  const [authorizing, setAuthorizing] = useState(false)
  const [authorizationError, setAuthorizationError] = useState('')
  const [createdCredential, setCreatedCredential] = useState<PickupAuthorizationResponse | null>(null)
  const [createdCredentialChild, setCreatedCredentialChild] = useState('')
  const [showCreatedSecret, setShowCreatedSecret] = useState(false)
  const [viewedCredential, setViewedCredential] = useState<{
    authorizationId: string
    credentialCode: string
    credentialSecret: string
    expiresAt: string
  } | null>(null)
  const [viewingCredentialId, setViewingCredentialId] = useState('')
  const [viewCredentialError, setViewCredentialError] = useState('')
  const [showRetrievedSecret, setShowRetrievedSecret] = useState(false)
  const [copiedCredentialField, setCopiedCredentialField] = useState<'code' | 'secret' | null>(null)
  const [credentialCopyError, setCredentialCopyError] = useState('')
  const [cancelConfirmAuth, setCancelConfirmAuth] = useState<{ id: string; name: string } | null>(null)
  const view = summary.data

  useEffect(() => {
    if (!photo.data) {
      setPhotoUrl('')
      return
    }
    const url = URL.createObjectURL(photo.data)
    setPhotoUrl(url)
    return () => URL.revokeObjectURL(url)
  }, [photo.data])

  useEffect(() => {
    setCreatedCredential(null)
    setCreatedCredentialChild('')
    setShowCreatedSecret(false)
    setCopiedCredentialField(null)
    setCredentialCopyError('')
    setViewedCredential(null)
    setViewCredentialError('')
    setShowRetrievedSecret(false)
  }, [childId])

  useEffect(() => {
    if (!viewedCredential) return
    const stillAvailable = authorizations.data?.some((authorization) =>
      authorization.authorizationId === viewedCredential.authorizationId
      && authorization.status === 'ACTIVE'
      && authorization.credentialAvailable)
    if (!stillAvailable) {
      setViewedCredential(null)
      setShowRetrievedSecret(false)
    }
  }, [authorizations.data, viewedCredential])

  const submitAuthorization = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!childId) return
    setAuthorizationError('')
    setCreatedCredential(null)
    setCreatedCredentialChild('')
    setShowCreatedSecret(false)
    setCopiedCredentialField(null)
    setCredentialCopyError('')
    setAuthorizing(true)
    try {
      const created = await authorizeParentPickup(childId, {
        studentProfileId: childId,
        authorizationType,
        collectorName: authorizationType === 'DELEGATED' ? collectorName.trim() : null,
        collectorRelationship: authorizationType === 'DELEGATED' ? collectorRelationship.trim() : null,
        collectorPhone: authorizationType === 'DELEGATED' && collectorPhone.trim() ? collectorPhone.trim() : null,
        validDays,
      })
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['parent-gate', childId, 'authorizations'] }),
        queryClient.invalidateQueries({ queryKey: ['parent-gate', childId, 'timeline'] }),
      ])
      if (!created.credentialCode || !created.credentialSecret) {
        setAuthorizationError('The pickup code could not be shown. Check the pickup list before trying again.')
        return
      }
      setCreatedCredential(created)
      setCreatedCredentialChild(childId)
      setCollectorName('')
      setCollectorRelationship('')
      setCollectorPhone('')
    } catch {
      setAuthorizationError('Could not create the pickup code. Check the details and try again.')
    } finally {
      setAuthorizing(false)
    }
  }

  const copyCredentialField = async (field: 'code' | 'secret', value: string) => {
    setCredentialCopyError('')
    setCopiedCredentialField(null)
    try {
      if (!navigator.clipboard?.writeText) throw new Error('Clipboard access is unavailable.')
      await navigator.clipboard.writeText(value)
      setCopiedCredentialField(field)
    } catch {
      setCopiedCredentialField(null)
      setCredentialCopyError(`Could not copy the ${field === 'code' ? 'pickup code' : 'private code'}. Copy it manually.`)
    }
  }

  if (childrenQuery.isPending) {
    return <><PageHeader title="Child safety & pickup" description="Check your child's school status, arrange pickup, and manage pickup preferences." /><Skeleton className="h-48 w-full" /></>
  }
  if (childrenQuery.isError) {
    return <><PageHeader title="Child safety & pickup" description="Check your child's school status, arrange pickup, and manage pickup preferences." /><ErrorState error={childrenQuery.error} onRetry={() => childrenQuery.refetch()} /></>
  }

  return (
    <>
      <PageHeader title="Child safety & pickup" description="Check your child's school status, arrange pickup, and manage pickup preferences." />
      {children.length === 0 ? (
        <EmptyState title="No children connected yet" description="Please ask the school office to connect your account to your child." />
      ) : (
        <div className="space-y-4">
          {children.length > 1 && (
            <Field id="safety-child" label="Choose child to view">
              {(a) => <Select {...a} value={childId} onChange={(event) => setSelectedChildId(event.target.value)}>
                {children.map((item) => <option key={item.studentProfileId} value={item.studentProfileId ?? ''}>{fullName(item) || 'Student'}</option>)}
              </Select>}
            </Field>
          )}

          {summary.isError ? <ErrorState error={summary.error} onRetry={() => summary.refetch()} />
            : summary.isPending || !view ? <Skeleton className="h-44 w-full" /> : (
              <Card className="flex flex-wrap items-center gap-4 p-5">
                {photoUrl ? <img src={photoUrl} alt={`Photo of ${fullName(view)}`} className="h-20 w-20 rounded-full object-cover" /> : (
                  <div className="flex h-20 w-20 items-center justify-center rounded-full bg-brand-soft text-xl font-semibold text-brand" aria-hidden>
                    {(view.firstName?.[0] ?? '') + (view.lastName?.[0] ?? '')}
                  </div>
                )}
                <div className="min-w-48 flex-1">
                  <h2 className="text-lg font-semibold text-ink">{fullName(view) || 'Your child'}</h2>
                  <p className="text-sm text-ink-2">{view.admissionNumber} · {view.classSectionName ?? 'Class not available'}</p>
                </div>
                <div className="min-w-36">
                  <p className="text-xs text-ink-3">At school now</p>
                  <Badge tone={view.presenceStatus === 'INSIDE' ? 'ok' : 'neutral'}>{view.presenceStatus === 'INSIDE' ? 'At school' : 'Not at school'}</Badge>
                </div>
                <div className="min-w-40 text-sm">
                  <p><span className="text-ink-3">Arrived: </span>{formatTime(view.arrivalAt, view.branchTimezone)}</p>
                  <p><span className="text-ink-3">Left school: </span>{formatTime(view.departureAt, view.branchTimezone)}</p>
                </div>
              </Card>
            )}

          <div
            id="child-safety-panel-pickup"
            className="space-y-4"
          >
            <Tabs
              label="Child safety sections"
              value={activeTab}
              onChange={setActiveTab}
              tabs={[
                { value: 'pickup', label: 'Pickup & codes' },
                { value: 'preference', label: 'Pickup preference' },
                { value: 'history', label: 'School day & history' },
              ]}
            />
            <div
              role="tabpanel"
              id="panel-preference"
              aria-labelledby="tab-preference"
              hidden={activeTab !== 'preference'}
            >
              <ParentPickupPreferencePanel children={children} currentChildId={childId} />
            </div>
            <div
              role="tabpanel"
              id="panel-pickup"
              aria-labelledby="tab-pickup"
              className="grid gap-4 lg:grid-cols-2"
              hidden={activeTab !== 'pickup'}
            >
            <Card className="p-5">
              <h2 className="font-semibold text-ink">Arrange pickup</h2>
              <p className="mt-1 text-sm text-ink-2">Create a pickup code and share it only with the person who will collect your child. The school will confirm the pickup before your child leaves.</p>
              <form className="mt-4 space-y-3" onSubmit={submitAuthorization}>
                <Field id="pickup-type" label="Who will pick up your child?">
                  {(a) => <Select {...a} value={authorizationType} onChange={(event) => setAuthorizationType(event.target.value as 'SELF' | 'DELEGATED')}>
                    <option value="SELF">I will pick up my child</option>
                    <option value="DELEGATED">Someone else</option>
                  </Select>}
                </Field>
                {authorizationType === 'DELEGATED' && <>
                  <Field id="pickup-collector-name" label="Person's full name" required>
                    {(a) => <Input {...a} required maxLength={150} value={collectorName} onChange={(event) => setCollectorName(event.target.value)} />}
                  </Field>
                  <Field id="pickup-collector-relationship" label="How they know your child" required>
                    {(a) => <Input {...a} required maxLength={80} value={collectorRelationship} onChange={(event) => setCollectorRelationship(event.target.value)} />}
                  </Field>
                  <Field id="pickup-collector-phone" label="Phone number" hint="Optional">
                    {(a) => <Input {...a} type="tel" maxLength={40} value={collectorPhone} onChange={(event) => setCollectorPhone(event.target.value)} />}
                  </Field>
                </>}
                <Field id="pickup-valid-days" label="Pickup code valid for (days)">
                  {(a) => <Input {...a} type="number" min={1} max={30} value={validDays} onChange={(event) => setValidDays(Number(event.target.value))} />}
                </Field>
                {authorizationError && <p role="alert" className="text-sm text-danger">{authorizationError}</p>}
                <Button type="submit" loading={authorizing} disabled={!childId || validDays < 1 || validDays > 30 || (authorizationType === 'DELEGATED' && (!collectorName.trim() || !collectorRelationship.trim()))}>
                  Create pickup code
                </Button>
              </form>
              {createdCredential && createdCredentialChild === childId && (
                <div className="mt-5 rounded-lg border border-line bg-surface-2 p-4" aria-live="polite">
                  <h3 className="font-medium text-ink">Share these pickup details</h3>
                  <div className="mt-2 flex items-center gap-2">
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-medium text-ink-2">Pickup code</p>
                      <p className="break-all font-mono text-sm text-ink">{createdCredential.credentialCode}</p>
                    </div>
                    <Button type="button" variant="secondary" size="sm" aria-label="Copy pickup code" onClick={() => void copyCredentialField('code', createdCredential.credentialCode ?? '')}>
                      {copiedCredentialField === 'code' ? <Check className="h-4 w-4" aria-hidden="true" /> : <Copy className="h-4 w-4" aria-hidden="true" />}
                    </Button>
                  </div>
                  <div className="mt-2 flex items-center gap-2">
                    <div className="min-w-0 flex-1">
                      <p className="text-xs font-medium text-ink-2">Private code</p>
                      <p className="font-mono text-sm text-ink" aria-live="polite">
                        {showCreatedSecret
                          ? createdCredential.credentialSecret
                          : '•'.repeat(createdCredential.credentialSecret?.length ?? 6)}
                      </p>
                    </div>
                    <Button type="button" variant="secondary" size="sm" aria-label="Copy private code" onClick={() => void copyCredentialField('secret', createdCredential.credentialSecret ?? '')}>
                      {copiedCredentialField === 'secret' ? <Check className="h-4 w-4" aria-hidden="true" /> : <Copy className="h-4 w-4" aria-hidden="true" />}
                    </Button>
                    <Button type="button" variant="secondary" size="sm" aria-label={showCreatedSecret ? 'Hide private code' : 'Show private code'} onClick={() => setShowCreatedSecret((visible) => !visible)}>
                      {showCreatedSecret ? <EyeOff aria-hidden="true" /> : <Eye aria-hidden="true" />}
                    </Button>
                  </div>
                  {copiedCredentialField && <p role="status" className="mt-2 text-xs text-ink-2">{copiedCredentialField === 'code' ? 'Pickup code copied.' : 'Private code copied.'}</p>}
                  {credentialCopyError && <p role="alert" className="mt-2 text-xs text-danger">{credentialCopyError}</p>}
                  <div className="mt-3 inline-block rounded bg-white p-2">
                    <QRCodeSVG value={`PICKUP:${createdCredential.credentialCode}:${createdCredential.credentialSecret}`} size={180} level="M" />
                  </div>
                  <p className="mt-2 text-xs text-ink-3">Show this QR to school staff. The pickup code can be used once. You can view it again below until it expires or is used.</p>
                  <p className="mt-1 text-xs text-ink-3">This pickup code expires {formatTime(createdCredential.expiresAt, view?.branchTimezone)}.</p>
                </div>
              )}
            </Card>

            <Card className="p-5">
              <h2 className="font-semibold text-ink">Pickup codes</h2>
              {authorizations.isError ? <ErrorState error={authorizations.error} onRetry={() => authorizations.refetch()} />
                : authorizations.isPending ? <Skeleton className="mt-4 h-24 w-full" />
                  : authorizations.data?.length ? <div className="mt-3 divide-y divide-line">
                    {authorizations.data.map((authorization) => (
                      <div key={authorization.authorizationId} className="flex flex-wrap items-center gap-3 py-3">
                        <div className="min-w-40 flex-1">
                          <p className="font-medium text-ink">{authorization.collectorName}</p>
                          <p className="text-xs text-ink-3">{authorization.authorizationType === 'SELF' ? 'Parent or guardian' : authorization.collectorRelationship} · Expires {formatTime(authorization.expiresAt, view?.branchTimezone)}</p>
                        </div>
                        <Badge tone={authorization.status === 'ACTIVE' ? 'ok' : authorization.status === 'COMPLETED' ? 'brand' : 'neutral'}>{label(authorization.status)}</Badge>
                        {authorization.credentialAvailable && (
                          <Button
                            type="button"
                            variant="secondary"
                            size="sm"
                            loading={viewingCredentialId === authorization.authorizationId}
                            disabled={!!viewingCredentialId}
                            onClick={async () => {
                              if (viewedCredential?.authorizationId === authorization.authorizationId) {
                                setViewedCredential(null)
                                setShowRetrievedSecret(false)
                                return
                              }
                              if (!childId || !authorization.authorizationId) return
                              setViewingCredentialId(authorization.authorizationId)
                              setViewCredentialError('')
                              setViewedCredential(null)
                              try {
                                const credential = await getParentPickupCredential(childId, authorization.authorizationId)
                                setViewedCredential({ authorizationId: authorization.authorizationId, ...credential })
                                setShowRetrievedSecret(false)
                              } catch {
                                setViewCredentialError('This pickup code is no longer available. It may have expired, been used, or been cancelled.')
                                void authorizations.refetch()
                              } finally {
                                setViewingCredentialId('')
                              }
                            }}
                          >
                            {viewedCredential?.authorizationId === authorization.authorizationId ? 'Hide pickup code' : 'Show pickup code'}
                          </Button>
                        )}
                        {authorization.status === 'ACTIVE' && !authorization.credentialAvailable && (
                          <p className="basis-full text-xs text-ink-3">This pickup code cannot be shown. It may have expired, been used, or been created before codes could be viewed again.</p>
                        )}
                        {authorization.status === 'ACTIVE' && <Button variant="secondary" size="sm" loading={cancelAuthorization.isPending} disabled={cancelAuthorization.isPending} onClick={() => setCancelConfirmAuth({ id: authorization.authorizationId, name: authorization.collectorName })}>Cancel pickup</Button>}
                        {viewedCredential?.authorizationId === authorization.authorizationId && (
                          <div className="basis-full rounded-lg border border-line bg-surface-2 p-4">
                            <h3 className="font-medium text-ink">Pickup details</h3>
                            <div className="mt-2 flex items-center gap-2">
                              <div className="min-w-0 flex-1">
                                <p className="text-xs font-medium text-ink-2">Pickup code</p>
                                <p className="break-all font-mono text-sm text-ink">{viewedCredential.credentialCode}</p>
                              </div>
                              <Button type="button" variant="secondary" size="sm" aria-label="Copy pickup code" onClick={() => void copyCredentialField('code', viewedCredential.credentialCode)}>
                                {copiedCredentialField === 'code' ? <Check className="h-4 w-4" aria-hidden="true" /> : <Copy className="h-4 w-4" aria-hidden="true" />}
                              </Button>
                            </div>
                            <div className="mt-2 flex items-center gap-2">
                              <div className="min-w-0 flex-1">
                                <p className="text-xs font-medium text-ink-2">Private code</p>
                                <p className="font-mono text-sm text-ink" aria-live="polite">
                                  {showRetrievedSecret ? viewedCredential.credentialSecret : '•'.repeat(viewedCredential.credentialSecret.length)}
                                </p>
                              </div>
                              <Button type="button" variant="secondary" size="sm" aria-label={showRetrievedSecret ? 'Hide private code' : 'Show private code'} onClick={() => setShowRetrievedSecret((visible) => !visible)}>
                                {showRetrievedSecret ? <EyeOff className="h-4 w-4" aria-hidden="true" /> : <Eye className="h-4 w-4" aria-hidden="true" />}
                              </Button>
                              <Button type="button" variant="secondary" size="sm" aria-label="Copy private code" onClick={() => void copyCredentialField('secret', viewedCredential.credentialSecret)}>
                                {copiedCredentialField === 'secret' ? <Check className="h-4 w-4" aria-hidden="true" /> : <Copy className="h-4 w-4" aria-hidden="true" />}
                              </Button>
                            </div>
                            {copiedCredentialField && <p role="status" className="mt-2 text-xs text-ink-2">{copiedCredentialField === 'code' ? 'Pickup code copied.' : 'Private code copied.'}</p>}
                            {credentialCopyError && <p role="alert" className="mt-2 text-xs text-danger">{credentialCopyError}</p>}
                            <div className="mt-3 inline-block rounded bg-white p-2">
                              <QRCodeSVG value={`PICKUP:${viewedCredential.credentialCode}:${viewedCredential.credentialSecret}`} size={180} level="M" />
                            </div>
                            <p className="mt-2 text-xs text-ink-3">This pickup code expires {formatTime(viewedCredential.expiresAt, view?.branchTimezone)}. It cannot be used again after it has been used or expired.</p>
                          </div>
                        )}
                      </div>
                    ))}
                  </div> : <EmptyState title="No pickup codes yet" description="Create a pickup code when someone needs to collect your child." />}
              {viewCredentialError && <p role="alert" className="mt-3 text-sm text-danger">{viewCredentialError}</p>}
              {cancelAuthorization.isError && <p role="alert" className="mt-3 text-sm text-danger">Could not cancel this pickup code. It may already have been used or expired.</p>}
            </Card>
            </div>
            <div
              role="tabpanel"
              id="panel-history"
              aria-labelledby="tab-history"
              hidden={activeTab !== 'history'}
            >
            <Card className="p-5">
            <h2 className="font-semibold text-ink">School day & pickup history</h2>
            <p className="mt-1 text-sm text-ink-2">Times use your school's local time. This shows when your child arrived, left, or was picked up. Creating a pickup code does not mean your child has been picked up.</p>
            {timeline.isError ? <ErrorState error={timeline.error} onRetry={() => timeline.refetch()} />
              : timeline.isPending ? <Skeleton className="mt-4 h-32 w-full" />
                : timeline.data?.length ? <ol className="mt-4 space-y-3">
                  {timeline.data.map((item) => (
                    <li key={`${item.id}-${item.eventType}-${item.eventTime}`} className="flex gap-3 border-l-2 border-line pl-4">
                      <div className="min-w-0 flex-1">
                        <p className="font-medium text-ink">{parentTimelineLabel(item.eventType)}</p>
                        <p className="text-xs text-ink-3">{formatTime(item.eventTime, view?.branchTimezone)}{parentClassificationLabel(item.classification) ? ` · ${parentClassificationLabel(item.classification)}` : ''}</p>
                        {item.collectorName && <p className="text-sm text-ink-2">Picked up by: {item.collectorName}{item.collectorRelationship ? ` (${item.collectorRelationship})` : ''}</p>}
                      </div>
                      {item.status && <Badge tone={item.status === 'COMPLETED' || item.status === 'RELEASED' ? 'ok' : 'neutral'}>{item.status === 'ACTIVE' ? 'Ready' : item.status === 'EXCEPTIONAL' ? 'Staff-assisted' : label(item.status)}</Badge>}
                    </li>
                  ))}
                </ol> : <EmptyState title="No school activity yet" description="Your child's arrival, departure, and pickup details will appear here when the school records them." />}
            </Card>
              </div>
          </div>
        </div>
      )}
      <ConfirmDialog open={!!cancelConfirmAuth} onOpenChange={(open) => !open && setCancelConfirmAuth(null)} title="Cancel this pickup code?" description={cancelConfirmAuth ? `Stop ${cancelConfirmAuth.name} from using this pickup code?` : ''} confirmLabel="Cancel pickup code" danger onConfirm={() => cancelConfirmAuth && (cancelAuthorization.mutate(cancelConfirmAuth.id), setCreatedCredential(null))} />
    </>
  )
}
