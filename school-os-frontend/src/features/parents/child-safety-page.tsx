import { useEffect, useState, type FormEvent } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { QRCodeSVG } from 'qrcode.react'
import { useGetMyChildSummariesCrossBranch } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import type { ParentChildSummaryResponse } from '@/lib/api/generated/model'
import {
  authorizeParentPickup,
  useCancelParentPickupAuthorization,
  useGetParentGateAuthorizations,
  useGetParentGatePhoto,
  useGetParentGateSummary,
  useGetParentGateTimeline,
  type PickupAuthorizationResponse,
} from '@/lib/api/gate'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Button } from '@/components/ui/button'
import { Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { ConfirmDialog } from '@/components/ui/dialog'
import { fullName } from '@/lib/format'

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

export function ChildSafetyPage() {
  const queryClient = useQueryClient()
  const childrenQuery = useGetMyChildSummariesCrossBranch({ query: { retry: false } })
  const children = (childrenQuery.data ?? []) as ParentChildSummaryResponse[]
  const [selectedChildId, setSelectedChildId] = useState('')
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
  }, [childId])

  const submitAuthorization = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!childId) return
    setAuthorizationError('')
    setCreatedCredential(null)
    setCreatedCredentialChild('')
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
        setAuthorizationError('Authorization was created, but its one-time credential was not returned. Check the authorization list before trying again.')
        return
      }
      setCreatedCredential(created)
      setCreatedCredentialChild(childId)
      setCollectorName('')
      setCollectorRelationship('')
      setCollectorPhone('')
    } catch {
      setAuthorizationError('Pickup authorization could not be created. Review the details and try again.')
    } finally {
      setAuthorizing(false)
    }
  }

  if (childrenQuery.isPending) {
    return <><PageHeader title="Child safety & pickup" description="Your children's school-day presence, activity and pickup authorizations." /><Skeleton className="h-48 w-full" /></>
  }
  if (childrenQuery.isError) {
    return <><PageHeader title="Child safety & pickup" description="Your children's school-day presence, activity and pickup authorizations." /><ErrorState error={childrenQuery.error} onRetry={() => childrenQuery.refetch()} /></>
  }

  return (
    <>
      <PageHeader title="Child safety & pickup" description="Review linked-child movements and manage temporary pickup authorizations." />
      {children.length === 0 ? (
        <EmptyState title="No children linked yet" description="Ask the school office to link your account to your child's record." />
      ) : (
        <div className="space-y-4">
          {children.length > 1 && (
            <Field id="safety-child" label="Choose a child">
              {(a) => <Select {...a} value={childId} onChange={(event) => setSelectedChildId(event.target.value)}>
                {children.map((item) => <option key={item.studentProfileId} value={item.studentProfileId ?? ''}>{fullName(item) || 'Student'} · {item.branchName ?? 'Campus'}</option>)}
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
                  <p className="text-sm text-ink-2">{view.branchName ?? 'Campus not available'}</p>
                </div>
                <div className="min-w-36">
                  <p className="text-xs text-ink-3">Current presence</p>
                  <Badge tone={view.presenceStatus === 'INSIDE' ? 'ok' : 'neutral'}>{view.presenceStatus === 'INSIDE' ? 'On campus' : 'Not on campus'}</Badge>
                </div>
                <div className="min-w-40 text-sm">
                  <p><span className="text-ink-3">Arrival: </span>{formatTime(view.arrivalAt, view.branchTimezone)}</p>
                  <p><span className="text-ink-3">Departure: </span>{formatTime(view.departureAt, view.branchTimezone)}</p>
                  {view.arrivalClassification && <p className="text-xs text-ink-3">{label(view.arrivalClassification)}</p>}
                </div>
              </Card>
            )}

          <div className="grid gap-4 lg:grid-cols-2">
            <Card className="p-5">
              <h2 className="font-semibold text-ink">Authorize pickup</h2>
              <p className="mt-1 text-sm text-ink-2">The one-time QR credential is shown only after creation. Share it directly with the intended collector.</p>
              <form className="mt-4 space-y-3" onSubmit={submitAuthorization}>
                <Field id="pickup-type" label="Who will collect?">
                  {(a) => <Select {...a} value={authorizationType} onChange={(event) => setAuthorizationType(event.target.value as 'SELF' | 'DELEGATED')}>
                    <option value="SELF">I will collect</option>
                    <option value="DELEGATED">A named collector</option>
                  </Select>}
                </Field>
                {authorizationType === 'DELEGATED' && <>
                  <Field id="pickup-collector-name" label="Collector's full name" required>
                    {(a) => <Input {...a} required maxLength={150} value={collectorName} onChange={(event) => setCollectorName(event.target.value)} />}
                  </Field>
                  <Field id="pickup-collector-relationship" label="Relationship to child" required>
                    {(a) => <Input {...a} required maxLength={80} value={collectorRelationship} onChange={(event) => setCollectorRelationship(event.target.value)} />}
                  </Field>
                  <Field id="pickup-collector-phone" label="Collector's phone" hint="Optional">
                    {(a) => <Input {...a} type="tel" maxLength={40} value={collectorPhone} onChange={(event) => setCollectorPhone(event.target.value)} />}
                  </Field>
                </>}
                <Field id="pickup-valid-days" label="Authorization valid for (days)">
                  {(a) => <Input {...a} type="number" min={1} max={30} value={validDays} onChange={(event) => setValidDays(Number(event.target.value))} />}
                </Field>
                {authorizationError && <p role="alert" className="text-sm text-danger">{authorizationError}</p>}
                <Button type="submit" loading={authorizing} disabled={!childId || validDays < 1 || validDays > 30 || (authorizationType === 'DELEGATED' && (!collectorName.trim() || !collectorRelationship.trim()))}>
                  Create pickup authorization
                </Button>
              </form>
              {createdCredential && createdCredentialChild === childId && (
                <div className="mt-5 rounded-lg border border-line bg-surface-2 p-4" aria-live="polite">
                  <h3 className="font-medium text-ink">One-time pickup credential</h3>
                  <p className="mt-1 break-all font-mono text-sm text-ink">{createdCredential.credentialCode}</p>
                  <div className="mt-3 inline-block rounded bg-white p-2">
                    <QRCodeSVG value={`PICKUP:${createdCredential.credentialCode}:${createdCredential.credentialSecret}`} size={180} level="M" />
                  </div>
                  <p className="mt-2 text-xs text-ink-3">Show this QR to gate staff. The secret cannot be retrieved again after you leave this page.</p>
                  <p className="mt-1 text-xs text-ink-3">Authorization expires {formatTime(createdCredential.expiresAt, view?.branchTimezone)}.</p>
                </div>
              )}
            </Card>

            <Card className="p-5">
              <h2 className="font-semibold text-ink">Pickup authorizations</h2>
              {authorizations.isError ? <ErrorState error={authorizations.error} onRetry={() => authorizations.refetch()} />
                : authorizations.isPending ? <Skeleton className="mt-4 h-24 w-full" />
                  : authorizations.data?.length ? <div className="mt-3 divide-y divide-line">
                    {authorizations.data.map((authorization) => (
                      <div key={authorization.authorizationId} className="flex flex-wrap items-center gap-3 py-3">
                        <div className="min-w-40 flex-1">
                          <p className="font-medium text-ink">{authorization.collectorName}</p>
                          <p className="text-xs text-ink-3">{authorization.authorizationType === 'SELF' ? 'Parent/guardian' : authorization.collectorRelationship} · Expires {formatTime(authorization.expiresAt, view?.branchTimezone)}</p>
                        </div>
                        <Badge tone={authorization.status === 'ACTIVE' ? 'ok' : authorization.status === 'COMPLETED' ? 'brand' : 'neutral'}>{label(authorization.status)}</Badge>
                        {authorization.status === 'ACTIVE' && <Button variant="secondary" size="sm" loading={cancelAuthorization.isPending} disabled={cancelAuthorization.isPending} onClick={() => setCancelConfirmAuth({ id: authorization.authorizationId, name: authorization.collectorName })}>Cancel</Button>}
                      </div>
                    ))}
                  </div> : <EmptyState title="No pickup authorizations" description="Create a temporary authorization when someone will collect your child." />}
              {cancelAuthorization.isError && <p role="alert" className="mt-3 text-sm text-danger">Authorization could not be cancelled. It may already have been used or expired.</p>}
            </Card>
          </div>

          <Card className="p-5">
            <h2 className="font-semibold text-ink">Recent movement & pickup history</h2>
            <p className="mt-1 text-sm text-ink-2">Events are shown in the child's campus timezone. Pickup authorization and actual release are separate events.</p>
            {timeline.isError ? <ErrorState error={timeline.error} onRetry={() => timeline.refetch()} />
              : timeline.isPending ? <Skeleton className="mt-4 h-32 w-full" />
                : timeline.data?.length ? <ol className="mt-4 space-y-3">
                  {timeline.data.map((item) => (
                    <li key={`${item.id}-${item.eventType}-${item.eventTime}`} className="flex gap-3 border-l-2 border-line pl-4">
                      <div className="min-w-0 flex-1">
                        <p className="font-medium text-ink">{label(item.eventType)}</p>
                        <p className="text-xs text-ink-3">{formatTime(item.eventTime, view?.branchTimezone)}{item.classification ? ` · ${label(item.classification)}` : ''}</p>
                        {item.collectorName && <p className="text-sm text-ink-2">Collector: {item.collectorName}{item.collectorRelationship ? ` (${item.collectorRelationship})` : ''}</p>}
                      </div>
                      {item.status && <Badge tone={item.status === 'COMPLETED' ? 'ok' : 'neutral'}>{label(item.status)}</Badge>}
                    </li>
                  ))}
                </ol> : <EmptyState title="No recent gate activity" description="Movement and pickup events will appear here after the school records them." />}
          </Card>
        </div>
      )}
      <ConfirmDialog open={!!cancelConfirmAuth} onOpenChange={(open) => !open && setCancelConfirmAuth(null)} title="Cancel pickup authorization?" description={cancelConfirmAuth ? `Cancel pickup authorization for ${cancelConfirmAuth.name}?` : ''} confirmLabel="Cancel authorization" danger onConfirm={() => cancelConfirmAuth && (cancelAuthorization.mutate(cancelConfirmAuth.id), setCreatedCredential(null))} />
    </>
  )
}
