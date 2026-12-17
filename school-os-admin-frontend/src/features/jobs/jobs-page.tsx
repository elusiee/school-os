import { useState } from 'react'
import {
  Cpu,
  RefreshCw,
  Search,
  RotateCcw,
  XCircle,
  Eye,
  AlertTriangle,
  CheckCircle2,
  Clock,
  Layers,
  Inbox,
} from 'lucide-react'
import {
  useGetStatistics1,
  useGetJobsByStatus,
  useGetDeadLetterQueueJobs,
  useGetJobById,
  useRetryJob,
  useCancelJob,
  getGetDeadLetterQueueJobsQueryKey,
  getGetJobsByStatusQueryKey,
} from '@/lib/api/generated/endpoints/platform-job-manager-controller/platform-job-manager-controller'
import type { PlatformJobDetailResponse } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'

export function JobsPage() {
  const canManage = useAdminPermissions().has('JOB_MANAGE')
  const [search, setSearch] = useState('')
  const [activeTab, setActiveTab] = useState<'ALL' | 'RUNNING' | 'FAILED' | 'DLQ' | 'COMPLETED'>('ALL')
  const [detailJobId, setDetailJobId] = useState<string | null>(null)
  const [retryTarget, setRetryTarget] = useState<PlatformJobDetailResponse | null>(null)
  const [cancelTarget, setCancelTarget] = useState<PlatformJobDetailResponse | null>(null)

  const { push: toast } = useToasts()

  // Queries
  const statsQuery = useGetStatistics1()
  const isDlq = activeTab === 'DLQ'
  const dlqQuery = useGetDeadLetterQueueJobs({ query: { enabled: isDlq } })
  const statusParam = activeTab === 'ALL' || activeTab === 'DLQ' ? 'ALL' : activeTab
  const statusJobsQuery = useGetJobsByStatus(statusParam, {
    query: { enabled: !isDlq },
  })
  const detailQuery = useGetJobById(detailJobId ?? '', {
    query: { enabled: !!detailJobId },
  })

  // Mutations
  const retryMutation = useRetryJob()
  const cancelMutation = useCancelJob()

  const jobs = isDlq ? dlqQuery.data : statusJobsQuery.data
  const isLoading = isDlq ? dlqQuery.isLoading : statusJobsQuery.isLoading
  const error = isDlq ? dlqQuery.error : statusJobsQuery.error

  const handleRefresh = () => {
    statsQuery.refetch()
    if (isDlq) dlqQuery.refetch()
    else statusJobsQuery.refetch()
  }

  const handleRetry = async () => {
    if (!retryTarget?.id) return
    try {
      await retryMutation.mutateAsync({ jobId: retryTarget.id })
      toast(`Job ${retryTarget.jobType ?? retryTarget.id} queued for retry.`, 'ok')
      handleRefresh()
      setRetryTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to retry job.', 'danger')
    }
  }

  const handleCancel = async () => {
    if (!cancelTarget?.id) return
    try {
      await cancelMutation.mutateAsync({ jobId: cancelTarget.id })
      toast(`Job execution cancelled.`, 'ok')
      handleRefresh()
      setCancelTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to cancel job.', 'danger')
    }
  }

  const filteredJobs = (jobs ?? []).filter((j) => {
    return (
      !search ||
      j.jobType?.toLowerCase().includes(search.toLowerCase()) ||
      j.id?.toLowerCase().includes(search.toLowerCase()) ||
      j.errorMessage?.toLowerCase().includes(search.toLowerCase())
    )
  })

  const stats = statsQuery.data

  const columns: Column<PlatformJobDetailResponse>[] = [
    {
      header: 'Job Identifier & Task',
      primary: true,
      cell: (row) => (
        <div>
          <button
            type="button"
            onClick={() => setDetailJobId(row.id ?? null)}
            className="text-left font-semibold text-ink hover:text-brand hover:underline"
          >
            {row.jobType ?? 'Generic Task'}
          </button>
          <p className="text-xs text-ink-3">id: {row.id?.slice(0, 10)}...</p>
        </div>
      ),
    },
    {
      header: 'Execution Status',
      cell: (row) => {
        const tone =
          row.status === 'COMPLETED'
            ? 'ok'
            : row.status === 'RUNNING'
              ? 'brand'
              : row.status === 'FAILED' || row.status === 'DEAD_LETTER'
                ? 'danger'
                : 'warn'
        return <Badge tone={tone}>{row.status ?? 'PENDING'}</Badge>
      },
    },
    {
      header: 'Attempts',
      cell: (row) => (
        <span className="text-xs font-medium text-ink-2">
          {row.attempts ?? 0} / {row.maxAttempts ?? 3}
        </span>
      ),
    },
    {
      header: 'Created & Started',
      cell: (row) => (
        <div className="text-xs text-ink-3">
          <p>{row.createdAt ? new Date(row.createdAt).toLocaleTimeString() : '-'}</p>
          {row.startedAt && <p className="text-ink-2">Ran at {new Date(row.startedAt).toLocaleTimeString()}</p>}
        </div>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          <Button
            variant="ghost"
            size="sm"
            onClick={() => setDetailJobId(row.id ?? null)}
            title="Inspect Job"
          >
            <Eye className="h-4 w-4" />
          </Button>

          {canManage && (row.status === 'FAILED' || row.status === 'DEAD_LETTER' || isDlq) && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setRetryTarget(row)}
              title="Retry Job"
              className="text-brand hover:text-brand"
            >
              <RotateCcw className="h-4 w-4" />
            </Button>
          )}

          {canManage && (row.status === 'RUNNING' || row.status === 'PENDING') && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setCancelTarget(row)}
              title="Cancel Job"
              className="text-danger hover:text-danger"
            >
              <XCircle className="h-4 w-4" />
            </Button>
          )}
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Background Worker Queue & DLQ"
        description="Monitor asynchronous background worker tasks, report generators, billing cycles, Dead Letter Queues, and failure retries."
        actions={
          <Button variant="secondary" size="sm" onClick={handleRefresh}>
            <RefreshCw className="h-4 w-4 mr-1.5" />
            Refresh Queue
          </Button>
        }
      />

      {error && <ErrorState error={error} onRetry={handleRefresh} />}

      {/* Statistics Cards */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Active Running Tasks</p>
          <p className="mt-1 text-2xl font-semibold tabular-nums text-brand">
            {stats?.runningCount ?? 0}
          </p>
          <p className="mt-1 text-xs text-ink-3">Current cluster threads</p>
        </Card>

        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Pending in Queue</p>
          <p className="mt-1 text-2xl font-semibold tabular-nums text-warn">
            {stats?.pendingCount ?? 0}
          </p>
          <p className="mt-1 text-xs text-ink-3">Awaiting worker thread</p>
        </Card>

        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Completed Successfully</p>
          <p className="mt-1 text-2xl font-semibold tabular-nums text-ok">
            {stats?.completedCount ?? 0}
          </p>
          <p className="mt-1 text-xs text-ink-3">Recent 24 hours</p>
        </Card>

        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Dead Letter Queue (DLQ)</p>
          <p className="mt-1 text-2xl font-semibold tabular-nums text-danger">
            {stats?.deadLetterCount ?? stats?.failedCount ?? 0}
          </p>
          <p className="mt-1 text-xs text-ink-3">Exceeded max retry policy</p>
        </Card>
      </div>

      {/* Tabs and Search Bar */}
      <Card className="p-4 space-y-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex flex-wrap gap-1 border-b border-line pb-2 sm:border-0 sm:pb-0">
            {(['ALL', 'RUNNING', 'FAILED', 'DLQ', 'COMPLETED'] as const).map((tab) => (
              <button
                key={tab}
                type="button"
                onClick={() => setActiveTab(tab)}
                className={`rounded-lg px-3 py-1.5 text-xs font-medium transition-colors ${
                  activeTab === tab
                    ? 'bg-brand text-brand-ink'
                    : 'bg-surface-2 text-ink-2 hover:text-ink'
                }`}
              >
                {tab === 'DLQ' ? 'Dead Letter Queue' : tab.toLowerCase()}
              </button>
            ))}
          </div>

          <div className="relative w-full sm:w-64">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search tasks or error..."
              className="pl-9 h-9 text-xs"
            />
          </div>
        </div>
      </Card>

      {filteredJobs.length === 0 && !isLoading ? (
        <EmptyState
          title={`No ${activeTab === 'ALL' ? '' : activeTab.toLowerCase()} jobs found`}
          description="The background task queue is currently idle or no tasks match your criteria."
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredJobs}
          loading={isLoading}
          rowKey={(r) => r.id ?? Math.random().toString()}
        />
      )}

      {/* Job Details Modal */}
      <Modal
        open={!!detailJobId}
        onOpenChange={(open) => !open && setDetailJobId(null)}
        title={detailQuery.data?.jobType ?? 'Background Task Inspection'}
        description={`Job ID: ${detailQuery.data?.id ?? detailJobId}`}
        size="lg"
        footer={
          <Button variant="secondary" onClick={() => setDetailJobId(null)}>
            Close
          </Button>
        }
      >
        <div className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Status</span>
              <div className="mt-1">
                <Badge tone={detailQuery.data?.status === 'COMPLETED' ? 'ok' : 'danger'}>
                  {detailQuery.data?.status ?? 'UNKNOWN'}
                </Badge>
              </div>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Execution Retries</span>
              <p className="font-semibold text-ink">
                {detailQuery.data?.attempts ?? 0} of {detailQuery.data?.maxAttempts ?? 3}
              </p>
            </div>
          </div>

          {detailQuery.data?.errorMessage && (
            <div className="rounded-lg border border-danger/30 bg-danger-soft p-3">
              <span className="text-xs font-semibold uppercase tracking-wider text-danger">
                Failure Stack / Exception Message
              </span>
              <p className="mt-1 text-xs font-mono text-danger whitespace-pre-wrap break-all">
                {detailQuery.data.errorMessage}
              </p>
            </div>
          )}

          {detailQuery.data?.payload && (
            <div>
              <span className="text-xs font-semibold uppercase tracking-wider text-ink-3">
                Job Parameters & Input Payload
              </span>
              <pre className="mt-1 max-h-48 overflow-auto rounded-lg border border-line bg-surface-2 p-3 text-xs font-mono text-ink">
                {typeof detailQuery.data.payload === 'string'
                  ? detailQuery.data.payload
                  : JSON.stringify(detailQuery.data.payload, null, 2)}
              </pre>
            </div>
          )}
        </div>
      </Modal>

      {/* Retry Confirmation Dialog */}
      <ConfirmDialog
        open={!!retryTarget}
        onOpenChange={(open) => !open && setRetryTarget(null)}
        title="Retry Background Task"
        description={
          <>
            Requeue job <strong>{retryTarget?.jobType ?? retryTarget?.id}</strong> for execution?
            It will be picked up by the next available worker thread.
          </>
        }
        confirmLabel="Retry Task"
        onConfirm={handleRetry}
      />

      {/* Cancel Confirmation Dialog */}
      <ConfirmDialog
        open={!!cancelTarget}
        onOpenChange={(open) => !open && setCancelTarget(null)}
        title="Cancel Running Task"
        description={
          <>
            Abort execution for job <strong>{cancelTarget?.jobType ?? cancelTarget?.id}</strong>?
          </>
        }
        confirmLabel="Cancel Task"
        danger
        onConfirm={handleCancel}
      />
    </div>
  )
}

