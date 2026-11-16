import type { TicketAttachmentResponse, TicketDetailResponse, TicketHistoryResponse, TicketMessageResponse } from '@/lib/api/generated/model'

export type Tone = 'neutral' | 'brand' | 'ok' | 'warn' | 'danger'

/** Values from the API, in the order they are offered in the filters and the new-ticket form. */
export const STATUSES = ['OPEN', 'IN_PROGRESS', 'WAITING_FOR_CUSTOMER', 'WAITING_FOR_SUPPORT', 'RESOLVED', 'CLOSED'] as const
export const CATEGORIES = ['TECHNICAL_ISSUE', 'ACCOUNT_ACCESS', 'BILLING', 'STUDENT_RECORDS', 'RESULTS_AND_GRADING', 'ATTENDANCE', 'FEATURE_REQUEST', 'OTHER'] as const
export const PRIORITIES = ['LOW', 'NORMAL', 'HIGH', 'URGENT'] as const
export type TicketStatus = typeof STATUSES[number]
export type TicketCategory = typeof CATEGORIES[number]
export type TicketPriority = typeof PRIORITIES[number]

export const STATUS_INFO: Record<TicketStatus, { label: string; tone: Tone }> = {
  OPEN: { label: 'Open', tone: 'brand' },
  IN_PROGRESS: { label: 'In progress', tone: 'brand' },
  WAITING_FOR_CUSTOMER: { label: 'Waiting for you', tone: 'warn' },
  WAITING_FOR_SUPPORT: { label: 'Waiting for support', tone: 'neutral' },
  RESOLVED: { label: 'Resolved', tone: 'ok' },
  CLOSED: { label: 'Closed', tone: 'neutral' },
}
export const CATEGORY_LABEL: Record<TicketCategory, string> = {
  TECHNICAL_ISSUE: 'Something is not working',
  ACCOUNT_ACCESS: 'Sign-in or account access',
  BILLING: 'Billing',
  STUDENT_RECORDS: 'Student records',
  RESULTS_AND_GRADING: 'Results and grading',
  ATTENDANCE: 'Attendance',
  FEATURE_REQUEST: 'Feature request',
  OTHER: 'Something else',
}
export const PRIORITY_INFO: Record<TicketPriority, { label: string; tone: Tone }> = {
  LOW: { label: 'Low', tone: 'neutral' },
  NORMAL: { label: 'Normal', tone: 'neutral' },
  HIGH: { label: 'High', tone: 'warn' },
  URGENT: { label: 'Urgent', tone: 'danger' },
}

const isIn = <T extends string>(list: readonly T[], v: string | undefined): v is T => !!v && (list as readonly string[]).includes(v)
export const statusInfo = (s?: string) => (isIn(STATUSES, s) ? STATUS_INFO[s] : { label: s ?? 'Unknown', tone: 'neutral' as Tone })
export const categoryLabel = (c?: string) => (isIn(CATEGORIES, c) ? CATEGORY_LABEL[c] : c ?? '-')
export const priorityInfo = (p?: string) => (isIn(PRIORITIES, p) ? PRIORITY_INFO[p] : { label: p ?? '-', tone: 'neutral' as Tone })

/** A ticket that is resolved or closed can be reopened, and cannot take new replies until then. */
export const isFinished = (status?: string) => status === 'RESOLVED' || status === 'CLOSED'
export const canReplyTo = (status?: string) => !isFinished(status)
export const canReopenTicket = (status?: string) => isFinished(status)

export function formatBytes(n?: number): string {
  if (n == null || n < 0) return ''
  if (n < 1024) return `${n} B`
  if (n < 1024 * 1024) return `${Math.max(1, Math.round(n / 1024))} KB`
  return `${(n / (1024 * 1024)).toFixed(1)} MB`
}

/** Notes only platform staff can see are never shown, even if the server were to send one. */
export const visibleMessages = (t?: TicketDetailResponse): TicketMessageResponse[] =>
  [...(t?.messages ?? [])].filter((m) => !m.internal).sort((a, b) => (a.createdAt ?? '').localeCompare(b.createdAt ?? ''))

export const attachmentsOf = (t: TicketDetailResponse | undefined, messageId: string | null): TicketAttachmentResponse[] =>
  (t?.attachments ?? []).filter((a) => (messageId === null ? !a.messageId : a.messageId === messageId))

/** After a reply, the new message is the one that was not in the thread before. Null when that cannot be told for certain. */
export function newMessageId(before: TicketDetailResponse | undefined, after: TicketDetailResponse | undefined): string | null {
  const known = new Set((before?.messages ?? []).map((m) => m.id))
  const added = (after?.messages ?? []).filter((m) => m.id && !known.has(m.id) && !m.internal)
  return added.length === 1 ? added[0]!.id ?? null : null
}

/** Plain-words line for one entry of the ticket's history. */
export function describeHistory(h: TicketHistoryResponse): string {
  switch (h.action) {
    case 'CREATED': return 'Ticket opened'
    case 'STATUS_CHANGED': return `Status changed from ${statusInfo(h.oldValue).label} to ${statusInfo(h.newValue).label}`
    case 'PRIORITY_CHANGED': return `Priority changed from ${priorityInfo(h.oldValue).label} to ${priorityInfo(h.newValue).label}`
    case 'ASSIGNED': return 'Assigned to a support team member'
    case 'UNASSIGNED': return 'No longer assigned'
    case 'RESOLVED': return 'Marked as resolved'
    case 'CLOSED': return 'Closed'
    case 'REOPENED': return 'Reopened'
    default: return h.action ?? 'Updated'
  }
}

/** A calendar day from a date input to the start or end of that day, as the API's date-time filter wants it. */
export function dayBoundary(day: string, edge: 'start' | 'end'): string | undefined {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) return undefined
  const d = new Date(`${day}T${edge === 'start' ? '00:00:00.000' : '23:59:59.999'}`)
  return Number.isNaN(d.getTime()) ? undefined : d.toISOString()
}
