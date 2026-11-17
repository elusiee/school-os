import { useEffect, useMemo, useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus } from 'lucide-react'
import { useBranches } from '@/app/workspace'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { useBrand, useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { getGetEventsQueryKey, useCreateEvent, useDeleteEvent, useGetEvents, useUpdateEvent } from '@/lib/api/generated/endpoints/calendar-event-controller/calendar-event-controller'
import type { CalendarEventResponse as CalendarEvent } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Select, Switch } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const isoDate = z.string().min(1, 'Choose a date').regex(/^\d{4}-\d{2}-\d{2}$/, 'Choose a date')
const schema = z.object({ name: z.string().trim().min(1, 'Enter a name, like Mid-term break'), startDate: isoDate, endDate: isoDate, isSchoolClosed: z.boolean(), branchId: z.string().optional() })
  .refine((v) => !v.startDate || !v.endDate || v.endDate >= v.startDate, { path: ['endDate'], message: 'The end date must be on or after the start date' })
type Values = z.infer<typeof schema>

function EventDialog({ item, open, onOpenChange }: { item: CalendarEvent | null; open: boolean; onOpenChange: (o: boolean) => void }) {
  const { branches } = useBranches()
  const create = useCreateEvent(), update = useUpdateEvent(), run = useRun(), refresh = useRefresh()
  const { register, control, handleSubmit, reset, watch, setValue, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { name: '', startDate: '', endDate: '', isSchoolClosed: false, branchId: '' } })
  useEffect(() => { if (open) reset({ name: item?.name ?? '', startDate: item?.startDate ?? '', endDate: item?.endDate ?? '', isSchoolClosed: item?.isSchoolClosed ?? false, branchId: item?.branch?.id ?? '' }) }, [open, item, reset])
  const start = watch('startDate')
  const submit = handleSubmit(async (v) => {
    const data = { name: v.name, startDate: v.startDate, endDate: v.endDate, isSchoolClosed: v.isSchoolClosed, branchId: v.branchId || undefined }
    const ok = await run(async () => { if (item?.id) await update.mutateAsync({ eventId: item.id, data }); else await create.mutateAsync({ data }); await refresh(getGetEventsQueryKey()) }, item ? 'Event saved.' : 'Event added.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title={item ? 'Edit event' : 'New calendar event'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="event-form" type="submit" loading={isSubmitting}>{item ? 'Save event' : 'Add event'}</Button></>}>
      <form id="event-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="ev-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus {...register('name')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="ev-start" label="Starts" required error={errors.startDate?.message}>{(a) => <Input {...a} type="date" {...register('startDate', { onChange: (e) => { if (!watch('endDate')) setValue('endDate', e.target.value) } })} />}</Field>
          <Field id="ev-end" label="Ends" required error={errors.endDate?.message}>{(a) => <Input {...a} type="date" min={start || undefined} {...register('endDate')} />}</Field>
        </div>
        <Field id="ev-branch" label="Applies to" hint="Leave as the whole school unless only one branch is affected.">{(a) => <Select {...a} {...register('branchId')} placeholder="Whole school">{branches.map((b) => <option key={b.id} value={b.id}>{b.name} only</option>)}</Select>}</Field>
        <Controller control={control} name="isSchoolClosed" render={({ field }) => <div className="flex items-center justify-between"><div><p className="text-sm font-medium text-ink">School is closed</p><p className="text-xs text-ink-3">Mark holidays and breaks so they are clear to everyone.</p></div><Switch label="School is closed" checked={field.value} onCheckedChange={field.onChange} /></div>} />
      </form>
    </Modal>
  )
}

export function CalendarPage() {
  const { has } = usePermissions()
  const { brand } = useBrand()
  const { date } = useLocale()
  const run = useRun(), refresh = useRefresh()
  const events = useGetEvents()
  const del = useDeleteEvent()
  const [dialog, setDialog] = useState<{ item: CalendarEvent | null } | null>(null)
  const [deleting, setDeleting] = useState<CalendarEvent | null>(null)
  const today = new Date().toISOString().slice(0, 10)

  const { upcoming, past } = useMemo(() => {
    const sorted = [...(events.data ?? [])].sort((a, b) => (a.startDate ?? '').localeCompare(b.startDate ?? ''))
    const group = (list: CalendarEvent[]) => {
      const map = new Map<string, CalendarEvent[]>()
      for (const e of list) { const key = (e.startDate ?? '').slice(0, 7); map.set(key, [...(map.get(key) ?? []), e]) }
      return [...map.entries()]
    }
    return { upcoming: group(sorted.filter((e) => (e.endDate ?? e.startDate ?? '') >= today)), past: group(sorted.filter((e) => (e.endDate ?? e.startDate ?? '') < today).reverse()) }
  }, [events.data, today])
  const month = (key: string) => (key ? new Date(`${key}-01T12:00:00Z`).toLocaleDateString(brand.localization.locale, { month: 'long', year: 'numeric', timeZone: 'UTC' }) : 'No date')
  const range = (e: CalendarEvent) => (e.endDate && e.endDate !== e.startDate ? `${date(e.startDate)} to ${date(e.endDate)}` : date(e.startDate))

  const renderGroups = (groups: [string, CalendarEvent[]][]) => groups.map(([key, list]) => (
    <section key={key} className="mb-6" aria-label={month(key)}>
      <h3 className="mb-2 text-xs font-semibold uppercase tracking-wide text-ink-3">{month(key)}</h3>
      <Card className="divide-y divide-line">{list.map((e) => (
        <div key={e.id} className="flex items-center gap-3 p-4">
          <div className="min-w-0 flex-1"><p className="font-medium text-ink">{e.name}</p><p className="text-xs text-ink-3">{range(e)}{e.branch?.name ? ` · ${e.branch.name} only` : ''}</p></div>
          {e.isSchoolClosed && <Badge tone="warn">School closed</Badge>}
          <RowMenu label={e.name ?? 'event'} actions={[{ label: 'Edit event', hidden: !has('CALENDAR_UPDATE'), onSelect: () => setDialog({ item: e }) }, { label: 'Delete event', danger: true, separatorBefore: true, hidden: !has('CALENDAR_DELETE'), onSelect: () => setDeleting(e) }]} />
        </div>))}</Card>
    </section>
  ))

  return (
    <>
      <PageHeader title="Calendar" description="School events, holidays and breaks." actions={has('CALENDAR_CREATE') ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New event</Button> : undefined} />
      {events.isError ? <ErrorState error={events.error} onRetry={() => events.refetch()} />
        : events.isPending ? <Skeleton className="h-40 w-full" />
        : upcoming.length + past.length === 0 ? <EmptyState title="Nothing on the calendar" description="Add holidays, breaks and school events." action={has('CALENDAR_CREATE') ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New event</Button> : undefined} />
        : <>
            {upcoming.length > 0 ? renderGroups(upcoming) : <p className="mb-6 text-sm text-ink-2">No upcoming events.</p>}
            {past.length > 0 && <details className="mt-2"><summary className="mb-3 cursor-pointer text-sm font-medium text-ink-2 hover:text-ink">Past events</summary>{renderGroups(past)}</details>}
          </>}
      <EventDialog item={dialog?.item ?? null} open={!!dialog} onOpenChange={(o) => !o && setDialog(null)} />
      <ConfirmDialog open={!!deleting} onOpenChange={(o) => !o && setDeleting(null)} danger title={`Delete ${deleting?.name}?`} confirmLabel="Delete event" description="It will be removed from the calendar for everyone." onConfirm={async () => { if (deleting?.id) await run(async () => { await del.mutateAsync({ eventId: deleting.id! }); await refresh(getGetEventsQueryKey()) }, 'Event deleted.') }} />
    </>
  )
}
