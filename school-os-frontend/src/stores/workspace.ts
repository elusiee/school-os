import { create } from 'zustand'
import { scope } from '@/lib/tenant/scope'

/** The active branch is remembered per school and per user, so one person's choice never leaks to another. */
const storageKey = (slug: string, userId: string) => `aula:${slug}:${userId}:branch`

export function readRememberedBranch(slug: string, userId: string): string | null {
  try {
    return window.localStorage.getItem(storageKey(slug, userId))
  } catch {
    return null
  }
}

interface WorkspaceState {
  activeBranchId: string | null
  setActiveBranch: (slug: string, userId: string, branchId: string | null) => void
}

export const useWorkspace = create<WorkspaceState>((set) => ({
  activeBranchId: null,
  setActiveBranch(slug, userId, branchId) {
    scope.setBranchId(branchId) // the HTTP client reads this on the very next request
    try {
      if (branchId) window.localStorage.setItem(storageKey(slug, userId), branchId)
    } catch {
      /* not remembering is fine */
    }
    set({ activeBranchId: branchId })
  },
}))
