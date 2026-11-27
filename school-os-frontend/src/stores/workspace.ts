import { create } from 'zustand'
import { scope } from '@/lib/tenant/scope'

/** The active branch is remembered per school and per user, so one person's choice never leaks to another. */
const branchKey = (slug: string, userId: string) => `aula:${slug}:${userId}:branch`
const roleKey = (slug: string, userId: string, branchId: string | null) =>
  `aula:${slug}:${userId}:${branchId ?? 'none'}:role`

export function readRememberedBranch(slug: string, userId: string): string | null {
  try {
    return window.localStorage.getItem(branchKey(slug, userId))
  } catch {
    return null
  }
}

export function readRememberedAssignment(slug: string, userId: string, branchId: string | null): string | null {
  try {
    return window.localStorage.getItem(roleKey(slug, userId, branchId))
  } catch {
    return null
  }
}

interface WorkspaceState {
  activeBranchId: string | null
  /** UI-only role focus. null = show the union of every applicable role. */
  activeAssignmentId: string | null
  setActiveBranch: (slug: string, userId: string, branchId: string | null) => void
  setActiveAssignment: (slug: string, userId: string, branchId: string | null, assignmentId: string | null) => void
}

export const useWorkspace = create<WorkspaceState>((set) => ({
  activeBranchId: null,
  activeAssignmentId: null,
  setActiveBranch(slug, userId, branchId) {
    scope.setBranchId(branchId) // the HTTP client reads this on the very next request
    try {
      if (branchId) window.localStorage.setItem(branchKey(slug, userId), branchId)
    } catch {
      /* not remembering is fine */
    }
    set({ activeBranchId: branchId })
  },
  setActiveAssignment(slug, userId, branchId, assignmentId) {
    // Each branch keeps its own role focus, just as it keeps its own branch choice.
    try {
      if (assignmentId) window.localStorage.setItem(roleKey(slug, userId, branchId), assignmentId)
      else window.localStorage.removeItem(roleKey(slug, userId, branchId))
    } catch {
      /* not remembering is fine */
    }
    set({ activeAssignmentId: assignmentId })
  },
}))
