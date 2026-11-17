import { useRef, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { CheckCircle2, Download, FileSpreadsheet } from 'lucide-react'
import { useSectionOptions, useSessionTerm } from '@/features/academics/options'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { downloadFile } from '@/lib/download'
import { normalizeError } from '@/lib/api/errors'
import { useToasts } from '@/stores/toast'
import { getLoadDirectoryQueryKey, useUploadBulkStudents } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import { Modal } from '@/components/ui/dialog'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/primitives'
import { Combobox, Select } from '@/components/ui/controls'

const MAX_MB = 10

export function BulkUploadDialog({ open, onOpenChange }: { open: boolean; onOpenChange: (o: boolean) => void }) {
  const sections = useSectionOptions(open)
  const st = useSessionTerm(open)
  const upload = useUploadBulkStudents()
  const qc = useQueryClient()
  const toast = useToasts((s) => s.push)
  const { has } = usePermissions()
  const input = useRef<HTMLInputElement>(null)
  const [sectionId, setSectionId] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const [progress, setProgress] = useState(0)
  const [result, setResult] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [downloading, setDownloading] = useState(false)

  const close = (o: boolean) => { if (!o) { setFile(null); setResult(null); setError(null); setProgress(0); setSectionId('') } onOpenChange(o) }
  const pick = (f: File | undefined) => {
    setError(null)
    if (!f) return setFile(null)
    if (!/\.(xlsx|xls)$/i.test(f.name)) { setFile(null); return setError('Please choose an Excel file (.xlsx or .xls). Use the template for the right columns.') }
    if (f.size > MAX_MB * 1024 * 1024) { setFile(null); return setError(`That file is larger than ${MAX_MB} MB.`) }
    setFile(f)
  }
  const ready = !!file && !!sectionId && !!st.termId

  const send = async () => {
    if (!file) return
    setError(null); setProgress(0)
    try {
      const res = await upload.mutateAsync({ data: { file }, params: { classSectionId: sectionId, termId: st.termId }, request: { onUploadProgress: (e: { loaded: number; total?: number }) => setProgress(e.total ? Math.round((e.loaded / e.total) * 100) : 0) } } as never)
      setResult(typeof res === 'string' && res ? res : 'The file was uploaded.')
      await qc.invalidateQueries({ queryKey: getLoadDirectoryQueryKey().slice(0, 1) })
    } catch (e) { setError(normalizeError(e).message) }
  }

  return (
    <Modal
      open={open} onOpenChange={close} title="Bulk upload students" description="Enroll a whole class from one Excel file."
      footer={result ? <Button onClick={() => close(false)}>Done</Button> : <><Button variant="secondary" onClick={() => close(false)} disabled={upload.isPending}>Cancel</Button><Button onClick={send} loading={upload.isPending} disabled={!ready}>Upload students</Button></>}
    >
      {result ? (
        <div role="status" className="flex gap-3 rounded-xl border border-ok/30 bg-ok-soft p-4 text-sm"><CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-ok" aria-hidden /><div><p className="font-medium text-ok">Upload finished</p><p className="mt-1 text-ink-2">{result}</p></div></div>
      ) : (
        <div className="space-y-4">
          {has('STUDENT_EXPORT') ? (
            <div className="flex items-center justify-between gap-3 rounded-xl bg-surface-2 p-3 text-sm">
              <p className="text-ink-2">Start from the template so the columns match.</p>
              <Button variant="secondary" size="sm" loading={downloading} onClick={async () => { setDownloading(true); try { await downloadFile('/students/templates/download', 'student-enrollment-template') } catch (e) { toast(normalizeError(e).message, 'danger') } finally { setDownloading(false) } }}><Download className="h-4 w-4" aria-hidden />Download template</Button>
            </div>
          ) : (
            <p className="rounded-xl bg-surface-2 p-3 text-sm text-ink-2">Your access doesn't include downloading the template. Ask an administrator for it, so the columns match.</p>
          )}
          <p className="text-xs text-ink-3">If your school collects extra information, the template has extra columns with a name in square brackets, such as <span className="font-mono">[blood_group]</span>. Please don't change the text in the square brackets in the header row. The "Custom Fields Guide" sheet explains each column.</p>
          <Field id="bulk-section" label="Class section" required hint="Every student in the file is placed here.">{(a) => <Combobox id={a.id} value={sectionId} onChange={setSectionId} options={sections.options} loading={sections.loading} placeholder="Search class sections…" />}</Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="bulk-session" label="Session" required>{(a) => <Select {...a} value={st.sessionId} onChange={(e) => st.setSessionId(e.target.value)}>{st.sessionOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}</Field>
            <Field id="bulk-term" label="Term" required>{(a) => <Select {...a} value={st.termId} onChange={(e) => st.setTermId(e.target.value)} placeholder="Choose a term">{st.termOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}</Select>}</Field>
          </div>
          <div>
            <p className="mb-1.5 text-sm font-medium text-ink">File <span className="text-danger" aria-hidden>*</span></p>
            <input ref={input} type="file" accept=".xlsx,.xls,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,application/vnd.ms-excel" className="sr-only" id="bulk-file" onChange={(e) => pick(e.target.files?.[0])} />
            <button type="button" onClick={() => input.current?.click()} onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); pick(e.dataTransfer.files?.[0]) }}
              className="flex w-full flex-col items-center gap-1.5 rounded-xl border-2 border-dashed border-line px-4 py-6 text-sm text-ink-2 hover:border-brand">
              <FileSpreadsheet className="h-6 w-6 text-ink-3" aria-hidden />
              {file ? <span className="font-medium text-ink">{file.name} · {(file.size / 1024).toFixed(0)} KB</span> : <span>Choose a file or drop it here</span>}
              <span className="text-xs text-ink-3">Excel (.xlsx or .xls), up to {MAX_MB} MB</span>
            </button>
          </div>
          {upload.isPending && <div role="progressbar" aria-valuenow={progress} aria-valuemin={0} aria-valuemax={100} aria-label="Upload progress" className="h-2 overflow-hidden rounded-full bg-surface-2"><div className="h-full bg-brand transition-all" style={{ width: `${progress}%` }} /></div>}
          {error && <p role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger">{error}</p>}
        </div>
      )}
    </Modal>
  )
}
