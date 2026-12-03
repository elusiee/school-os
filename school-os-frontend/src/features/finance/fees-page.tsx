import { useEffect, useMemo, useState } from 'react'
import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus } from 'lucide-react'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { useSessionTerm } from '@/features/academics/options'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useListClasses } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { getGetBranchCatalogQueryKey, useArchiveCatalogItem, useCreateCatalogItem, useGetBranchCatalog, useUpdateCatalogItem } from '@/lib/api/generated/endpoints/fee-structure-controller/fee-structure-controller'
import type { FeeStructureResponse } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Field, Input } from '@/components/ui/primitives'
import { Combobox, Select, Switch } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { formatFeeCategory } from '@/lib/api/report-card-fee-policy'

// Mirrors FeeStructureRequest / FeeStructureUpdateRequest: a blank class means the fee applies to every class.
const schema = z.object({
  name: z.string().trim().min(1, 'Enter a name, like Tuition Fee'),
  feeCategory: z.enum(['SCHOOL_FEES', 'OTHER_FEES']),
  amount: z.coerce.number({ error: 'Enter an amount' }).gt(0, 'The amount must be more than zero'),
  classId: z.string().optional(), isMandatory: z.boolean(),
})
type Values = z.infer<typeof schema>

function FeeDialog({ item, sessionId, open, onOpenChange }: { item: FeeStructureResponse | null; sessionId: string; open: boolean; onOpenChange: (o: boolean) => void }) {
  const classes = useListClasses(undefined, { query: { enabled: open, staleTime: 60_000 } })
  const create = useCreateCatalogItem(), update = useUpdateCatalogItem(), run = useRun(), refresh = useRefresh()
  const { register, control, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(schema) as never, defaultValues: { name: '', feeCategory: 'SCHOOL_FEES', amount: '' as unknown as number, classId: '', isMandatory: true } })
  useEffect(() => {
    if (open) {
      reset({
        name: item?.name ?? '',
        feeCategory: item?.feeCategory === 'OTHER_FEES' ? 'OTHER_FEES' : 'SCHOOL_FEES',
        amount: (item?.amount ?? '') as number,
        classId: item?.classes?.id ?? '',
        isMandatory: item?.isMandatory ?? true,
      })
    }
  }, [open, item, reset])
  const classOptions = useMemo(() => (classes.data ?? []).filter((c) => c.id && c.isActive !== false).map((c) => ({ value: c.id!, label: c.name ?? 'Class' })), [classes.data])
  const submit = handleSubmit(async (v) => {
    const ok = await run(async () => {
      if (item?.id) await update.mutateAsync({ feeId: item.id, data: { name: v.name, feeCategory: v.feeCategory, amount: v.amount, isMandatory: v.isMandatory, classId: v.classId || undefined } })
      else await create.mutateAsync({ data: { academicSessionId: sessionId, name: v.name, feeCategory: v.feeCategory, amount: v.amount, isMandatory: v.isMandatory, classId: v.classId || undefined } })
      await refresh(getGetBranchCatalogQueryKey({ academicSessionId: sessionId }))
    }, item ? 'Fee saved.' : 'Fee added.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} title={item ? 'Edit fee' : 'Add a fee'} description="Fees are billed to students when you generate bills for a term."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="fee-form" type="submit" loading={isSubmitting}>{item ? 'Save fee' : 'Add fee'}</Button></>}>
      <form id="fee-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="fee-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus placeholder="Tuition Fee" {...register('name')} />}</Field>
        <Controller control={control} name="feeCategory" render={({ field }) => (
          <Field id="fee-category" label="Fee category" hint="Used by report-card fee clearance policies to distinguish school fees from other fees.">
            {(a) => (
              <Select {...a} value={field.value} onChange={(e) => field.onChange(e.target.value as Values['feeCategory'])}>
                <option value="SCHOOL_FEES">School fees</option>
                <option value="OTHER_FEES">Other fees</option>
              </Select>
            )}
          </Field>
        )} />
        <Field id="fee-amount" label="Amount" required error={errors.amount?.message}>{(a) => <Input {...a} inputMode="decimal" type="number" step="0.01" min="0" {...register('amount')} />}</Field>
        <Controller control={control} name="classId" render={({ field }) => (
          <Field id="fee-class" label="Applies to" hint="Leave as every class for school-wide fees, or pick one class for fees like JSS 2 Tuition.">
            {(a) => <Combobox id={a.id} value={field.value ?? ''} onChange={field.onChange} options={classOptions} loading={classes.isPending} placeholder="Every class" clearable />}
          </Field>
        )} />
        <Controller control={control} name="isMandatory" render={({ field }) => <div className="flex items-center justify-between"><div><p className="text-sm font-medium text-ink">Compulsory</p><p className="text-xs text-ink-3">Compulsory fees are added to every student's bill.</p></div><Switch label="Compulsory" checked={field.value} onCheckedChange={field.onChange} /></div>} />
      </form>
    </Modal>
  )
}

export function FeesPage() {
  const { has } = usePermissions()
  const { money } = useLocale()
  const run = useRun(), refresh = useRefresh()
  const st = useSessionTerm()
  const catalog = useGetBranchCatalog({ academicSessionId: st.sessionId }, { query: { enabled: !!st.sessionId } })
  const archive = useArchiveCatalogItem()
  const [dialog, setDialog] = useState<{ item: FeeStructureResponse | null } | null>(null)
  const [removing, setRemoving] = useState<FeeStructureResponse | null>(null)
  const rows = useMemo(() => [...(catalog.data ?? [])].sort((a, b) => (a.classes?.name ?? '').localeCompare(b.classes?.name ?? '') || (a.name ?? '').localeCompare(b.name ?? '')), [catalog.data])
  const canAdd = has('FEE_STRUCTURE_MANAGE')

  const columns: Column<FeeStructureResponse>[] = [
    { header: 'Fee', primary: true, cell: (f) => <div><p className="font-medium text-ink">{f.name}</p><p className="text-xs text-ink-3">{f.classes?.name ?? 'Every class'}</p></div> },
    { header: 'Category', cell: (f) => <Badge tone={f.feeCategory === 'OTHER_FEES' ? 'neutral' : 'brand'}>{formatFeeCategory(f.feeCategory)}</Badge> },
    { header: 'Amount', cell: (f) => <span className="font-medium tabular-nums">{money(f.amount)}</span> },
    { header: 'Type', cell: (f) => <Badge tone={f.isMandatory ? 'brand' : 'neutral'}>{f.isMandatory ? 'Compulsory' : 'Optional'}</Badge> },
    { header: 'Status', cell: (f) => <Badge tone={f.isActive === false ? 'warn' : 'ok'}>{f.isActive === false ? 'Archived' : 'Active'}</Badge> },
    { header: '', className: 'w-10 text-right', cell: (f) => <RowMenu label={f.name ?? 'fee'} actions={[{ label: 'Edit fee', hidden: !has('FEE_UPDATE'), onSelect: () => setDialog({ item: f }) }, { label: 'Archive fee', danger: true, separatorBefore: true, hidden: !canAdd || f.isActive === false, onSelect: () => setRemoving(f) }]} /> },
  ]
  return (
    <>
      <PageHeader title="Fees" description="The fee catalogue for a session. Bills are made from these." actions={canAdd && st.sessionId ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />Add fee</Button> : undefined} />
      <div className="mb-4 max-w-xs"><Combobox value={st.sessionId} onChange={st.setSessionId} options={st.sessionOptions} loading={st.loading} placeholder="Choose a session" /></div>
      {st.error ? <ErrorState error={st.error} />
        : catalog.isError ? <ErrorState error={catalog.error} onRetry={() => catalog.refetch()} />
        : !st.loading && !st.sessionId ? <EmptyState title="No academic session yet" description="Create a session first, then add its fees." />
        : !catalog.isPending && rows.length === 0 ? <EmptyState title="No fees in this session" description="Add the fees students pay, like tuition or a development levy." action={canAdd ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />Add fee</Button> : undefined} />
        : <DataTable columns={columns} rows={rows} rowKey={(f) => f.id ?? ''} loading={catalog.isPending || st.loading} />}
      <FeeDialog item={dialog?.item ?? null} sessionId={st.sessionId} open={!!dialog} onOpenChange={(o) => !o && setDialog(null)} />
      <ConfirmDialog open={!!removing} onOpenChange={(o) => !o && setRemoving(null)} danger title={`Archive ${removing?.name}?`} confirmLabel="Archive fee" description="It stops being billed. Bills that already include it stay as they are."
        onConfirm={async () => { if (removing?.id) await run(async () => { await archive.mutateAsync({ feeId: removing.id! }); await refresh(getGetBranchCatalogQueryKey({ academicSessionId: st.sessionId })) }, 'Fee archived.') }} />
    </>
  )
}
