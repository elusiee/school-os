import { useEffect, useMemo, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus } from 'lucide-react'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { getFindAllQueryKey, useCreateGradeScale, useDeleteGradeScale, useFindAll, useUpdateGradeScale } from '@/lib/api/generated/endpoints/grade-scale-controller/grade-scale-controller'
import type { GradeScaleResponse as GradeScale } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Field, Input } from '@/components/ui/primitives'
import { EmptyState, ErrorState } from '@/components/ui/states'

// Mirrors GradeScaleRequest: all four of name, grade, and the two scores are required. Scores are percentages.
const schema = z.object({
  name: z.string().trim().min(1, 'Enter a name, like Excellent').max(100, 'Keep it under 100 characters'),
  gradeLabel: z.string().trim().min(1, 'Enter the grade, like A').max(10, 'Keep it to 10 characters or fewer'),
  minScore: z.coerce.number({ error: 'Enter a score' }).min(0, 'Use 0 or more').max(100, 'Use 100 or less'),
  maxScore: z.coerce.number({ error: 'Enter a score' }).min(0, 'Use 0 or more').max(100, 'Use 100 or less'),
  remark: z.string().trim().max(255, 'Keep it under 255 characters').optional(),
}).refine((v) => v.minScore <= v.maxScore, { path: ['maxScore'], message: 'The highest score must not be below the lowest' })
type Values = z.infer<typeof schema>

function Dialog({ item, bands, open, onOpenChange }: { item: GradeScale | null; bands: GradeScale[]; open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useCreateGradeScale(), update = useUpdateGradeScale(), run = useRun(), refresh = useRefresh()
  const { register, handleSubmit, reset, watch, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(schema) as never, defaultValues: { name: '', gradeLabel: '', minScore: '' as unknown as number, maxScore: '' as unknown as number, remark: '' } })
  useEffect(() => { if (open) reset({ name: item?.name ?? '', gradeLabel: item?.gradeLabel ?? '', minScore: (item?.minScore ?? '') as number, maxScore: (item?.maxScore ?? '') as number, remark: item?.remark ?? '' }) }, [open, item, reset])
  const lo = Number(watch('minScore')), hi = Number(watch('maxScore'))
  // A heads-up only. The backend decides what it accepts.
  const clash = Number.isFinite(lo) && Number.isFinite(hi) && lo <= hi ? bands.find((b) => b.id !== item?.id && (b.minScore ?? 0) <= hi && lo <= (b.maxScore ?? 0)) : undefined
  const submit = handleSubmit(async (v) => {
    const body = { name: v.name, gradeLabel: v.gradeLabel, minScore: v.minScore, maxScore: v.maxScore, remark: v.remark || undefined }
    const ok = await run(async () => { if (item?.id) await update.mutateAsync({ id: item.id, data: body }); else await create.mutateAsync({ data: body }); await refresh(getFindAllQueryKey()) }, item ? 'Grade saved.' : 'Grade added.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title={item ? 'Edit grade' : 'Add a grade'} description="A grade covers a range of percentage scores. Report cards use these to turn a mark into a letter."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="gs-form" type="submit" loading={isSubmitting}>{item ? 'Save grade' : 'Add grade'}</Button></>}>
      <form id="gs-form" onSubmit={submit} noValidate className="space-y-4">
        <div className="grid grid-cols-3 gap-3">
          <Field id="gs-label" label="Grade" required error={errors.gradeLabel?.message}>{(a) => <Input {...a} autoFocus placeholder="A" {...register('gradeLabel')} />}</Field>
          <Field id="gs-min" label="From %" required error={errors.minScore?.message}>{(a) => <Input {...a} type="number" step="0.01" {...register('minScore')} />}</Field>
          <Field id="gs-max" label="To %" required error={errors.maxScore?.message}>{(a) => <Input {...a} type="number" step="0.01" {...register('maxScore')} />}</Field>
        </div>
        {clash && <p className="rounded-lg border border-warn/30 bg-warn-soft px-3 py-2 text-sm text-ink-2">This range overlaps {clash.gradeLabel} ({clash.minScore} to {clash.maxScore}). A score in both would have two grades.</p>}
        <Field id="gs-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} placeholder="Excellent" {...register('name')} />}</Field>
        <Field id="gs-remark" label="Remark" hint="Printed on the report card beside the grade." error={errors.remark?.message}>{(a) => <Input {...a} placeholder="Outstanding work" {...register('remark')} />}</Field>
      </form>
    </Modal>
  )
}

export function GradeScaleTab() {
  const { hasSchoolWide } = usePermissions()
  const canManage = hasSchoolWide('GRADE_SCALE_MANAGE')
  const q = useFindAll({ query: { retry: false } })
  const del = useDeleteGradeScale(), run = useRun(), refresh = useRefresh()
  const [dialog, setDialog] = useState<{ item: GradeScale | null } | null>(null)
  const [removing, setRemoving] = useState<GradeScale | null>(null)
  const rows = useMemo(() => [...(q.data ?? [])].sort((a, b) => (b.maxScore ?? 0) - (a.maxScore ?? 0)), [q.data])
  const gaps = useMemo(() => {
    const asc = [...rows].sort((a, b) => (a.minScore ?? 0) - (b.minScore ?? 0)), out: string[] = []
    if (asc.length && (asc[0].minScore ?? 0) > 0) out.push(`0 to ${asc[0].minScore}`)
    for (let i = 1; i < asc.length; i++) if ((asc[i].minScore ?? 0) - (asc[i - 1].maxScore ?? 0) > 1) out.push(`${asc[i - 1].maxScore} to ${asc[i].minScore}`)
    if (asc.length && (asc[asc.length - 1].maxScore ?? 0) < 100) out.push(`${asc[asc.length - 1].maxScore} to 100`)
    return out
  }, [rows])
  const columns: Column<GradeScale>[] = [
    { header: 'Grade', primary: true, cell: (g) => <span className="inline-flex h-8 min-w-8 items-center justify-center rounded-lg bg-brand-soft px-2 font-semibold text-brand">{g.gradeLabel}</span> },
    { header: 'Range', cell: (g) => <span className="tabular-nums">{g.minScore}% to {g.maxScore}%</span> },
    { header: 'Name', cell: (g) => g.name },
    { header: 'Remark', cell: (g) => g.remark || <span className="text-ink-3">None</span> },
    { header: '', className: 'w-10 text-right', cell: (g) => <RowMenu label={g.gradeLabel ?? 'grade'} actions={[{ label: 'Edit grade', hidden: !canManage, onSelect: () => setDialog({ item: g }) }, { label: 'Delete grade', danger: true, separatorBefore: true, hidden: !canManage, onSelect: () => setRemoving(g) }]} /> },
  ]
  return (
    <>
      <div className="mb-4 flex items-center justify-between gap-3"><p className="text-sm text-ink-2">The grading bands used on every report card in this school.</p>{canManage && <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />Add grade</Button>}</div>
      {gaps.length > 0 && rows.length > 0 && <p role="status" className="mb-4 rounded-lg border border-warn/30 bg-warn-soft px-3 py-2 text-sm text-ink-2">Some scores have no grade yet: {gaps.join(', ')}.</p>}
      {q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : !q.isPending && rows.length === 0 ? <EmptyState title="No grades yet" description="Add the bands, like A from 70 to 100, so report cards can show letter grades." action={canManage ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />Add grade</Button> : undefined} />
        : <DataTable columns={columns} rows={rows} rowKey={(g) => g.id ?? ''} loading={q.isPending} />}
      <Dialog item={dialog?.item ?? null} bands={rows} open={!!dialog} onOpenChange={(o) => !o && setDialog(null)} />
      <ConfirmDialog open={!!removing} onOpenChange={(o) => !o && setRemoving(null)} danger title={`Delete grade ${removing?.gradeLabel}?`} confirmLabel="Delete grade" description="Scores in this range will have no grade until you add another band. Results already finalised keep the grade they were given."
        onConfirm={async () => { if (removing?.id) await run(async () => { await del.mutateAsync({ id: removing.id! }); await refresh(getFindAllQueryKey()) }, 'Grade deleted.') }} />
    </>
  )
}
