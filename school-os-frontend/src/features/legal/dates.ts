/** Plain local date for pages that sit outside a school's workspace (no school locale is loaded there). */
export function plainDate(v: string | null | undefined): string {
  if (!v) return '-'
  const d = new Date(v)
  return Number.isNaN(d.getTime()) ? '-' : d.toLocaleDateString(undefined, { year: 'numeric', month: 'long', day: 'numeric' })
}
