import { useEffect, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Plus } from 'lucide-react'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { TIMEZONES } from './validate'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { usePlan } from '@/lib/api/subscription'
import { ENTITLEMENTS } from '@/lib/permissions/entitlements'
import { getGetCampusesQueryKey, useGetCampuses, useProvisionCampus, useUpdateCampusDetails } from '@/lib/api/generated/endpoints/branch-controller/branch-controller'
import type { BranchResponse as Branch } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Badge, Field, Input } from '@/components/ui/primitives'
import { Combobox } from '@/components/ui/controls'
import { ConfirmDialog } from '@/components/ui/dialog'
import { api } from '@/lib/api/client'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

// Mirrors BranchCreateRequest / BranchUpdateRequest: only the name is required.
const schema = z.object({
  name: z.string().trim().min(1, 'Enter a branch name'),
  code: z.string().trim().max(20, 'Branch code must be 20 characters or fewer').regex(/^[A-Za-z0-9-]*$/, 'Only letters, numbers, and hyphens').optional(),
  address: z.string().trim().optional(),
  timezone: z.string().optional(),
})
type Values = z.infer<typeof schema>
type BranchRow = Branch & { isArchived?: boolean }
type BranchConfirm = { kind: 'setDefault' | 'archive' | 'restore'; branch: BranchRow }

function BranchDialog({ item, open, onOpenChange }: { item: Branch | null; open: boolean; onOpenChange: (o: boolean) => void }) {
  const create = useProvisionCampus(), update = useUpdateCampusDetails(), run = useRun(), refresh = useRefresh()
  const { register, handleSubmit, reset, setValue, watch, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { name: '', code: '', address: '', timezone: '' } })
  useEffect(() => { if (open) reset({ name: item?.name ?? '', code: item?.code ?? '', address: item?.address ?? '', timezone: item?.timezone ?? '' }) }, [open, item, reset])
  const submit = handleSubmit(async (v) => {
    const normalizedCode = v.code?.trim() ? v.code.trim().toUpperCase() : undefined
    const data = {
      name: v.name,
      code: item ? (v.code?.trim() ? v.code.trim().toUpperCase() : null as any) : normalizedCode,
      address: v.address || undefined,
      timezone: v.timezone || undefined,
    }
    const ok = await run(async () => { if (item?.id) await update.mutateAsync({ branchId: item.id, data }); else await create.mutateAsync({ data }); await refresh(getGetCampusesQueryKey()) }, item ? 'Branch saved.' : 'Branch added.')
    if (ok) onOpenChange(false)
  })
  return (
    <Modal open={open} onOpenChange={onOpenChange} size="sm" title={item ? 'Edit branch' : 'Add a branch'} description={item ? undefined : 'A new campus of your school. People can be given roles in it afterwards.'}
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button form="branch-form" type="submit" loading={isSubmitting}>{item ? 'Save branch' : 'Add branch'}</Button></>}>
      <form id="branch-form" onSubmit={submit} noValidate className="space-y-4">
        <Field id="br-name" label="Name" required error={errors.name?.message}>{(a) => <Input {...a} autoFocus {...register('name')} />}</Field>
        <Field id="br-code" label="Branch code" hint="e.g. PRI, SEC, MAIN. Letters, numbers and hyphens (up to 20 chars). Used in admission numbers when {BRANCH} format is chosen." error={errors.code?.message}>
          {(a) => <Input {...a} className="font-mono uppercase" placeholder="e.g. MAIN" {...register('code')} />}
        </Field>
        <Field id="br-address" label="Address" error={errors.address?.message}>{(a) => <Input {...a} autoComplete="off" {...register('address')} />}</Field>
        <Field id="br-tz" label="Time zone" hint="Used for dates and times in this branch.">{(a) => <Combobox id={a.id} value={watch('timezone') ?? ''} onChange={(v) => setValue('timezone', v, { shouldDirty: true })} options={TIMEZONES.map((z) => ({ value: z, label: z }))} clearable placeholder="Search time zones…" />}</Field>
      </form>
    </Modal>
  )
}

export function BranchesPage() {
  const { has } = usePermissions()
  const plan = usePlan()
  const list = useGetCampuses()
  const run = useRun(), refresh = useRefresh()
  const [dialog, setDialog] = useState<{ item: Branch | null } | null>(null)
  const [confirm, setConfirm] = useState<BranchConfirm | null>(null)
  const rows = (list.data ?? []) as BranchRow[]

  const perform = async () => {
    if (!confirm) return
    const id = confirm.branch.id!
    await run(async () => {
      if (confirm.kind === 'setDefault') await api.post(`/branches/${id}/set-default`)
      else if (confirm.kind === 'archive') await api.delete(`/branches/${id}`)
      else await api.post(`/branches/${id}/restore`)
      await refresh(getGetCampusesQueryKey())
    }, confirm.kind === 'setDefault' ? `${confirm.branch.name} is now the main branch.` : confirm.kind === 'archive' ? 'Branch archived.' : 'Branch restored.')
  }
  const branchesAtLimit = plan.atLimit(ENTITLEMENTS.MAX_BRANCHES) && rows.length > 0
  const columns: Column<BranchRow>[] = [
    { header: 'Branch', primary: true, cell: (b) => <span className="flex items-center gap-2 font-medium text-ink">{b.name}{b.isDefault && <Badge tone="brand">Main</Badge>}{b.isArchived && <Badge>Archived</Badge>}</span> },
    { header: 'Code', cell: (b) => b.code ? <span className="rounded bg-surface-2 px-1.5 py-0.5 font-mono text-xs font-medium text-ink">{b.code}</span> : <span className="text-ink-3">-</span> },
    { header: 'Address', cell: (b) => b.address || '-' },
    { header: 'Time zone', cell: (b) => b.timezone || '-' },
    { header: '', className: 'w-10 text-right', cell: (b) => <RowMenu label={b.name ?? 'branch'} actions={[
      { label: 'Edit branch', hidden: !has('BRANCH_UPDATE') || !!b.isArchived, onSelect: () => setDialog({ item: b }) },
      { label: 'Set as main', hidden: !has('BRANCH_UPDATE') || !!b.isDefault || !!b.isArchived, onSelect: () => setConfirm({ kind: 'setDefault', branch: b }) },
      { label: 'Restore branch', hidden: !has('BRANCH_UPDATE') || !b.isArchived, onSelect: () => setConfirm({ kind: 'restore', branch: b }) },
      { label: 'Archive branch', danger: true, separatorBefore: true, hidden: !has('BRANCH_DELETE') || !!b.isDefault || !!b.isArchived, onSelect: () => setConfirm({ kind: 'archive', branch: b }) },
    ]} /> },
  ]
  return (
    <>
      <PageHeader title="Branches" description="The campuses of your school. People switch between them from the top bar."
        actions={has('BRANCH_CREATE') && !branchesAtLimit ? <Button onClick={() => setDialog({ item: null })}><Plus className="h-4 w-4" aria-hidden />Add branch</Button> : undefined} />
      {has('BRANCH_CREATE') && branchesAtLimit && (
        <p className="mb-3 rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">Your plan's branch limit has been reached. Upgrade to add more campuses.</p>
      )}
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title="No branches yet" />
        : <DataTable columns={columns} rows={rows} rowKey={(b) => b.id ?? ''} loading={list.isPending} />}
      <BranchDialog item={dialog?.item ?? null} open={!!dialog} onOpenChange={(o) => !o && setDialog(null)} />
      <ConfirmDialog
        open={!!confirm}
        onOpenChange={(o) => !o && setConfirm(null)}
        danger={confirm?.kind === 'archive'}
        title={confirm && confirm.kind === 'setDefault' ? `Make ${confirm.branch.name} the main branch?` : confirm && confirm.kind === 'archive' ? `Archive ${confirm.branch.name}?` : `Restore ${confirm?.branch.name ?? 'branch'}?`}
        confirmLabel={confirm?.kind === 'setDefault' ? 'Set as main' : confirm?.kind === 'archive' ? 'Archive branch' : 'Restore branch'}
        description={confirm?.kind === 'setDefault' ? 'The previous main branch loses the Main badge. The change affects every school that uses this campus as its default.' : confirm?.kind === 'archive' ? 'The branch is hidden from active lists but its records stay intact. Choose another main branch first.' : 'The branch returns to the active list.'}
        onConfirm={perform}
      />
    </>
  )
}
