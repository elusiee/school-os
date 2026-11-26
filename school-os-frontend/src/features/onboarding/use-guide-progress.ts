import { useMemo } from 'react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useBranches } from '@/app/workspace'
import { useListSessions, useListTerms } from '@/lib/api/generated/endpoints/academic-controller/academic-controller'
import { useListClasses, useListSections, useListSubjects } from '@/lib/api/generated/endpoints/classroom-structure-controller/classroom-structure-controller'
import { useListRole } from '@/lib/api/generated/endpoints/role-controller/role-controller'
import { useListStaff } from '@/lib/api/generated/endpoints/staff-controller/staff-controller'
import { useFindAll } from '@/lib/api/generated/endpoints/grade-scale-controller/grade-scale-controller'
import { useSummary } from '@/lib/api/generated/endpoints/dashboard-controller/dashboard-controller'
import { useGetBranchCatalog } from '@/lib/api/generated/endpoints/fee-structure-controller/fee-structure-controller'
import { useGuide } from './onboarding-store'
import { anyRows, evaluate, isEligible, pickSession, roleAssigned, roleNote, roleReady, sessionNote, staffAdded, staffNote, type GuideProgress, type Notes, type Signals } from './onboarding-model'

/** Whether this person is someone the guide is for. Needs no requests, only their permissions. */
export function useGuideEligible() {
  const { allows } = usePermissions()
  return isEligible(allows)
}

/**
 * Reads the school's own lists to see which steps are done. The calls are the same ones the setup screens make
 * (same URL, same parameters), so they share the cache instead of asking twice. Nothing is requested for people the guide is not for.
 */
export function useGuideProgress(): GuideProgress & { loading: boolean; brandNew: boolean } {
  const { allows, has } = usePermissions()
  const user = useAuth((s) => s.user)
  const { manualDone, skipped } = useGuide()
  const on = isEligible(allows)
  const q = { retry: false } as const
  // The branch list is already loaded by WorkspaceProvider (bootstrap client),
  // so this shares that cache instead of asking for the campuses again.
  const { branches } = useBranches()

  const sessions = useListSessions({ includeArchived: false }, { query: { ...q, enabled: on && has('ACADEMIC_SESSION_VIEW') } })
  const session = pickSession(sessions.data)
  const terms = useListTerms(session?.id ?? '', { includeArchived: false }, { query: { ...q, enabled: on && has('ACADEMIC_SESSION_VIEW') && has('TERM_VIEW') && !!session?.id } })
  const classes = useListClasses({ includeArchived: false }, { query: { ...q, enabled: on && has('CLASS_VIEW') } })
  const sections = useListSections({ includeArchived: false }, { query: { ...q, enabled: on && has('CLASS_VIEW') && has('CLASS_SECTION_VIEW') } })
  const subjects = useListSubjects({ includeArchived: false }, { query: { ...q, enabled: on && has('CLASS_VIEW') && has('SUBJECT_VIEW') } })
  const roles = useListRole({ query: { ...q, enabled: on && has('ROLE_VIEW') } })
  const staff = useListStaff({ page: 0, size: 20 }, { query: { ...q, enabled: on && has('STAFF_VIEW') } })
  const scale = useFindAll({ query: { ...q, enabled: on && has('GRADE_SCALE_VIEW') } })
  const fees = useGetBranchCatalog({ academicSessionId: session?.id ?? '' }, { query: { ...q, enabled: on && has('FEE_STRUCTURE_VIEW') && !!session?.id } })
  const summary = useSummary({ query: { ...q, enabled: on && has('DASHBOARD_VIEW') } })

  const loading = [sessions, terms, classes, sections, subjects, roles, staff, scale, fees, summary].some((x) => x.isLoading)
  const me = { id: user?.id, email: user?.email }
  const staffRows = staff.data?.content

  const signals: Signals = {
    branch: anyRows(branches),
    session: anyRows(sessions.data),
    terms: anyRows(terms.data),
    classes: anyRows(classes.data),
    sections: anyRows(sections.data),
    subjects: anyRows(subjects.data),
    role: roleReady(roles.data),
    staff: staffAdded(staffRows, me),
    assign: roleAssigned(staffRows, me),
    grades: anyRows(scale.data),
    fees: anyRows(fees.data),
    students: summary.data?.students === undefined ? undefined : summary.data.students > 0,
  }
  const notes: Notes = { session: sessionNote(sessions.data), role: roleNote(roles.data), assign: staffNote(staffRows, me) }

  const progress = useMemo(
    () => evaluate({ allows, signals, notes, manualDone, skipped }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [allows, JSON.stringify(signals), JSON.stringify(notes), manualDone, skipped],
  )
  /** a school that has just been created has no branch yet: greet its administrator once */
  const brandNew = branches.length === 0
  return { ...progress, loading, brandNew }
}
