import { useRef } from 'react'
import { Download, Paperclip, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { useRun } from '@/features/shared/actions'
import { normalizeError } from '@/lib/api/errors'
import { saveBlob } from '@/lib/download'
import { download, useUploadSupportTicket } from '@/lib/api/generated/endpoints/support-ticket-controller/support-ticket-controller'
import type { TicketAttachmentResponse } from '@/lib/api/generated/model'
import { formatBytes } from './support-model'

/** Choose files to send with a ticket or a reply. The files are sent after the ticket or reply is saved. */
export function FilePicker({ files, onChange, disabled }: { files: File[]; onChange: (files: File[]) => void; disabled?: boolean }) {
  const input = useRef<HTMLInputElement>(null)
  return (
    <div className="space-y-2">
      <input ref={input} type="file" multiple aria-label="Attach files" className="sr-only" disabled={disabled}
        onChange={(e) => { const picked = Array.from(e.target.files ?? []); if (picked.length) onChange([...files, ...picked]); e.target.value = '' }} />
      <Button type="button" variant="secondary" size="sm" disabled={disabled} onClick={() => input.current?.click()}><Paperclip className="h-4 w-4" aria-hidden />Attach files</Button>
      {files.length > 0 && (
        <ul className="space-y-1" aria-label="Files to send">
          {files.map((f, i) => (
            <li key={`${f.name}-${i}`} className="flex items-center justify-between gap-2 rounded-lg bg-surface-2 px-3 py-1.5 text-sm text-ink">
              <span className="min-w-0 truncate">{f.name} <span className="text-ink-3">({formatBytes(f.size)})</span></span>
              <button type="button" aria-label={`Remove ${f.name}`} disabled={disabled} className="rounded p-1 text-ink-3 hover:bg-surface hover:text-ink" onClick={() => onChange(files.filter((_, n) => n !== i))}><X className="h-4 w-4" aria-hidden /></button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/** Sends files one by one, so one refused file does not stop the rest. Says which ones could not be attached. */
export function useAttachFiles() {
  const upload = useUploadSupportTicket()
  const run = useRun()
  return async (ticketId: string, files: File[], messageId?: string | null): Promise<number> => {
    let failed = 0
    for (const file of files) {
      const ok = await run(async () => {
        try { await upload.mutateAsync({ ticketId, data: { file }, params: messageId ? { messageId } : undefined }) }
        catch (e) { throw new Error(`${file.name} could not be attached: ${normalizeError(e).message}`) }
      })
      if (!ok) failed++
    }
    return failed
  }
}

export function AttachmentList({ ticketId, items }: { ticketId: string; items: TicketAttachmentResponse[] }) {
  const run = useRun()
  if (items.length === 0) return null
  const get = (a: TicketAttachmentResponse) => run(async () => {
    if (!a.id) return
    // The file comes back as bytes, so ask for it as a blob; the generated type says string.
    const blob = (await download(ticketId, a.id, { responseType: 'blob' })) as unknown as Blob
    saveBlob(blob, a.fileName || 'attachment')
  })
  return (
    <ul className="mt-2 space-y-1">
      {items.map((a) => (
        <li key={a.id}>
          <button type="button" onClick={() => void get(a)} aria-label={`Download ${a.fileName}`} className="inline-flex max-w-full items-center gap-1.5 rounded-lg border border-line px-2.5 py-1 text-sm text-brand hover:bg-surface-2">
            <Download className="h-4 w-4 shrink-0" aria-hidden /><span className="truncate">{a.fileName}</span><span className="shrink-0 text-xs text-ink-3">{formatBytes(a.fileSize)}</span>
          </button>
        </li>
      ))}
    </ul>
  )
}
