import { z } from 'zod'
import type { ReportJobRequest, ReportJobResponse } from '@/lib/api/generated/model'

export const statusLabel = (s?: string): string => (s === 'COMPLETED' ? 'Ready' : s === 'FAILED' ? 'Failed' : s === 'QUEUED' ? 'Queued' : s ? s : 'Unknown')
export const statusTone = (s?: string): 'ok' | 'danger' | 'warn' | 'neutral' => (s === 'COMPLETED' ? 'ok' : s === 'FAILED' ? 'danger' : s === 'QUEUED' ? 'warn' : 'neutral')

/** Print and export are offered only once the server says the job is finished. */
export const isFileReady = (j: Pick<ReportJobResponse, 'status'>): boolean => j.status === 'COMPLETED'

/** The list checks again every few seconds while any job is still waiting. */
export const hasQueued = (jobs?: Pick<ReportJobResponse, 'status'>[]): boolean => !!jobs?.some((j) => j.status === 'QUEUED')

// The contract only says the report type is required text (at least one character); it lists no fixed set of types.
export const jobSchema = z.object({
  reportType: z.string().trim().min(1, 'Enter the report type'),
  parameters: z.string(),
})
export type JobFormValues = z.infer<typeof jobSchema>
export const emptyJob: JobFormValues = { reportType: '', parameters: '' }

/** Empty parameters are left out instead of being sent as empty text. */
export const toJobRequest = (v: JobFormValues): ReportJobRequest => ({
  reportType: v.reportType.trim(),
  parameters: v.parameters.trim() || undefined,
})

/** A safe file name for a saved report, for example "attendance-summary" becomes "report-attendance-summary". */
export function reportFileName(type?: string): string {
  const slug = (type ?? '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '')
  return slug ? `report-${slug}` : 'report'
}

/** Parameters are plain text. When they happen to be JSON they are laid out for reading; otherwise they are shown as sent. */
export function prettyText(s?: string): string {
  if (!s) return ''
  const t = s.trim()
  if (t.startsWith('{') || t.startsWith('[')) {
    try { return JSON.stringify(JSON.parse(t), null, 2) } catch { /* not JSON, show as it is */ }
  }
  return s
}
