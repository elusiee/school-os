import { useQuery } from '@tanstack/react-query'
import { loadDirectory } from '@/lib/api/generated/endpoints/student-lifecycle-controller/student-lifecycle-controller'
import type { StudentProfileResponse as StudentProfile } from '@/lib/api/generated/model'
import { useDebounced } from '@/hooks/use-debounced'

const norm = (n: string) => n.trim().toLowerCase()

/**
 * Looks for a student that already has this admission number.
 * The search matches names too, so only an exact (case-insensitive) match counts.
 * It can only see students this person is allowed to see, so the server stays the final judge.
 */
export async function findStudentByAdmissionNumber(number: string): Promise<StudentProfile | undefined> {
  const page = await loadDirectory({ criteria: { nameOrId: number.trim() }, page: 0, size: 10 })
  return page.content?.find((s) => norm(s.admissionNumber ?? '') === norm(number))
}

export type AdmissionCheck = { state: 'idle' | 'checking' | 'available' | 'taken' | 'unknown'; takenBy?: StudentProfile }

/** Live availability check for a typed admission number (manual numbering only). */
export function useAdmissionCheck(value: string, enabled: boolean): AdmissionCheck {
  const settled = useDebounced(value.trim(), 450)
  const active = enabled && settled.length > 0
  // A query may not return undefined, so "no clash" is null.
  const q = useQuery({ queryKey: ['admission-check', settled], queryFn: async () => (await findStudentByAdmissionNumber(settled)) ?? null, enabled: active, staleTime: 0, gcTime: 0, retry: false })
  if (!enabled || value.trim() === '') return { state: 'idle' }
  if (value.trim() !== settled || q.isFetching) return { state: 'checking' }
  if (q.isError) return { state: 'unknown' }
  return q.data ? { state: 'taken', takenBy: q.data } : { state: 'available' }
}
