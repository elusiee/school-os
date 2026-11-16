import { useEffect, useMemo, useState } from 'react'
import { keepPreviousData } from '@tanstack/react-query'
import { Lock, LockOpen, Plus, Trash2 } from 'lucide-react'
import { useSessionTerm } from '@/features/academics/options'
import { RowMenu, useRefresh, useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useListClasses, useListSubjects } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { getGetAssessmentsQueryKey, useConfigureWeights, useGetAssessments } from '@/lib/api/generated/endpoints/grading-controller/grading-controller'
import { useLockAssessmentConfig, useLockAssessmentConfigs, useUnlockAssessmentConfig, useUpdateAssessmentConfig } from '@/lib/api/generated/endpoints/assessment-config-controller/assessment-config-controller'
import type { AssessmentConfigResponse } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { Combobox } from '@/components/ui/controls'
import { EmptyState, ErrorState } from '@/components/ui/states'
import { cn } from '@/lib/utils'

interface Row { name: string; weight: string; max: string }
const PRESET: Row[] = [{ name: 'CA 1', weight: '20', max: '20' }, { name: 'CA 2', weight: '20', max: '20' }, { name: 'Exam', weight: '60', max: '60' }]
const num = (v: string) => (v.trim() === '' ? NaN : Number(v))

function SetupDialog({ open, onOpenChange, termId, classId }: { open: boolean; onOpenChange: (o: boolean) => void; termId: string; classId: string }) {
  const classes = useListClasses(undefined, { query: { enabled: open, staleTime: 60_000 } })
  const subjects = useListSubjects(undefined, { query: { enabled: open, staleTime: 60_000 } })
  const save = useConfigureWeights(), run = useRun(), refresh = useRefresh()
  const [cls, setCls] = useState(classId)
  const [picked, setPicked] = useState<string[]>([])
  const [rows, setRows] = useState<Row[]>(PRESET)
  const [touched, setTouched] = useState(false)
  useEffect(() => { if (open) { setCls(classId); setPicked([]); setRows(PRESET); setTouched(false) } }, [open, classId])
  const total = rows.reduce((s, r) => s + (Number.isFinite(num(r.weight)) ? num(r.weight) : 0), 0)
  const rowBad = (r: Row) => !r.name.trim() || !(num(r.weight) > 0) || !(num(r.max) > 0)
  const names = rows.map((r) => r.name.trim().toLowerCase())
  const errors = [
    !cls && 'Choose a class', picked.length === 0 && 'Choose at least one subject',
    rows.some(rowBad) && 'Every assessment needs a name, a weight and a maximum score above zero',
    new Set(names).size !== names.length && 'Assessment names must be different from each other',
    Math.abs(total - 100) > 0.001 && `Weights must add up to exactly 100% (now ${Math.round(total * 100) / 100}%)`,
  ].filter(Boolean) as string[]
  const subjectOptions = (subjects.data ?? []).filter((s) => s.id && s.isActive !== false)
  const go = async () => {
    setTouched(true)
    if (errors.length) return
    const ok = await run(async () => {
      await save.mutateAsync({ data: { termId, classId: cls, subjectIds: picked, items: rows.map((r, i) => ({ name: r.name.trim(), weightPercentage: num(r.weight), maxScore: num(r.max), sequence: i + 1 })) } })
      await refresh(getGetAssessmentsQueryKey())
    }, 'Assessments saved.')
    if (ok) onOpenChange(false)
  }
  return (
    <Modal open={open} onOpenChange={onOpenChange} size="lg" title="Set up assessments" description="Choose the class and subjects, then list the assessments students are graded on. The same setup is applied to every subject you pick."
      footer={<><Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button><Button onClick={go} loading={save.isPending}>Save assessments</Button></>}>
      <div className="space-y-5">
        <Field id="su-class" label="Class" required>{(a) => <Combobox id={a.id} value={cls} onChange={setCls} loading={classes.isPending} options={(classes.data ?? []).filter((c) => c.id && c.isActive !== false).map((c) => ({ value: c.id!, label: c.name ?? 'Class' }))} placeholder="Choose a class" />}</Field>
        <fieldset>
          <legend className="mb-2 text-sm font-medium text-ink">Subjects <span className="text-danger">*</span></legend>
          <div className="flex flex-wrap gap-2">
            {subjectOptions.map((s) => { const on = picked.includes(s.id!); return <button key={s.id} type="button" role="checkbox" aria-checked={on} onClick={() => setPicked((p) => (on ? p.filter((x) => x !== s.id) : [...p, s.id!]))} className={cn('rounded-full border px-3 py-1.5 text-sm transition-colors', on ? 'border-brand bg-brand-soft text-brand' : 'border-line text-ink-2 hover:bg-surface-2')}>{s.name}</button> })}
            {!subjects.isPending && subjectOptions.length === 0 && <p className="text-sm text-ink-3">No subjects yet. Add them in Academics first.</p>}
          </div>
          {subjectOptions.length > 1 && <button type="button" className="mt-2 text-xs font-medium text-brand hover:underline" onClick={() => setPicked(picked.length === subjectOptions.length ? [] : subjectOptions.map((s) => s.id!))}>{picked.length === subjectOptions.length ? 'Clear all' : 'Select all subjects'}</button>}
        </fieldset>
        <div>
          <div className="mb-2 flex items-center justify-between"><p className="text-sm font-medium text-ink">Assessments</p><button type="button" className="text-xs font-medium text-brand hover:underline" onClick={() => setRows(PRESET)}>Use CA 1, CA 2 and Exam (20 / 20 / 60)</button></div>
          <div className="grid grid-cols-[1fr_5.5rem_5.5rem_2.25rem] gap-2 text-xs text-ink-3"><span>Name</span><span>Weight %</span><span>Max score</span><span /></div>
          {rows.map((r, i) => (
            <div key={i} className="mt-2 grid grid-cols-[1fr_5.5rem_5.5rem_2.25rem] gap-2">
              <Input aria-label={`Assessment ${i + 1} name`} value={r.name} onChange={(e) => setRows((x) => x.map((y, k) => (k === i ? { ...y, name: e.target.value } : y)))} />
              <Input aria-label={`Assessment ${i + 1} weight`} type="number" min="0" value={r.weight} onChange={(e) => setRows((x) => x.map((y, k) => (k === i ? { ...y, weight: e.target.value } : y)))} />
              <Input aria-label={`Assessment ${i + 1} maximum score`} type="number" min="0" value={r.max} onChange={(e) => setRows((x) => x.map((y, k) => (k === i ? { ...y, max: e.target.value } : y)))} />
              <Button variant="ghost" aria-label={`Remove assessment ${i + 1}`} disabled={rows.length === 1} onClick={() => setRows((x) => x.filter((_, k) => k !== i))}><Trash2 className="h-4 w-4" aria-hidden /></Button>
            </div>
          ))}
          <div className="mt-3 flex items-center justify-between">
            <Button variant="secondary" onClick={() => setRows((x) => [...x, { name: '', weight: '', max: '' }])}><Plus className="h-4 w-4" aria-hidden />Add assessment</Button>
            <Badge tone={Math.abs(total - 100) < 0.001 ? 'ok' : 'warn'}>Total {Math.round(total * 100) / 100}%</Badge>
          </div>
        </div>
        {touched && errors.length > 0 && <ul role="alert" className="list-disc rounded-lg border border-danger/30 bg-danger-soft py-2 pl-7 pr-3 text-sm text-danger">{errors.map((e) => <li key={e}>{e}</li>)}</ul>}
      </div>
    </Modal>
  )
}

function EditDialog({ cfg, onClose }: { cfg: AssessmentConfigResponse | null; onClose: () => void }) {
  const update = useUpdateAssessmentConfig(), run = useRun(), refresh = useRefresh()
  const [v, setV] = useState({ name: '', weight: '', max: '', sequence: '' })
  useEffect(() => { if (cfg) setV({ name: cfg.name ?? '', weight: String(cfg.weightPercentage ?? ''), max: String(cfg.maxScore ?? ''), sequence: String(cfg.sequence ?? '') }) }, [cfg])
  const bad = !v.name.trim() || !(num(v.weight) > 0) || !(num(v.max) > 0)
  return (
    <Modal open={!!cfg} onOpenChange={(o) => !o && onClose()} size="sm" title={`Edit ${cfg?.name ?? 'assessment'}`} description="Changing one weight means the others must change too, so the total stays 100%."
      footer={<><Button variant="secondary" onClick={onClose}>Cancel</Button><Button disabled={bad} loading={update.isPending} onClick={async () => { if (cfg?.id && await run(async () => { await update.mutateAsync({ configId: cfg.id!, data: { name: v.name.trim(), weightPercentage: num(v.weight), maxScore: num(v.max), sequence: Number(v.sequence) || undefined } }); await refresh(getGetAssessmentsQueryKey()) }, 'Assessment updated.')) onClose() }}>Save</Button></>}>
      <div className="space-y-4">
        <Field id="ec-name" label="Name" required>{(a) => <Input {...a} value={v.name} onChange={(e) => setV({ ...v, name: e.target.value })} />}</Field>
        <div className="grid grid-cols-3 gap-3">
          <Field id="ec-w" label="Weight %" required>{(a) => <Input {...a} type="number" value={v.weight} onChange={(e) => setV({ ...v, weight: e.target.value })} />}</Field>
          <Field id="ec-m" label="Max score" required>{(a) => <Input {...a} type="number" value={v.max} onChange={(e) => setV({ ...v, max: e.target.value })} />}</Field>
          <Field id="ec-s" label="Order">{(a) => <Input {...a} type="number" value={v.sequence} onChange={(e) => setV({ ...v, sequence: e.target.value })} />}</Field>
        </div>
      </div>
    </Modal>
  )
}

export function SetupTab() {
  const { has } = usePermissions()
  const run = useRun(), refresh = useRefresh()
  const st = useSessionTerm()
  const classes = useListClasses(undefined, { query: { staleTime: 60_000 } })
  const [classId, setClassId] = useState('')
  const [setup, setSetup] = useState(false), [editing, setEditing] = useState<AssessmentConfigResponse | null>(null)
  const [confirm, setConfirm] = useState<{ kind: 'unlock'; cfg: AssessmentConfigResponse } | { kind: 'lockAll' } | null>(null)
  const q = useGetAssessments({ criteria: { termId: st.termId, classId: classId || undefined }, page: 0, size: 100 }, { query: { enabled: !!st.termId, placeholderData: keepPreviousData } })
  const lock = useLockAssessmentConfig(), unlock = useUnlockAssessmentConfig(), lockAll = useLockAssessmentConfigs()
  const rows = useMemo(() => [...(q.data?.content ?? [])].sort((a, b) => (a.className ?? '').localeCompare(b.className ?? '') || (a.subjectName ?? '').localeCompare(b.subjectName ?? '') || (a.sequence ?? 0) - (b.sequence ?? 0)), [q.data])
  const groups = useMemo(() => { const m = new Map<string, AssessmentConfigResponse[]>(); for (const r of rows) { const k = `${r.className ?? ''}|${r.subjectName ?? ''}`; m.set(k, [...(m.get(k) ?? []), r]) } return [...m.values()] }, [rows])
  const reload = () => refresh(getGetAssessmentsQueryKey())
  const termClosed = st.terms.find((t) => t.id === st.termId)?.status !== 'ACTIVE'

  const columns: Column<AssessmentConfigResponse>[] = [
    { header: 'Assessment', primary: true, cell: (c) => <span className="font-medium text-ink">{c.name}</span> },
    { header: 'Weight', cell: (c) => `${c.weightPercentage}%` },
    { header: 'Max score', cell: (c) => c.maxScore },
    { header: 'Status', cell: (c) => <Badge tone={c.isLocked ? 'ok' : 'warn'}>{c.isLocked ? 'Locked' : 'Not locked'}</Badge> },
    { header: '', className: 'w-10 text-right', cell: (c) => <RowMenu label={c.name ?? 'assessment'} actions={[
      { label: 'Edit', hidden: !has('ASSESSMENT_CONFIG_UPDATE') || !!c.isLocked, onSelect: () => setEditing(c) },
      { label: 'Lock', hidden: !has('ASSESSMENT_CONFIG_LOCK') || !!c.isLocked, onSelect: () => void run(async () => { await lock.mutateAsync({ configId: c.id! }); await reload() }, `${c.name} locked.`) },
      { label: 'Unlock', hidden: !has('ASSESSMENT_CONFIG_UNLOCK') || !c.isLocked, onSelect: () => setConfirm({ kind: 'unlock', cfg: c }) },
    ]} /> },
  ]
  return (
    <>
      <div className="mb-4 flex flex-wrap items-end gap-3">
        <div className="w-52"><Field id="gs-session" label="Session">{(a) => <Combobox id={a.id} value={st.sessionId} onChange={st.setSessionId} options={st.sessionOptions} loading={st.loading} />}</Field></div>
        <div className="w-52"><Field id="gs-term" label="Term">{(a) => <Combobox id={a.id} value={st.termId} onChange={st.setTermId} options={st.termOptions} loading={st.loading} placeholder="Choose a term" />}</Field></div>
        <div className="w-52"><Field id="gs-class" label="Class">{(a) => <Combobox id={a.id} value={classId} onChange={setClassId} loading={classes.isPending} clearable placeholder="All classes" options={(classes.data ?? []).filter((c) => c.id && c.isActive !== false).map((c) => ({ value: c.id!, label: c.name ?? 'Class' }))} />}</Field></div>
        <span className="flex-1" />
        {has('ASSESSMENT_CONFIG_LOCK') && classId && <Button variant="secondary" onClick={() => setConfirm({ kind: 'lockAll' })}><Lock className="h-4 w-4" aria-hidden />Lock this class</Button>}
        {has('ASSESSMENT_CONFIG_MANAGE') && st.termId && <Button onClick={() => setSetup(true)}><Plus className="h-4 w-4" aria-hidden />Set up assessments</Button>}
      </div>
      {termClosed && st.termId && <p className="mb-4 rounded-lg border border-warn/30 bg-warn-soft px-3 py-2 text-sm text-ink-2">This term is locked or archived, so its assessments can no longer change.</p>}
      {st.error ? <ErrorState error={st.error} /> : q.isError ? <ErrorState error={q.error} onRetry={() => q.refetch()} />
        : !st.termId && !st.loading ? <EmptyState title="Choose a term" description="Assessments belong to a term." />
        : !q.isPending && rows.length === 0 ? <EmptyState title="No assessments yet" description="Set up the assessments, like CA 1, CA 2 and Exam, then lock them so teachers can enter scores." action={has('ASSESSMENT_CONFIG_MANAGE') ? <Button onClick={() => setSetup(true)}><Plus className="h-4 w-4" aria-hidden />Set up assessments</Button> : undefined} />
        : <div className="space-y-5">
            {groups.map((g) => {
              const all = g.every((c) => c.isLocked), total = g.reduce((s, c) => s + (c.weightPercentage ?? 0), 0)
              return (
                <section key={g[0].id} aria-label={`${g[0].className} ${g[0].subjectName}`}>
                  <div className="mb-2 flex items-center gap-2"><h3 className="text-sm font-semibold text-ink">{g[0].subjectName ?? 'Subject'}</h3><span className="text-xs text-ink-3">{g[0].className}</span>{all ? <Badge tone="ok"><Lock className="mr-1 h-3 w-3" aria-hidden />Locked</Badge> : <Badge tone="warn"><LockOpen className="mr-1 h-3 w-3" aria-hidden />Not locked</Badge>}<span className="flex-1" /><span className={cn('text-xs', Math.abs(total - 100) < 0.001 ? 'text-ink-3' : 'text-danger')}>Total {total}%</span></div>
                  <Card className="overflow-hidden p-0"><DataTable columns={columns} rows={g} rowKey={(c) => c.id ?? ''} /></Card>
                </section>
              )
            })}
          </div>}
      <SetupDialog open={setup} onOpenChange={setSetup} termId={st.termId} classId={classId} />
      <EditDialog cfg={editing} onClose={() => setEditing(null)} />
      <ConfirmDialog open={confirm?.kind === 'unlock'} onOpenChange={(o) => !o && setConfirm(null)} danger title={`Unlock ${confirm?.kind === 'unlock' ? confirm.cfg.name : ''}?`} confirmLabel="Unlock" description="Unlocking lets the setup be changed again. Scores already entered stay, but check them afterwards."
        onConfirm={async () => { if (confirm?.kind === 'unlock' && confirm.cfg.id) await run(async () => { await unlock.mutateAsync({ configId: confirm.cfg.id! }); await reload() }, 'Assessment unlocked.') }} />
      <ConfirmDialog open={confirm?.kind === 'lockAll'} onOpenChange={(o) => !o && setConfirm(null)} title="Lock every assessment in this class?" confirmLabel="Lock them" description="Locking confirms the setup so teachers can enter scores. Weights must total exactly 100% for each subject, or the lock is refused."
        onConfirm={async () => { await run(async () => { const r = await lockAll.mutateAsync({ data: { termId: st.termId, classId } }); await reload(); return r }, 'Assessments locked.') }} />
    </>
  )
}
