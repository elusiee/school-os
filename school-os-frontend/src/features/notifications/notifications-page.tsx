import { useEffect, useState } from 'react'
import { keepPreviousData } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Check, Send, Trash2 } from 'lucide-react'
import { useRefresh, useRun } from '@/features/shared/actions'
import { audienceLabel, AUDIENCES } from '@/features/communication/audience'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { getGetBranchAlertsQueryKey, useClearAllReadNotifications, useClearNotificationBadge, useDeleteNotification, useGetBranchAlerts } from '@/lib/api/generated/endpoints/internal-notification-controller/internal-notification-controller'
import { getListNotificationManagementQueryKey, useListNotificationManagement, useSendNotificationManagement } from '@/lib/api/generated/endpoints/notification-management-controller/notification-management-controller'
import { Pagination } from '@/components/ui/data-table'
import { unreadNotificationCountKey } from '@/lib/api/notifications'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Segmented, Select, Tabs } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { DeliverySettingsTab } from './delivery-settings-tab'

const PAGE = 20

/* ------------------------------------------------------------- My alerts */
function AlertsTab() {
  const { dateTime } = useLocale()
  const run = useRun(), refresh = useRefresh()
  // The server decides which alerts are yours from your own roles. Asking for another role is not possible.
  const [read, setRead] = useState<'unread' | 'read'>('unread'), [page, setPage] = useState(0)
  useEffect(() => setPage(0), [read])
  const q = useGetBranchAlerts({ isRead: read === 'read', page, size: PAGE }, { query: { placeholderData: keepPreviousData, retry: false } })
  const markRead = useClearNotificationBadge(), del = useDeleteNotification(), clear = useClearAllReadNotifications()
  const rows = q.data?.content ?? []
  const reload = () => refresh(getGetBranchAlertsQueryKey(), unreadNotificationCountKey)
  return (
    <>
      <div className="mb-4 flex flex-wrap items-end gap-3">
        <Segmented label="Show" value={read} onChange={setRead} options={[{ value: 'unread', label: 'Unread' }, { value: 'read', label: 'Read' }]} />
        <span className="flex-1" />
        {read === 'read' && rows.length > 0 && <Button variant="secondary" onClick={() => run(async () => { const r = await clear.mutateAsync(); await reload(); return r }, 'Read alerts cleared.')}><Trash2 className="h-4 w-4" aria-hidden />Clear read alerts</Button>}
      </div>
      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : q.isPending ? <div className="space-y-3">{[0, 1, 2].map((i) => <Skeleton key={i} className="h-16 w-full" />)}</div>
        : rows.length === 0 ? <EmptyState title={read === 'unread' ? 'You are all caught up' : 'No read alerts'} description={read === 'unread' ? 'New alerts show up here.' : 'Alerts you have read stay here until you clear them.'} />
        : (
          <div className={q.isPlaceholderData ? 'space-y-3 opacity-60' : 'space-y-3'}>
            {rows.map((n) => (
              <Card key={n.id} className="flex items-start gap-3 p-4">
                <div className="min-w-0 flex-1"><p className="font-medium text-ink">{n.title}</p><p className="mt-0.5 whitespace-pre-line text-sm text-ink-2">{n.message}</p><p className="mt-1 text-xs text-ink-3">{dateTime(n.createdAt)}</p></div>
                {read === 'unread' && <Button variant="secondary" aria-label={`Mark ${n.title} as read`} onClick={() => run(async () => { await markRead.mutateAsync({ notificationId: n.id! }); await reload() })}><Check className="h-4 w-4" aria-hidden />Mark read</Button>}
                <Button variant="ghost" aria-label={`Delete ${n.title}`} onClick={() => run(async () => { await del.mutateAsync({ notificationId: n.id! }); await reload() }, 'Alert deleted.')}><Trash2 className="h-4 w-4" aria-hidden /></Button>
              </Card>
            ))}
            <Pagination page={page} meta={{ totalPages: q.data?.totalPages, totalElements: q.data?.totalElements }} size={PAGE} onPage={setPage} />
          </div>
        )}
    </>
  )
}

/* ------------------------------------------------------- Send to someone */
const sendSchema = z.object({ title: z.string().trim().min(1, 'Add a title'), message: z.string().trim().min(1, 'Write the message') })

function SendTab() {
  const { has } = usePermissions()
  const { dateTime } = useLocale()
  const run = useRun(), refresh = useRefresh()
  const send = useSendNotificationManagement()
  const [role, setRole] = useState(''), [touched, setTouched] = useState(false), [page, setPage] = useState(0)
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<z.infer<typeof sendSchema>>({ resolver: zodResolver(sendSchema) })
  const sent = useListNotificationManagement({ page, size: PAGE }, { query: { enabled: has('NOTIFICATION_MANAGE'), placeholderData: keepPreviousData, retry: false } })
  const submit = handleSubmit(async (v) => {
    setTouched(true)
    if (!role) return
    const ok = await run(async () => { await send.mutateAsync({ data: { title: v.title, message: v.message, targetRole: role } }); await refresh(getListNotificationManagementQueryKey()) }, 'Notification sent.')
    if (ok) { reset(); setRole(''); setTouched(false) }
  })
  return (
    <div className="grid gap-6 lg:grid-cols-2">
      {has('NOTIFICATION_SEND') && (
        <Card className="p-5">
          <h2 className="font-medium text-ink">Send an alert</h2>
          <p className="mb-4 text-sm text-ink-2">It appears in the alerts of everyone in the group you choose.</p>
          <form onSubmit={submit} noValidate className="space-y-4">
            <Field id="sn-role" label="Send to" required error={touched && !role ? 'Choose a group' : undefined}>{(a) => <Select {...a} value={role} onChange={(e) => setRole(e.target.value)} placeholder="Choose a group"><option value="ADMIN">Administrators</option>{AUDIENCES.map((x) => <option key={x.value} value={x.value}>{x.label}</option>)}</Select>}</Field>
            <Field id="sn-title" label="Title" required error={errors.title?.message}>{(a) => <Input {...a} {...register('title')} />}</Field>
            <Field id="sn-message" label="Message" required error={errors.message?.message}>{(a) => <Textarea {...a} rows={4} {...register('message')} />}</Field>
            <Button type="submit" loading={isSubmitting}><Send className="h-4 w-4" aria-hidden />Send alert</Button>
          </form>
        </Card>
      )}
      {has('NOTIFICATION_MANAGE') && (
        <div>
          <h2 className="mb-3 font-medium text-ink">Sent</h2>
          {sent.isError ? <ErrorState error={sent.error} onRetry={() => sent.refetch()} />
            : sent.isPending ? <Skeleton className="h-32 w-full" />
            : (sent.data?.content ?? []).length === 0 ? <EmptyState title="Nothing sent yet" />
            : <div className="space-y-3">
                {(sent.data?.content ?? []).map((n) => (
                  <Card key={n.id} className="p-4"><div className="flex flex-wrap items-center gap-2"><span className="font-medium text-ink">{n.title}</span><Badge>{n.targetRole ? audienceLabel(n.targetRole) : 'One person'}</Badge><span className="flex-1" /><span className="text-xs text-ink-3">{dateTime(n.createdAt)}</span></div><p className="mt-1 text-sm text-ink-2">{n.message}</p></Card>
                ))}
                <Pagination page={page} meta={sent.data?.page} size={PAGE} onPage={setPage} />
              </div>}
        </div>
      )}
    </div>
  )
}

type Tab = 'alerts' | 'send' | 'delivery'
export function NotificationsPage() {
  const { has, hasAny, isSchoolOwner } = usePermissions()
  const tabs = ([
    has('NOTIFICATION_VIEW') && { value: 'alerts' as Tab, label: 'My alerts' },
    hasAny(['NOTIFICATION_SEND', 'NOTIFICATION_MANAGE']) && { value: 'send' as Tab, label: 'Send & sent' },
    // Gateway settings contain secrets and are an owner-only operation, enforced by the API too.
    isSchoolOwner && { value: 'delivery' as Tab, label: 'Delivery settings' },
  ].filter(Boolean)) as { value: Tab; label: string }[]
  const [tab, setTab] = useState<Tab>('alerts')
  const current = tabs.some((t) => t.value === tab) ? tab : tabs[0]?.value
  return (
    <>
      <PageHeader title="Notifications" description="Your alerts, and messages you send to others." />
      <Tabs label="Notification sections" value={current ?? 'alerts'} onChange={setTab} tabs={tabs} />
      {current === 'alerts' && <AlertsTab />}{current === 'send' && <SendTab />}{current === 'delivery' && <DeliverySettingsTab />}
    </>
  )
}
