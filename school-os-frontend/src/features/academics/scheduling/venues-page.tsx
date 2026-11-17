import { useEffect, useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus } from 'lucide-react'
import { label, VENUE_TYPES } from './model'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import {
  getListVenuesQueryKey, useCreateVenue, useDeactivateVenue, useListVenues,
  useReactivateVenue, useUpdateVenue,
} from '@/lib/api/generated/endpoints/venue-controller/venue-controller'
import type { VenueResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Badge, Field, Input } from '@/components/ui/primitives'
import { Select, Switch } from '@/components/ui/controls'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { DataTable, type Column } from '@/components/ui/data-table'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const schema = z.object({
  name: z.string().trim().min(1, 'Name the room, like Hall A'),
  venueType: z.enum(VENUE_TYPES),
  capacity: z.number({ message: 'Enter a number' }).int().min(1, 'Use 1 or more').optional(),
  isExamVenue: z.boolean(),
  isActive: z.boolean(),
})
type Values = z.infer<typeof schema>

function VenueDialog({ item, open, onOpenChange }: { item: VenueResponse | null; open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateVenue()
  const update = useUpdateVenue()
  const run = useRun()
  const refresh = useRefresh()
  const { register, control, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { name: '', venueType: 'CLASSROOM', capacity: undefined, isExamVenue: false, isActive: true },
  })
  useEffect(() => {
    if (!open) return
    reset({
      name: item?.name ?? '',
      venueType: (item?.venueType as Values['venueType']) ?? 'CLASSROOM',
      capacity: item?.capacity,
      isExamVenue: !!item?.isExamVenue,
      isActive: item?.isActive !== false,
    })
  }, [open, item, reset])
  const submit = handleSubmit(async (values) => {
    const payload = { ...values, capacity: values.capacity || undefined }
    const ok = await run(async () => {
      if (item?.id) await update.mutateAsync({ venueId: item.id, data: payload })
      else await create.mutateAsync({ data: payload })
      await refresh(getListVenuesQueryKey())
    }, item ? 'Room saved.' : 'Room created.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title={item ? 'Edit room' : 'New room'}
      description="Rooms are shared by the timetable and assessment schedules in the active branch."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="venue-form" type="submit" loading={isSubmitting}>{item ? 'Save room' : 'Create room'}</Button></>}>
      <form id="venue-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="ven-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus {...register('name')} />}</Field>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="ven-type" label="Type" required error={errors.venueType?.message}>
            {(a) => <Select {...a} {...register('venueType')}>{VENUE_TYPES.map((t) => <option key={t} value={t}>{label(t)}</option>)}</Select>}
          </Field>
          <Field id="ven-capacity" label="Capacity" hint="Optional. Used to flag over-full examination sessions." error={errors.capacity?.message}>
            {(a) => <Input {...a} type="number" min={1} step={1} inputMode="numeric" {...register('capacity', { setValueAs: (v) => (v === '' || v === null || v === undefined ? undefined : Number(v)) })} />}
          </Field>
        </div>
        <Controller control={control} name="isExamVenue" render={({ field }) => (
          <div className="flex items-center justify-between gap-4 rounded-lg border border-line px-3 py-2.5">
            <div><p className="text-sm font-medium text-ink">Examination venue</p><p className="text-xs text-ink-3">Offer this room when scheduling assessments and examinations.</p></div>
            <Switch label="Examination venue" checked={field.value} onCheckedChange={field.onChange} />
          </div>
        )} />
        <Controller control={control} name="isActive" render={({ field }) => (
          <div className="flex items-center justify-between gap-4 rounded-lg border border-line px-3 py-2.5">
            <div><p className="text-sm font-medium text-ink">Active</p><p className="text-xs text-ink-3">Inactive rooms stay in history but are not offered for new lessons or sessions.</p></div>
            <Switch label="Active" checked={field.value} onCheckedChange={field.onChange} />
          </div>
        )} />
      </form>
    </Modal>
  )
}

export function VenuesPage() {
  const { has } = usePermissions()
  const run = useRun()
  const refresh = useRefresh()
  const [includeInactive, setIncludeInactive] = useState(false)
  const list = useListVenues({ includeInactive })
  const deactivate = useDeactivateVenue()
  const reactivate = useReactivateVenue()
  const [dialog, setDialog] = useState<{ item: VenueResponse | null } | null>(null)
  const [confirm, setConfirm] = useState<{ item: VenueResponse; active: boolean } | null>(null)
  const canManage = has('TIMETABLE_MANAGE_ROOMS') || has('ASSESSMENT_MANAGE_VENUES')
  const rows = [...(list.data ?? [])].sort((a, b) => (a.name ?? '').localeCompare(b.name ?? ''))

  const columns: Column<VenueResponse>[] = [
    { header: 'Room', primary: true, cell: (v) => <div><span className="font-medium text-ink">{v.name}</span>{v.isExamVenue && <Badge tone="brand" className="ml-2">Exam venue</Badge>}</div> },
    { header: 'Type', cell: (v) => label(v.venueType) },
    { header: 'Capacity', cell: (v) => <span className="tabular-nums">{v.capacity ?? '-'}</span> },
    { header: 'Status', cell: (v) => <Badge tone={v.isActive === false ? 'warn' : 'ok'}>{v.isActive === false ? 'Inactive' : 'Active'}</Badge> },
    {
      header: '', className: 'w-10 text-right',
      cell: (v) => <RowMenu label={v.name ?? 'room'} actions={[
        { label: 'Edit room', hidden: !canManage || v.isActive === false, onSelect: () => setDialog({ item: v }) },
        { label: 'Deactivate', danger: true, hidden: !canManage || v.isActive === false, onSelect: () => setConfirm({ item: v, active: false }) },
        { label: 'Reactivate', hidden: !canManage || v.isActive !== false, onSelect: () => setConfirm({ item: v, active: true }) },
      ]} />,
    },
  ]

  return (
    <>
      <PageHeader title="Rooms & venues" description="Classrooms, laboratories and examination halls used by lessons and assessment sessions."
        actions={canManage ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New room</Button> : undefined} />
      <div className="mb-4 flex justify-end">
        <label className="flex items-center gap-2 text-sm text-ink-2"><input type="checkbox" checked={includeInactive} onChange={(e) => setIncludeInactive(e.target.checked)} className="h-4 w-4 rounded border-line" />Show inactive rooms</label>
      </div>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title="No rooms yet" description="Add the classrooms and halls your school uses." />
        : <DataTable columns={columns} rows={rows} rowKey={(v) => v.id ?? ''} loading={list.isPending} />}

      <VenueDialog item={dialog?.item ?? null} open={!!dialog} onOpenChange={(o) => !o && setDialog(null)} />
      <ConfirmDialog open={!!confirm} onOpenChange={(o) => !o && setConfirm(null)} danger={!confirm?.active}
        title={`${confirm?.active ? 'Reactivate' : 'Deactivate'} ${confirm?.item.name ?? 'this room'}?`}
        description={confirm?.active ? 'It will be offered again for new lessons and sessions.' : 'Existing lessons and sessions stay as they are, but the room will no longer be offered.'}
        confirmLabel={confirm?.active ? 'Reactivate room' : 'Deactivate room'}
        onConfirm={async () => {
          if (!confirm?.item.id) return
          await run(async () => {
            if (confirm.active) await reactivate.mutateAsync({ venueId: confirm.item.id! })
            else await deactivate.mutateAsync({ venueId: confirm.item.id! })
            await refresh(getListVenuesQueryKey())
          }, confirm.active ? 'Room reactivated.' : 'Room deactivated.')
        }} />
    </>
  )
}
