import { useEffect, useMemo, useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, Download, FileSpreadsheet, Lock, Trash2, Upload } from 'lucide-react'
import { useSectionOptions, useSessionTerm } from '@/features/academics/options'
import { useRun } from '@/features/shared/actions'
import { useToasts } from '@/stores/toast'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { downloadFile } from '@/lib/download'
import { fullName } from '@/lib/format'
import { normalizeError } from '@/lib/api/errors'
import { useListAssignedSubjects } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useLoadDirectory } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import { useDeleteScoreLifecycle, useEnterSubjectScores, useEnterSubjectScoresBatch, useListSubjectAssessments, useListSubjectScores, useSubmit } from '@/lib/api/generated/endpoints/score-lifecycle-controller/score-lifecycle-controller'
import { useExecuteScoreOverride, useUploadExcelScores, useUploadSubjectExcelScores } from '@/lib/api/generated/endpoints/grading-controller/grading-controller'
import type { ScoreResponse, AssessmentItemResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { ConfirmDialog, Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Combobox } from '@/components/ui/controls'
import { EmptyState, ErrorState } from '@/components/ui/states'
import { cn } from '@/lib/utils'

const key = (studentId: string, configId: string) => `${studentId}|${configId}`
const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms))

function OverrideDialog({ target, onClose, onDone }: { target: { studentId: string; studentName: string; cfg: AssessmentItemResponse; current: number } | null; onClose: () => void; onDone: () => void }) {
  const override = useExecuteScoreOverride(), run = useRun()
  const [score, setScore] = useState(''), [reason, setReason] = useState(''), [touched, setTouched] = useState(false)
  useEffect(() => { if (target) { setScore(String(target.current)); setReason(''); setTouched(false) } }, [target])
  const n = Number(score), bad = score.trim() === '' || !(n >= 0) || n > (target?.cfg.maxScore ?? Infinity)
  return (
    <Modal open={!!target} onOpenChange={(o) => !o && onClose()} size="sm" title={`Change ${target?.cfg.name} for ${target?.studentName}`} description="This score was already submitted. A change is recorded with your name and the reason."
      footer={<><Button variant="secondary" onClick={onClose}>Cancel</Button><Button loading={override.isPending} onClick={async () => {
        setTouched(true)
        if (!target || bad || !reason.trim()) return
        if (await run(async () => { await override.mutateAsync({ params: { studentProfileId: target.studentId, assessmentConfigId: target.cfg.id! }, data: { newScore: n, reason: reason.trim() } }) }, 'Score changed.')) { onDone(); onClose() }
      }}>Change score</Button></>}>
      <div className="space-y-4">
        <Field id="ov-score" label={`New score (out of ${target?.cfg.maxScore})`} required error={touched && bad ? `Enter a score from 0 to ${target?.cfg.maxScore}` : undefined}>{(a) => <Input {...a} type="number" step="0.01" value={score} onChange={(e) => setScore(e.target.value)} />}</Field>
        <Field id="ov-reason" label="Reason" required error={touched && !reason.trim() ? 'Say why the score is changing' : undefined}>{(a) => <Input {...a} value={reason} onChange={(e) => setReason(e.target.value)} />}</Field>
      </div>
    </Modal>
  )
}

export function ScoresTab({ goToSetup }: { goToSetup: () => void }) {
  const { has } = usePermissions()
  const run = useRun(), qc = useQueryClient()
  const sections = useSectionOptions()
  const st = useSessionTerm()
  const [sectionId, setSectionId] = useState(''), [subjectId, setSubjectId] = useState('')
  useEffect(() => setSubjectId(''), [sectionId])

  const subjects = useListAssignedSubjects(sectionId, { query: { enabled: !!sectionId } })
  const ctx = { classSectionId: sectionId, subjectId, termId: st.termId }
  const ready = !!sectionId && !!subjectId && !!st.termId
  const assess = useListSubjectAssessments(ctx, { query: { enabled: ready, retry: false } })
  const existing = useListSubjectScores(ctx, { query: { enabled: ready, retry: false } })
  const roster = useLoadDirectory({ criteria: { classSectionId: sectionId, enrollmentStatus: 'ACTIVE' }, page: 0, size: 300 }, { query: { enabled: ready } })
  const students = useMemo(() => [...(roster.data?.content ?? [])].filter((s) => s.id).sort((a, b) => (a.lastName ?? '').localeCompare(b.lastName ?? '')), [roster.data])
  const sheetName = useMemo(() => {
    const safe = (value?: string) => (value ?? '').replace(/[\\/:*?"<>|]/g, '-').replace(/\s+/g, ' ').trim()
    const section = sections.sections.find((s) => s.id === sectionId)
    const sectionPart = [section?.className, section?.name].filter(Boolean).join(' ')
    const subjectPart = (subjects.data ?? []).find((s) => s.subjectId === subjectId)?.subjectName
    return [st.currentSession?.name, sectionPart, st.currentTerm?.name, subjectPart, 'Scores']
      .map(safe).filter(Boolean).join('-') + '.xlsx'
  }, [sections.sections, sectionId, subjects.data, subjectId, st.currentSession?.name, st.currentTerm?.name])
  const configs = useMemo(() => [...(assess.data?.assessments ?? [])].sort((a, b) => (a.sequence ?? 0) - (b.sequence ?? 0)), [assess.data])
  const saved = useMemo(() => new Map<string, ScoreResponse>((existing.data ?? []).map((s) => [key(s.studentProfileId!, s.assessmentConfigId!), s])), [existing.data])

  const [edits, setEdits] = useState<Record<string, string>>({})
  useEffect(() => setEdits({}), [sectionId, subjectId, st.termId])
  const valueOf = (sid: string, cid: string) => edits[key(sid, cid)] ?? (saved.has(key(sid, cid)) ? String(saved.get(key(sid, cid))!.scoreEarned) : '')
  const invalid = (sid: string, cid: string, max: number) => { const v = edits[key(sid, cid)]; if (v === undefined || v.trim() === '') return false; const n = Number(v); return !(n >= 0) || n > max }
  const dirty = Object.entries(edits).filter(([k, v]) => v.trim() !== '' && v !== String(saved.get(k)?.scoreEarned ?? ''))
  const anyInvalid = students.some((s) => configs.some((c) => invalid(s.id!, c.id!, c.maxScore ?? 0)))

  const reload = () => qc.invalidateQueries({ predicate: (q) => typeof q.queryKey[0] === 'string' && (q.queryKey[0] as string).startsWith('/grading/scores') })
  const batch = useEnterSubjectScoresBatch(), submit = useSubmit()
  const [progress, setProgress] = useState<{ done: number; total: number } | null>(null)
  const enterOne = useEnterSubjectScores(), del = useDeleteScoreLifecycle()
  const [savingRow, setSavingRow] = useState('')
  const [removing, setRemoving] = useState<{ score: ScoreResponse; studentName: string; cfgName: string } | null>(null)
  const [override, setOverride] = useState<{ studentId: string; studentName: string; cfg: AssessmentItemResponse; current: number } | null>(null)

  const save = () => run(async () => {
    const byStudent = new Map<string, { assessmentConfigId: string; scoreEarned: number }[]>()
    for (const [k, v] of dirty) { const [sid, cid] = k.split('|'); byStudent.set(sid, [...(byStudent.get(sid) ?? []), { assessmentConfigId: cid, scoreEarned: Number(v) }]) }
    await batch.mutateAsync({ data: { ...ctx, students: [...byStudent].map(([studentProfileId, scores]) => ({ studentProfileId, scores })) } })
    setEdits({}); await reload()
  }, 'Scores saved.')

  // Save one student's changed boxes on their own (POST /grading/scores/subject).
  const rowEdits = (sid: string) => dirty.filter(([k]) => k.startsWith(`${sid}|`))
  const rowInvalid = (sid: string) => configs.some((c) => invalid(sid, c.id!, c.maxScore ?? 0))
  const saveRow = async (sid: string) => {
    const rows = rowEdits(sid)
    if (rows.length === 0) return
    setSavingRow(sid)
    await run(async () => {
      await enterOne.mutateAsync({ data: { ...ctx, studentProfileId: sid, scores: rows.map(([k, v]) => ({ assessmentConfigId: k.split('|')[1], scoreEarned: Number(v) })) } })
      setEdits((x) => { const n = { ...x }; for (const [k] of rows) delete n[k]; return n })
      await reload()
    }, 'Scores saved.')
    setSavingRow('')
  }

  const toSubmit = [...saved.values()].filter((s) => !s.submitted && s.id)
  const submitAll = async () => {
    setProgress({ done: 0, total: toSubmit.length })
    let done = 0
    try {
      for (let i = 0; i < toSubmit.length; i += 4) {
        const chunk = toSubmit.slice(i, i + 4)
        for (let attempt = 0; ; attempt++) {
          try { await Promise.all(chunk.map((s) => submit.mutateAsync({ id: s.id! }))); break } catch (e) {
            // The backend limits requests per minute, so a long class can hit it. Wait it out once, then give up.
            if (normalizeError(e).status === 429 && attempt < 2) { await sleep(5000); continue }
            throw e
          }
        }
        done += chunk.length; setProgress({ done, total: toSubmit.length })
      }
      useToasts.getState().push(`${done} scores submitted.`, 'ok')
    } catch (e) { useToasts.getState().push(`${normalizeError(e).message} ${done} of ${toSubmit.length} were submitted before it stopped.`, 'danger') }
    setProgress(null); await reload()
  }

  // Excel
  const fileRef = useRef<HTMLInputElement>(null)
  const [singleCfg, setSingleCfg] = useState('')
  const uploadSubject = useUploadSubjectExcelScores(), uploadSingle = useUploadExcelScores()
  const [excelOpen, setExcelOpen] = useState(false)
  const onFile = async (file: File | undefined, single: boolean) => {
    if (!file) return
    let msg = ''
    const ok = await run(async () => { msg = single
        ? await uploadSingle.mutateAsync({ params: { classSectionId: sectionId, assessmentConfigId: singleCfg }, data: { file } })
        : await uploadSubject.mutateAsync({ params: ctx, data: { file } }) }, undefined)
    if (ok) { useToasts.getState().push(msg || 'Scores uploaded.', 'ok'); await reload() }
    if (fileRef.current) fileRef.current.value = ''
  }

  const unlocked = assess.data?.unconfirmedCount ?? 0
  const closed = assess.data && assess.data.termActive === false
  const readOnlyAll = !!closed || !has('SCORE_CREATE')
  const [excelKind, setExcelKind] = useState<'subject' | 'single'>('subject')

  return (
    <>
      <Card className="mb-5 grid gap-4 p-4 sm:grid-cols-2 lg:grid-cols-4">
        <Field id="sc-term" label="Term" required>{(a) => <Combobox id={a.id} value={st.termId} onChange={st.setTermId} options={st.termOptions} loading={st.loading} placeholder="Choose a term" />}</Field>
        <Field id="sc-section" label="Class section" required>{(a) => <Combobox id={a.id} value={sectionId} onChange={setSectionId} options={sections.options} loading={sections.loading} placeholder="Choose a section" />}</Field>
        <Field id="sc-subject" label="Subject" required>{(a) => <Combobox id={a.id} value={subjectId} onChange={setSubjectId} loading={subjects.isPending && !!sectionId} placeholder={sectionId ? 'Choose a subject' : 'Choose a section first'} emptyText="No subjects assigned to this section" options={(subjects.data ?? []).filter((x) => x.subjectId).map((x) => ({ value: x.subjectId!, label: x.subjectName ?? 'Subject', hint: x.teacherName }))} />}</Field>
        <div className="flex items-end">{ready && has('SCORE_UPLOAD') && <Button variant="secondary" className="w-full" onClick={() => setExcelOpen(true)}><FileSpreadsheet className="h-4 w-4" aria-hidden />Excel sheet</Button>}</div>
      </Card>

      {!ready ? <EmptyState title="Choose a term, section and subject" description="The score sheet for that subject opens here, with every assessment as a column." />
        : assess.isError ? <ErrorState error={assess.error} onRetry={() => assess.refetch()} />
        : assess.isPending || roster.isPending || existing.isPending ? <Skeleton className="h-56 w-full" />
        : configs.length === 0 ? <EmptyState title="No assessments set up for this subject" description="Set up and lock the assessments first. Scores can only be entered against locked ones." action={<Button onClick={goToSetup}>Go to assessment setup</Button>} />
        : students.length === 0 ? <EmptyState title="No active students in this section" />
        : (
          <>
            {closed && <p role="status" className="mb-3 flex items-center gap-2 rounded-lg border border-warn/30 bg-warn-soft px-3 py-2 text-sm text-ink-2"><Lock className="h-4 w-4" aria-hidden />This term is locked or archived. Scores are read only.</p>}
            {unlocked > 0 && !closed && <p role="status" className="mb-3 flex items-center gap-2 rounded-lg border border-warn/30 bg-warn-soft px-3 py-2 text-sm text-ink-2"><AlertTriangle className="h-4 w-4 shrink-0" aria-hidden /><span>{unlocked} {unlocked === 1 ? 'assessment is' : 'assessments are'} not locked yet, so {unlocked === 1 ? 'it' : 'they'} will refuse scores. {has('ASSESSMENT_CONFIG_LOCK') && <button type="button" onClick={goToSetup} className="font-medium text-brand hover:underline">Lock them in setup</button>}</span></p>}
            <div className="mb-3 flex flex-wrap items-center gap-2">
              <Badge tone="neutral">{students.length} students</Badge>
              {toSubmit.length > 0 && <Badge tone="warn">{toSubmit.length} not submitted</Badge>}
              {dirty.length > 0 && <Badge tone="brand">{dirty.length} unsaved</Badge>}
              <span className="flex-1" />
              {has('SCORE_SUBMIT') && toSubmit.length > 0 && !closed && <Button variant="secondary" onClick={submitAll} disabled={dirty.length > 0 || !!progress} loading={!!progress}>{progress ? `Submitting ${progress.done}/${progress.total}` : `Submit ${toSubmit.length} scores`}</Button>}
              {!readOnlyAll && <Button onClick={save} disabled={dirty.length === 0 || anyInvalid} loading={batch.isPending}>Save scores</Button>}
            </div>
            {toSubmit.length > 0 && dirty.length === 0 && has('SCORE_SUBMIT') && <p className="mb-3 text-xs text-ink-3">Submitting locks a score so it counts toward report cards. After that it can only be changed with a reason.</p>}
            <Card className="overflow-x-auto p-0">
              <table className="w-full min-w-[32rem] text-sm">
                <thead><tr className="border-b border-line bg-surface-2 text-left text-xs text-ink-3">
                  <th scope="col" className="sticky left-0 z-10 bg-surface-2 px-4 py-2.5 font-medium">Student</th>
                  {configs.map((c) => <th key={c.id} scope="col" className="px-3 py-2.5 text-center font-medium"><span className="block text-ink">{c.name}</span><span>out of {c.maxScore}</span></th>)}
                  {!readOnlyAll && <th scope="col" className="px-3 py-2.5"><span className="sr-only">Save this student</span></th>}
                </tr></thead>
                <tbody className="divide-y divide-line">
                  {students.map((s) => (
                    <tr key={s.id}>
                      <th scope="row" className="sticky left-0 z-10 bg-surface px-4 py-2 text-left font-medium text-ink"><span className="block">{fullName(s)}</span><span className="text-xs font-normal text-ink-3">{s.admissionNumber}</span></th>
                      {configs.map((c) => {
                        const sv = saved.get(key(s.id!, c.id!))
                        const bad = invalid(s.id!, c.id!, c.maxScore ?? 0)
                        if (sv?.submitted) return (
                          <td key={c.id} className="px-3 py-2 text-center">
                            {has('SCORE_UPDATE') ? <button type="button" title="Submitted. Click to change with a reason." className="inline-flex items-center gap-1 rounded-md px-2 py-1 tabular-nums text-ink hover:bg-surface-2" onClick={() => setOverride({ studentId: s.id!, studentName: fullName(s), cfg: c, current: sv.scoreEarned ?? 0 })}><Lock className="h-3 w-3 text-ink-3" aria-hidden />{sv.scoreEarned}</button>
                              : <span className="inline-flex items-center gap-1 tabular-nums text-ink"><Lock className="h-3 w-3 text-ink-3" aria-hidden />{sv.scoreEarned}</span>}
                          </td>
                        )
                        return (
                          <td key={c.id} className="px-2 py-1.5 text-center">
                            <div className="flex items-center justify-center gap-1">
                              <input aria-label={`${c.name} score for ${fullName(s)}`} aria-invalid={bad} disabled={readOnlyAll} inputMode="decimal" type="number" min="0" max={c.maxScore} step="0.01"
                                value={valueOf(s.id!, c.id!)} onChange={(e) => setEdits((x) => ({ ...x, [key(s.id!, c.id!)]: e.target.value }))}
                                className={cn('h-9 w-20 rounded-lg border bg-surface px-2 text-center tabular-nums text-ink outline-none focus:border-brand focus:ring-2 focus:ring-brand/20 disabled:bg-surface-2', bad ? 'border-danger' : edits[key(s.id!, c.id!)] !== undefined ? 'border-brand' : 'border-line')} />
                              {sv && !sv.submitted && has('SCORE_DELETE') && !closed && edits[key(s.id!, c.id!)] === undefined && (
                                <button type="button" aria-label={`Remove ${c.name} score for ${fullName(s)}`} title="Remove this saved score" onClick={() => setRemoving({ score: sv, studentName: fullName(s), cfgName: c.name ?? 'Score' })} className="rounded-md p-1 text-ink-3 hover:bg-surface-2 hover:text-danger"><Trash2 className="h-4 w-4" aria-hidden /></button>
                              )}
                            </div>
                          </td>
                        )
                      })}
                      {!readOnlyAll && (
                        <td className="px-3 py-1.5 text-right">
                          {rowEdits(s.id!).length > 0 && <Button size="sm" variant="secondary" aria-label={`Save scores for ${fullName(s)}`} disabled={rowInvalid(s.id!)} loading={savingRow === s.id} onClick={() => void saveRow(s.id!)}>Save</Button>}
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </Card>
            {anyInvalid && <p role="alert" className="mt-3 text-sm text-danger">Some scores are above the maximum or below zero. Fix the red boxes to save.</p>}
          </>
        )}

      <ConfirmDialog open={!!removing} onOpenChange={(o) => !o && setRemoving(null)} danger title="Remove this saved score?" confirmLabel="Remove score"
        description={removing ? `${removing.cfgName} for ${removing.studentName} (${removing.score.scoreEarned}) will be removed and the box will be empty again.` : ''}
        onConfirm={async () => { const t = removing; if (!t?.score.id) return; await run(async () => { await del.mutateAsync({ id: t.score.id! }); await reload() }, 'Score removed.') }} />
      <OverrideDialog target={override} onClose={() => setOverride(null)} onDone={reload} />
      <Modal open={excelOpen} onOpenChange={setExcelOpen} size="md" title="Excel sheet" description="Fill scores offline in a spreadsheet, then upload it. Only locked assessments are included."
        footer={<Button variant="secondary" onClick={() => setExcelOpen(false)}>Close</Button>}>
        <div className="space-y-5">
          <div className="flex gap-1 rounded-lg bg-surface-2 p-1" role="tablist" aria-label="Sheet type">
            {([['subject', 'Whole subject'], ['single', 'One assessment']] as const).map(([v, l]) => <button key={v} type="button" role="tab" aria-selected={excelKind === v} onClick={() => setExcelKind(v)} className={cn('flex-1 rounded-md px-3 py-1.5 text-sm font-medium', excelKind === v ? 'bg-surface text-ink shadow-sm' : 'text-ink-2')}>{l}</button>)}
          </div>
          {excelKind === 'single' && <Field id="ex-cfg" label="Assessment" required>{(a) => <Combobox id={a.id} value={singleCfg} onChange={setSingleCfg} options={configs.map((c) => ({ value: c.id!, label: `${c.name} (out of ${c.maxScore})` }))} placeholder="Choose an assessment" />}</Field>}
          <p className="text-sm text-ink-2">{excelKind === 'subject' ? 'One sheet with a column for every assessment of this subject, each limited to its own maximum.' : 'A sheet for just one assessment, for example only the exam.'}</p>
          <div className="flex flex-wrap gap-3">
            <Button variant="secondary" disabled={excelKind === 'single' && !singleCfg} onClick={() => run(() => downloadFile(excelKind === 'subject' ? `/grading/templates/subject/download?classSectionId=${sectionId}&subjectId=${subjectId}&termId=${st.termId}` : `/grading/templates/download?classSectionId=${sectionId}&assessmentConfigId=${singleCfg}`, sheetName))}><Download className="h-4 w-4" aria-hidden />Download sheet</Button>
            {has('SCORE_UPLOAD') && !closed && <>
              <input ref={fileRef} type="file" accept=".xlsx,.xls" hidden aria-label="Choose the filled Excel sheet" onChange={(e) => onFile(e.target.files?.[0], excelKind === 'single')} />
              <Button disabled={excelKind === 'single' && !singleCfg} loading={uploadSubject.isPending || uploadSingle.isPending} onClick={() => fileRef.current?.click()}><Upload className="h-4 w-4" aria-hidden />Upload filled sheet</Button>
            </>}
          </div>
        </div>
      </Modal>
    </>
  )
}
