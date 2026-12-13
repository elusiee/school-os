/**
 * The runtime scope read by the HTTP client: which school (tenant) and which branch
 * the next request belongs to. React keeps this in sync; non-React code (axios) reads it.
 */
let slug: string | null = null
let branchId: string | null = null
let recruitmentScope: 'CURRENT_BRANCH' | 'ALL_CAMPUSES' = 'CURRENT_BRANCH'

export const scope = {
  getSlug: () => slug,
  getBranchId: () => branchId,
  setSlug(next: string | null) {
    // The router applies the school on every navigation. Re-applying the same school must not touch the branch,
    // or every page change would send the next request with no X-Active-Branch.
    if (next === slug) return
    slug = next
    branchId = null // a branch never survives a tenant change
  },
  setBranchId(next: string | null) {
    branchId = next
  },
  getRecruitmentScope: () => recruitmentScope,
  setRecruitmentScope(next: 'CURRENT_BRANCH' | 'ALL_CAMPUSES') {
    recruitmentScope = next
  },
}
