import { useState } from 'react'
import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { Plus, Unlink } from 'lucide-react'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { StudentPicker } from '@/features/shared/student-picker'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { fullName } from '@/lib/format'
import { useListParents } from '@/lib/api/generated/endpoints/user-controller/user-controller'
import { getListLinkedChildrenQueryKey, useHasChildrenLinked, useLinkParentMatrix, useListLinkedChildren, useUnlinkParentMatrix } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import type { LinkedChildResponse, UserResponse } from '@/lib/api/generated/model'
import { DataTable, Pagination, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Skeleton } from '@/components/ui/primitives'
import { Select, Switch } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { apiRequest } from '@/lib/api/mutator'

type BranchOption = { id: string; name: string }

const PAGE_SIZE = 20
const RELATIONSHIPS = [['MOTHER', 'Mother'], ['FATHER', 'Father'], ['GUARDIAN', 'Guardian']] as const
const relLabel = (r?: string) => RELATIONSHIPS.find(([v]) => v === r)?.[1] ?? r ?? ''

function LinkDialog({ parent, onClose }: { parent: UserResponse | null; onClose: () => void }) {
  const link = useLinkParentMatrix(), run = useRun(), refresh = useRefresh()
  const [studentId, setStudentId] = useState('')
  const [studentName, setStudentName] = useState('')
  const [relationship, setRelationship] = useState<'MOTHER' | 'FATHER' | 'GUARDIAN'>('MOTHER')
  const [primary, setPrimary] = useState(false)
  const [touched, setTouched] = useState(false)
  const [busy, setBusy] = useState(false)
  const name = parent ? fullName(parent) : ''
  const close = () => { setStudentId(''); setStudentName(''); setTouched(false); setPrimary(false); onClose() }
  const go = async () => {
    setTouched(true)
    if (!studentId || !parent?.id) return
    setBusy(true)
    const ok = await run(async () => { await link.mutateAsync({ data: { parentUserId: parent.id!, studentProfileId: studentId, relationship, isPrimaryContact: primary } }); await refresh(getListLinkedChildrenQueryKey(parent.id!)) }, `${name} is now linked to ${studentName}.`)
    setBusy(false)
    if (ok) close()
  }
  return (
    <Modal open={!!parent} onOpenChange={(o) => !o && close()} size="sm" title={`Link ${name} to a student`} description="Linked parents can follow this student in the parent portal."
      footer={<><Button variant="secondary" onClick={close} disabled={busy}>Cancel</Button><Button onClick={go} loading={busy}>Link student</Button></>}>
      <div className="space-y-4">
        <Field id="pl-student" label="Student" required error={touched && !studentId ? 'Choose a student' : undefined}>{(a) => <StudentPicker id={a.id} invalid={a['aria-invalid']} value={studentId} onChange={(id, label) => { setStudentId(id); setStudentName(label) }} enabled={!!parent} />}</Field>
        <Field id="pl-rel" label="Relationship" required>{(a) => <Select {...a} value={relationship} onChange={(e) => setRelationship(e.target.value as typeof relationship)}>{RELATIONSHIPS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}</Select>}</Field>
        <div className="flex items-center justify-between"><div><p className="text-sm font-medium text-ink">Primary contact</p><p className="text-xs text-ink-3">The first person the school reaches out to.</p></div><Switch label="Primary contact" checked={primary} onCheckedChange={setPrimary} /></div>
      </div>
    </Modal>
  )
}

function LinkedStudentsDialog({ parent, onClose, onLink }: { parent: UserResponse | null; onClose: () => void; onLink: () => void }) {
  const { has } = usePermissions()
  const run = useRun(), refresh = useRefresh()
  const unlink = useUnlinkParentMatrix()
  const id = parent?.id ?? ''
  const children = useListLinkedChildren(id, { query: { enabled: !!id, retry: false } })
  const [removing, setRemoving] = useState<LinkedChildResponse | null>(null)
  const name = parent ? fullName(parent) : ''
  const rows = children.data ?? []
  // GET /parents/{id}/has-children: only asked when this branch shows nobody, to tell "no students at all" from "students elsewhere".
  const anywhere = useHasChildrenLinked(id, { query: { enabled: !!id && children.isSuccess && rows.length === 0, retry: false } })
  const linkedElsewhere = anywhere.data === true
  return (
    <>
      <Modal open={!!parent} onOpenChange={(o) => !o && onClose()} title={`${name}'s students`} description="Students in this branch that this parent is linked to."
        footer={<>{has('PARENT_CREATE') && <Button variant="secondary" onClick={onLink}><Plus className="h-4 w-4" aria-hidden />Link another student</Button>}<Button onClick={onClose}>Done</Button></>}>
        {children.isError ? <ErrorState error={children.error} onRetry={() => children.refetch()} />
          : children.isPending ? <Skeleton className="h-24 w-full" />
          : rows.length === 0 ? <EmptyState title="No linked students in this branch" description={linkedElsewhere ? "This parent is linked to students in another branch. Link a student here so they can follow them in this branch too." : "Link a student so this parent can follow them."} />
          : <Card className="divide-y divide-line">{rows.map((c) => (
              <div key={c.studentProfileId} className="flex items-center gap-3 p-4">
                <div className="min-w-0 flex-1">
                  <p className="font-medium text-ink">{fullName(c)}</p>
                  <p className="text-xs text-ink-3"><span className="font-mono">{c.admissionNumber}</span>{c.classSectionName ? ` · ${c.classSectionName}` : ''}</p>
                </div>
                <div className="flex flex-wrap items-center justify-end gap-1.5">
                  {c.relationship && <Badge>{relLabel(c.relationship)}</Badge>}
                  {c.isPrimaryContact && <Badge tone="brand">Primary contact</Badge>}
                </div>
                {has('PARENT_UPDATE') && <Button variant="ghost" size="sm" aria-label={`Unlink ${fullName(c)}`} onClick={() => setRemoving(c)}><Unlink className="h-4 w-4" aria-hidden /></Button>}
              </div>))}</Card>}
      </Modal>
      <ConfirmDialog open={!!removing} onOpenChange={(o) => !o && setRemoving(null)} danger title={`Unlink ${removing ? fullName(removing) : ''}?`} confirmLabel="Unlink student"
        description={<>{name} will stop seeing <b>{removing ? fullName(removing) : ''}</b> in the parent portal. The student's records are not affected.</>}
        onConfirm={async () => { if (removing?.studentProfileId && id) await run(async () => { await unlink.mutateAsync({ parentId: id, studentId: removing.studentProfileId! }); await refresh(getListLinkedChildrenQueryKey(id)) }, 'Student unlinked.') }} />
    </>
  )
}

export function ParentsPage() {
  const { has } = usePermissions()
  const { date } = useLocale()
  const [page, setPage] = useState(0)
  const [branchId, setBranchId] = useState<string | undefined>(undefined)
  const [viewing, setViewing] = useState<UserResponse | null>(null)
  const [linking, setLinking] = useState<UserResponse | null>(null)

  const { data: branches } = useQuery({
    queryKey: ['branches'],
    queryFn: () => apiRequest<BranchOption[]>({ url: '/branches', method: 'GET' }),
    staleTime: 5 * 60 * 1000,
  })

  const list = useListParents({ page, size: PAGE_SIZE, branchId: branchId || undefined }, { query: { placeholderData: keepPreviousData } })
  const rows = list.data?.content ?? []
  const columns: Column<UserResponse>[] = [
    { header: 'Parent or guardian', primary: true, cell: (u) => <div><p className="font-medium text-ink">{fullName(u)}</p><p className="text-xs text-ink-3">{u.email}</p></div> },
    { header: 'Phone', cell: (u) => u.phone || '-' },
    { header: 'Status', cell: (u) => <Badge tone={u.isActive === false ? 'warn' : 'ok'}>{u.isActive === false ? 'Disabled' : 'Active'}</Badge> },
    { header: 'Added', cell: (u) => date(u.createdAt) },
    { header: '', className: 'w-10 text-right', cell: (u) => <RowMenu label={fullName(u)} actions={[{ label: 'Linked students', hidden: !has('PARENT_VIEW'), onSelect: () => setViewing(u) }, { label: 'Link to a student', hidden: !has('PARENT_CREATE'), onSelect: () => setLinking(u) }]} /> },
  ]
  return (
    <>
      <PageHeader title="Parents & guardians" description={branchId ? 'Parents linked to students in the selected branch.' : 'Users with the parent role and parents linked to students across the school.'} />
      <div className="mb-4 flex flex-wrap items-center gap-3">
        <div className="w-full max-w-xs">
          <Field id="parents-branch-filter" label="Branch">
            {(a) => (
              <Select
                {...a}
                value={branchId ?? ''}
                onChange={(e) => {
                  const v = e.target.value
                  setBranchId(v ? v : undefined)
                  setPage(0)
                }}
              >
                <option value="">All branches</option>
                {(branches ?? []).map((b) => (
                  <option key={b.id} value={b.id}>{b.name}</option>
                ))}
              </Select>
            )}
          </Field>
        </div>
      </div>
      {list.isError ? <ErrorState error={list.error} onRetry={() => list.refetch()} />
        : !list.isPending && rows.length === 0 ? <EmptyState title="No parents yet" description={branchId ? 'No parents linked to students in this branch.' : 'Create a user with the parent role and link them to students, or check other branches.'} />
        : <>
            <div className={list.isPlaceholderData ? 'opacity-60 transition-opacity' : ''}><DataTable columns={columns} rows={rows} rowKey={(u) => u.id ?? u.email ?? ''} loading={list.isPending} onRowClick={has('PARENT_VIEW') ? setViewing : undefined} rowLabel={(u) => `Linked students of ${fullName(u)}`} /></div>
            <Pagination page={page} meta={list.data?.page} size={PAGE_SIZE} onPage={setPage} />
          </>}
      <LinkedStudentsDialog parent={viewing} onClose={() => setViewing(null)} onLink={() => { setLinking(viewing); setViewing(null) }} />
      <LinkDialog parent={linking} onClose={() => setLinking(null)} />
    </>
  )
}
