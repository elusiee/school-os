import { useGetMyChildSummariesCrossBranch, useGetMyChildrenCrossBranch } from '@/lib/api/generated/endpoints/parent-lifecycle-controller/parent-lifecycle-controller'
import type { ParentChildSummaryResponse } from '@/lib/api/generated/model'
import { Card, Skeleton } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { ParentChildCard } from './parent-child-card'

/** Relationship-only list. Timetables and assessments live on /child-schedule. */
export function MyChildrenPage() {
  // Relationship-scoped detail with a fallback for rolling deploys.
  const summaries = useGetMyChildSummariesCrossBranch({ query: { retry: false } })
  const fallback = useGetMyChildrenCrossBranch({ query: { retry: false, enabled: summaries.isError } })
  const rows = (summaries.data ?? (summaries.isError ? fallback.data : undefined) ?? []) as ParentChildSummaryResponse[]
  const loading = summaries.isPending || (summaries.isError && fallback.isPending)
  const error = summaries.isError && fallback.isError ? fallback.error : undefined
  const onRetry = () => { void summaries.refetch(); if (summaries.isError) void fallback.refetch() }

  return (
    <>
      <PageHeader
        title="My children"
        description="The children linked to your account, across every campus of this school."
      />

      {error ? <ErrorState error={error} onRetry={onRetry} />
        : loading ? (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {[0, 1].map((i) => <Card key={i} className="p-5"><Skeleton className="h-5 w-32" /><Skeleton className="mt-3 h-4 w-24" /></Card>)}
          </div>
        ) : rows.length === 0 ? (
          <Card className="p-5">
            <EmptyState title="No children linked yet" description="Ask the school office to link your account to your child's record." />
          </Card>
        ) : (
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {rows.map((child) => <ParentChildCard key={child.studentProfileId} child={child} />)}
          </div>
        )}
    </>
  )
}
