import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus } from 'lucide-react'
import { clock } from './model'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import {
  getListTimetablePeriodsQueryKey, useCreateTimetablePeriod, useDeactivateTimetablePeriod,
  useListTimetablePeriods, useReactivateTimetablePeriod, useUpdateTimetablePeriod,
} from '@/lib/api/generated/endpoints/timetable-period-controller/timetable-period-controller'
import type { TimetablePeriodResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { DataTable, type Column } from '@/components/ui/data-table'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const schema = z.object({
  name: z.string().trim().min(1, 'Name the period, like Period 1'),
  sequence: z.number({ message: 'Enter a number' }).int().min(1, 'Use 1 or more'),
  startTime: z.string().min(1, 'Choose a start time'),
  endTime: z.string().min(1, 'Choose an end time'),
  isBreak: z.boolean(),
})
type Values = z.infer<typeof schema>

function PeriodDialog({ item, nextSequence, open, onOpenChange }: { item: TimetablePeriodResponse | null; nextSequence: number; open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateTimetablePeriod()
  const update = useUpdateTimetablePeriod()
  const run = useRun()
  const refresh = useRefresh()
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<Values>({
    resolver: zodResolver(schema),
    defaultValues: { name: '', sequence: nextSequence, startTime: '08:00', endTime: '08:40', isBreak: false },
  })
  useEffect(() => {
    if (!open) return
    reset({
      name: item?.name ?? '',
      sequence: item?.sequence ?? nextSequence,
      startTime: clock(item?.startTime) === '-' ? '08:00' : clock(item?.startTime),
      endTime: clock(item?.endTime) === '-' ? '08:40' : clock(item?.endTime),
      isBreak: !!item?.isBreak,
    })
  }, [open, item, nextSequence, reset])
  const submit = handleSubmit(async (values) => {
    const ok = await run(async () => {
      const data = { ...values, startTime: values.startTime.length === 5 ? `${values.startTime}:00` : values.startTime, endTime: values.endTime.length === 5 ? `${values.endTime}:00` : values.endTime }
      if (item?.id) await update.mutateAsync({ periodId: item.id, data })
      else await create.mutateAsync({ data })
      await refresh(getListTimetablePeriodsQueryKey())
    }, item ? 'Period saved.' : 'Period created.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title={item ? 'Edit period' : 'New period'} description="Periods are shared by every class section in the active branch. Break periods are not offered when scheduling lessons."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="period-form" type="submit" loading={isSubmitting}>{item ? 'Save period' : 'Create period'}</Button></>}>
      <form id="period-form" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid gap-4 sm:grid-cols-[1fr_7rem]">
          <Field id="per-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus {...register('name')} />}</Field>
          <Field id="per-seq" label="Order" required error={errors.sequence?.message}>{(a) => <Input {...a} type="number" min={1} step={1} inputMode="numeric" {...register('sequence', { valueAsNumber: true })} />}</Field>
        </div>
        <div className="grid gap-4 sm:grid-cols-2">
          <Field id="per-start" label="Starts" required error={errors.startTime?.message}>{(a) => <Input {...a} type="time" {...register('startTime')} />}</Field>
          <Field id="per-end" label="Ends" required error={errors.endTime?.message}>{(a) => <Input {...a} type="time" {...register('endTime')} />}</Field>
        </div>
        <label className="flex items-center gap-2 text-sm text-ink"><input type="checkbox" {...register('isBreak')} className="h-4 w-4 rounded border-line" />This is a break, not a teaching period</label>
      </form>
    </Modal>
  )
}

export function TimetablePeriodsPage() {
  const { has } = usePermissions()
  const run = useRun()
  const refresh = useRefresh()
  const [includeInactive, setIncludeInactive] = useState(false)
  const list = useListTimetablePeriods({ includeInactive })
  const deactivate = useDeactivateTimetablePeriod()
  const reactivate = useReactivateTimetablePeriod()
  const [dialog, setDialog] = useState<{ item: TimetablePeriodResponse | null } | null>(null)
  const [confirm, setConfirm] = useState<{ item: TimetablePeriodResponse; active: boolean } | null>(null)
  const rows = [...(list.data ?? [])].sort((a, b) => (a.sequence ?? 0) - (b.sequence ?? 0))
  const canManage = has('TIMETABLE_MANAGE_PERIODS')

  const columns: Column<TimetablePeriodResponse>[] = [
    { header: 'Period', primary: true, cell: (p) => <div><span className="font-medium text-ink">{p.name}</span>{p.isBreak && <Badge tone="warn" className="ml-2">Break</Badge>}</div> },
    { header: 'Order', cell: (p) => <span className="tabular-nums">{p.sequence}</span> },
    { header: 'Time', cell: (p) => <span className="tabular-nums">{clock(p.startTime)}–{clock(p.endTime)}</span> },
    { header: 'Status', cell: (p) => <Badge tone={p.isActive === false ? 'warn' : 'ok'}>{p.isActive === false ? 'Inactive' : 'Active'}</Badge> },
    { header: '', className: 'w-10 text-right', cell: (p) => <RowMenu label={p.name ?? 'period'} actions={[
      { label: 'Edit period', hidden: !canManage || p.isActive === false, onSelect: () => setDialog({ item: p }) },
      { label: 'Deactivate', danger: true, hidden: !canManage || p.isActive === false, onSelect: () => setConfirm({ item: p, active: false }) },
      { label: 'Reactivate', hidden: !canManage || p.isActive !== false, onSelect: () => setConfirm({ item: p, active: true }) },
    ]} /> },
  ]

  return (
    <>
      <PageHeader title="Timetable periods" description="The daily teaching periods shared by the branch. Lessons can span two consecutive periods."
        actions={canManage ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />New period</Button> : undefined} />
      <div className="mb-4 flex justify-end">
        <label className="flex items-center gap-2 text-sm text-ink-2"><input type="checkbox" checked={includeInactive} onChange={(e) => setIncludeInactive(e.target.checked)} className="h-4 w-4 rounded border-line" />Show inactive periods</label>
      </div>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title="No periods yet" description="Add the periods your school day is divided into." />
        : <DataTable columns={columns} rows={rows} rowKey={(p) => p.id ?? ''} loading={list.isPending} />}

      <PeriodDialog item={dialog?.item ?? null} nextSequence={(rows.at(-1)?.sequence ?? 0) + 1} open={!!dialog} onOpenChange={(o) => !o && setDialog(null)} />
      <ConfirmDialog open={!!confirm} onOpenChange={(o) => !o && setConfirm(null)} danger={!confirm?.active}
        title={`${confirm?.active ? 'Reactivate' : 'Deactivate'} ${confirm?.item.name ?? 'this period'}?`}
        description={confirm?.active ? 'It will be offered again when scheduling lessons.' : 'Existing lessons stay as they are, but the period will no longer be offered for new lessons.'}
        confirmLabel={confirm?.active ? 'Reactivate period' : 'Deactivate period'}
        onConfirm={async () => {
          if (!confirm?.item.id) return
          await run(async () => {
            if (confirm.active) await reactivate.mutateAsync({ periodId: confirm.item.id! })
            else await deactivate.mutateAsync({ periodId: confirm.item.id! })
            await refresh(getListTimetablePeriodsQueryKey())
          }, confirm.active ? 'Period reactivated.' : 'Period deactivated.')
        }} />
    </>
  )
}
