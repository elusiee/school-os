import { useEffect, useMemo, useState } from 'react'
import { useListSections } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useListSessions, useListTerms } from '@/lib/api/generated/endpoints/academic-controller/academic-controller'
import type { ComboOption } from '@/components/ui/controls'

/** "JSS 1 A" when the class is known, otherwise just "A". */
export const sectionLabel = (s: { name?: string; className?: string }) => [s.className, s.name].filter(Boolean).join(' ') || 'Unnamed section'

/** Class sections as picker options. Only active sections are offered. */
export function useSectionOptions(enabled = true) {
  const q = useListSections(undefined, { query: { enabled, staleTime: 60_000 } })
  const options = useMemo<ComboOption[]>(() => (q.data ?? []).filter((s) => s.id && s.isActive !== false).map((s) => ({ value: s.id!, label: sectionLabel(s), hint: s.academicSessionName ?? (s.capacity ? `Capacity ${s.capacity}` : undefined) })), [q.data])
  return { options, sections: q.data ?? [], loading: q.isPending, error: q.error, refetch: q.refetch }
}

/**
 * Session then term: choosing a session decides which terms are offered.
 * Starts on the current session and its active term, so most people change nothing.
 */
export function useSessionTerm(enabled = true) {
  const sessionsQ = useListSessions(undefined, { query: { enabled, staleTime: 60_000 } })
  const [sessionId, setSessionId] = useState('')
  const [termId, setTermId] = useState('')
  const sessions = useMemo(() => (sessionsQ.data ?? []).filter((s) => s.id && !s.isArchived), [sessionsQ.data])

  useEffect(() => {
    if (!sessionId && sessions.length) setSessionId((sessions.find((s) => s.isCurrent) ?? sessions[0]).id!)
  }, [sessions, sessionId])

  const termsQ = useListTerms(sessionId, undefined, { query: { enabled: enabled && !!sessionId, staleTime: 60_000 } })
  const terms = useMemo(() => [...(termsQ.data ?? [])].sort((a, b) => (a.sequence ?? 0) - (b.sequence ?? 0)), [termsQ.data])
  useEffect(() => {
    if (terms.length && !terms.some((t) => t.id === termId)) setTermId((terms.find((t) => t.status === 'ACTIVE') ?? terms[0]).id!)
    if (!terms.length && termId && !termsQ.isPending) setTermId('')
  }, [terms, termId, termsQ.isPending])

  const sessionOptions: ComboOption[] = sessions.map((s) => ({ value: s.id!, label: s.name ?? 'Session', hint: s.isCurrent ? 'Current session' : undefined }))
  const termOptions: ComboOption[] = terms.map((t) => ({ value: t.id!, label: t.name ?? 'Term', hint: t.status === 'ACTIVE' ? 'Active' : t.status === 'SOFT_LOCKED' ? 'Locked' : 'Archived' }))
  const currentSession = sessions.find((s) => s.isCurrent) ?? sessions[0]
  const selectedSession = sessions.find((s) => s.id === sessionId) ?? currentSession
  const currentTerm = terms.find((t) => t.status === 'ACTIVE') ?? terms[0]
  const selectedTerm = terms.find((t) => t.id === termId) ?? currentTerm

  return {
    sessionId, setSessionId: (id: string) => { setSessionId(id); setTermId('') }, termId, setTermId,
    sessions, terms, currentSession, selectedSession, currentTerm, selectedTerm,
    sessionOptions, termOptions,
    loading: sessionsQ.isPending || (!!sessionId && termsQ.isPending), error: sessionsQ.error ?? termsQ.error,
  }
}

import { useListStaff as useStaffList } from '@/lib/api/generated/endpoints/staff-controller/staff-controller'
import { fullName } from '@/lib/format'

/** Staff as picker options (for class teachers and subject teachers). Needs permission to see staff. */
export function useStaffOptions(enabled = true) {
  const q = useStaffList({ page: 0, size: 200 }, { query: { enabled, staleTime: 60_000, retry: false } })
  const options = useMemo<ComboOption[]>(() => (q.data?.content ?? []).filter((s) => s.id && s.active !== false).map((s) => ({ value: s.id!, label: fullName(s), hint: s.email })), [q.data])
  return { options, loading: q.isPending && enabled, unavailable: q.isError }
}
