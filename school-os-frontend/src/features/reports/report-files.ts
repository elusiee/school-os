import { api } from '@/lib/api/client'
import { useToasts } from '@/stores/toast'
import { useRun } from '@/features/shared/actions'
import type { ReportJobResponse } from '@/lib/api/generated/model'
import { downloadFile, saveBlob } from '@/lib/download'
import { reportFileName } from './reports-model'

/** GET /reports/jobs/{id}/export, saved to the computer. The file name comes from the server when it sends one. */
export const exportReport = (id: string, type?: string): Promise<void> => downloadFile(`/reports/jobs/${id}/export`, reportFileName(type))

/**
 * GET /reports/jobs/{id}/print. The contract does not say what the file is.
 * A PDF opens in a new tab so it can be printed from the viewer. Anything else is saved instead,
 * because opening unknown content in our own tab would run it with this app's access.
 * Returns what happened so the screen can say so.
 */
export async function printReport(id: string, type?: string): Promise<'opened' | 'saved'> {
  const res = await api.get<Blob>(`/reports/jobs/${id}/print`, { responseType: 'blob' })
  const mime = ((res.headers['content-type'] as string | undefined)?.split(';')[0]?.trim() || res.data.type || '').toLowerCase()
  if (mime === 'application/pdf') {
    const url = URL.createObjectURL(res.data)
    if (window.open(url, '_blank')) {
      setTimeout(() => URL.revokeObjectURL(url), 60_000)
      return 'opened'
    }
    URL.revokeObjectURL(url)
    saveBlob(res.data, `${reportFileName(type)}.pdf`)
    return 'saved'
  }
  const ext = mime === 'text/html' ? '.html' : mime === 'text/csv' ? '.csv' : mime === 'text/plain' ? '.txt' : ''
  saveBlob(res.data, `${reportFileName(type)}-print${ext}`)
  return 'saved'
}

/** Print and export as screen actions: each reports a failure in the server's own words. */
export function useReportFiles() {
  const run = useRun()
  const toast = useToasts((s) => s.push)
  return {
    print: (j: ReportJobResponse) => run(async () => {
      if (!j.id) return
      if ((await printReport(j.id, j.reportType)) === 'saved') toast('The print version was saved as a file.', 'neutral')
    }),
    exportFile: (j: ReportJobResponse) => run(async () => { if (j.id) await exportReport(j.id, j.reportType) }, 'The export was saved as a file.'),
  }
}
