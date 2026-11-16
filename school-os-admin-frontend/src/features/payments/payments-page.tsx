import { useState } from 'react'
import {
  Receipt,
  Search,
  CheckCircle2,
  AlertTriangle,
  RefreshCw,
  Eye,
  RotateCcw,
  CheckCheck,
  TrendingUp,
  CreditCard,
  DollarSign,
} from 'lucide-react'
import {
  useGetAllPayments,
  useGetById1,
  useGetByOrganizationId1,
  useGetStatistics,
  useGetRevenueDataAlias,
  useVerifyPayment,
  useRefundPayment,
  getGetAllPaymentsQueryKey,
} from '@/lib/api/generated/endpoints/platform-payment-manager-controller/platform-payment-manager-controller'
import { useGetAll } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import type { PlatformPaymentResponse, PlatformPaymentVerifyRequest } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal, ConfirmDialog } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'

const currFmt = (amount?: number, currency = 'USD') =>
  new Intl.NumberFormat('en-US', { style: 'currency', currency }).format(amount ?? 0)

export function PaymentsPage() {
  const [search, setSearch] = useState('')
  const [statusFilter, setStatusFilter] = useState<string>('ALL')
  const [selectedOrgId, setSelectedOrgId] = useState<string>('ALL')

  const [detailPaymentId, setDetailPaymentId] = useState<string | null>(null)
  const [verifyTarget, setVerifyTarget] = useState<PlatformPaymentResponse | null>(null)
  const [verifyForm, setVerifyForm] = useState<PlatformPaymentVerifyRequest>({
    providerReference: '',
    notes: '',
  })
  const [refundTarget, setRefundTarget] = useState<PlatformPaymentResponse | null>(null)

  const { push: toast } = useToasts()

  // Queries
  const allPaymentsQuery = useGetAllPayments({
    query: { enabled: selectedOrgId === 'ALL' },
  })
  const orgPaymentsQuery = useGetByOrganizationId1(selectedOrgId, {
    query: { enabled: selectedOrgId !== 'ALL' },
  })
  const statsQuery = useGetStatistics()
  const revenueQuery = useGetRevenueDataAlias()
  const detailQuery = useGetById1(detailPaymentId ?? '', {
    query: { enabled: !!detailPaymentId },
  })

  const { data: orgs } = useGetAll()

  const payments = selectedOrgId === 'ALL' ? allPaymentsQuery.data : orgPaymentsQuery.data
  const isLoading = selectedOrgId === 'ALL' ? allPaymentsQuery.isLoading : orgPaymentsQuery.isLoading
  const error = selectedOrgId === 'ALL' ? allPaymentsQuery.error : orgPaymentsQuery.error
  const refetch = selectedOrgId === 'ALL' ? allPaymentsQuery.refetch : orgPaymentsQuery.refetch

  // Mutations
  const verifyMutation = useVerifyPayment()
  const refundMutation = useRefundPayment()

  const orgMap = new Map((orgs ?? []).map((o) => [o.id, o.name]))

  const handleVerifySubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!verifyTarget?.id || !verifyForm.providerReference) return

    try {
      await verifyMutation.mutateAsync({
        paymentId: verifyTarget.id,
        data: verifyForm,
      })
      toast('Payment verified and confirmed successfully.', 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllPaymentsQueryKey() })
      setVerifyTarget(null)
      setVerifyForm({ providerReference: '', notes: '' })
    } catch (err: any) {
      toast(err?.message ?? 'Failed to verify transaction with payment provider.', 'danger')
    }
  }

  const handleRefund = async () => {
    if (!refundTarget?.id) return
    try {
      await refundMutation.mutateAsync({ paymentId: refundTarget.id })
      toast('Payment refunded and recorded.', 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllPaymentsQueryKey() })
      setRefundTarget(null)
    } catch (err: any) {
      toast(err?.message ?? 'Failed to refund transaction.', 'danger')
    }
  }

  const filteredPayments = (payments ?? []).filter((p) => {
    const orgName = p.organizationId ? orgMap.get(p.organizationId) ?? '' : ''
    const matchesSearch =
      !search ||
      orgName.toLowerCase().includes(search.toLowerCase()) ||
      p.providerReference?.toLowerCase().includes(search.toLowerCase()) ||
      p.id?.toLowerCase().includes(search.toLowerCase())

    const matchesStatus = statusFilter === 'ALL' || p.status === statusFilter

    return matchesSearch && matchesStatus
  })

  const stats = statsQuery.data

  const columns: Column<PlatformPaymentResponse>[] = [
    {
      header: 'Transaction ID & School',
      primary: true,
      cell: (row) => (
        <div>
          <button
            type="button"
            onClick={() => setDetailPaymentId(row.id ?? null)}
            className="text-left font-semibold text-ink hover:text-brand hover:underline"
          >
            {row.organizationId ? orgMap.get(row.organizationId) ?? row.organizationId : 'Direct Platform Payment'}
          </button>
          <p className="text-xs text-ink-3">ref: {row.providerReference || row.id?.slice(0, 10)}</p>
        </div>
      ),
    },
    {
      header: 'Amount',
      cell: (row) => (
        <span className="font-semibold tabular-nums text-ink">
          {currFmt(row.amount, row.currency)}
        </span>
      ),
    },
    {
      header: 'Payment Method',
      cell: (row) => (
        <div className="text-xs text-ink-2">
          <span>{row.paymentMethod ?? 'CARD'}</span>
          {row.provider && <span className="text-ink-3"> via {row.provider}</span>}
        </div>
      ),
    },
    {
      header: 'Date & Time',
      cell: (row) => (
        <span className="text-xs text-ink-3">
          {row.createdAt ? new Date(row.createdAt).toLocaleString() : '-'}
        </span>
      ),
    },
    {
      header: 'Status',
      cell: (row) => {
        const tone =
          row.status === 'COMPLETED' || row.status === 'SUCCESS' || row.status === 'PAID'
            ? 'ok'
            : row.status === 'PENDING'
              ? 'warn'
              : row.status === 'REFUNDED'
                ? 'neutral'
                : 'danger'
        return <Badge tone={tone}>{row.status ?? 'PENDING'}</Badge>
      },
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => (
        <div className="flex items-center justify-end gap-1.5" onClick={(e) => e.stopPropagation()}>
          <Button
            variant="ghost"
            size="sm"
            onClick={() => setDetailPaymentId(row.id ?? null)}
            title="Inspect Payment"
          >
            <Eye className="h-4 w-4" />
          </Button>

          {row.status === 'PENDING' && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => {
                setVerifyTarget(row)
                setVerifyForm({ providerReference: row.providerReference ?? '', notes: '' })
              }}
              title="Verify Payment"
              className="text-ok hover:text-ok"
            >
              <CheckCheck className="h-4 w-4" />
            </Button>
          )}

          {(row.status === 'COMPLETED' || row.status === 'SUCCESS' || row.status === 'PAID') && (
            <Button
              variant="ghost"
              size="sm"
              onClick={() => setRefundTarget(row)}
              title="Refund Payment"
              className="text-danger hover:text-danger"
            >
              <RotateCcw className="h-4 w-4" />
            </Button>
          )}
        </div>
      ),
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Payments & Revenue Ledger"
        description="Comprehensive audit of SaaS subscription transactions, multi-currency receipts, reconciliations, and manual verification."
      />

      {error && <ErrorState error={error} onRetry={() => refetch()} />}

      {/* Financial Statistics Summary */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Total Lifetime Revenue</p>
          <p className="mt-1 text-2xl font-semibold tabular-nums text-ink">
            {currFmt(stats?.totalRevenueLifetime)}
          </p>
          <p className="mt-1 text-xs text-ok flex items-center gap-1">
            <TrendingUp className="h-3.5 w-3.5" />
            {currFmt(stats?.revenueThisMonth)} this month
          </p>
        </Card>

        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Settled Transactions</p>
          <p className="mt-1 text-2xl font-semibold tabular-nums text-ok">
            {stats?.successfulPaymentsCount ?? 0}
          </p>
          <p className="mt-1 text-xs text-ink-3">Verified and booked</p>
        </Card>

        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Pending Verification</p>
          <p className="mt-1 text-2xl font-semibold tabular-nums text-warn">
            {stats?.pendingPaymentsCount ?? 0}
          </p>
          <p className="mt-1 text-xs text-ink-3">Awaiting bank/gateway settlement</p>
        </Card>

        <Card className="p-4">
          <p className="text-xs font-medium uppercase tracking-wider text-ink-3">Refunded Payments</p>
          <p className="mt-1 text-2xl font-semibold tabular-nums text-ink-2">
            {stats?.refundedPaymentsCount ?? 0}
          </p>
          <p className="mt-1 text-xs text-ink-3">Reversed transactions</p>
        </Card>
      </div>

      <Card className="p-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
            <Input
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search by school, provider reference, or payment ID..."
              className="pl-9"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Select
              value={selectedOrgId}
              onChange={(e) => setSelectedOrgId(e.target.value)}
              className="w-48"
            >
              <option value="ALL">All Organizations</option>
              {(orgs ?? []).map((org) => (
                <option key={org.id} value={org.id}>
                  {org.name}
                </option>
              ))}
            </Select>

            <Select
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              className="w-36"
            >
              <option value="ALL">All Statuses</option>
              <option value="COMPLETED">Completed / Paid</option>
              <option value="PENDING">Pending</option>
              <option value="REFUNDED">Refunded</option>
              <option value="FAILED">Failed</option>
            </Select>
          </div>
        </div>
      </Card>

      {filteredPayments.length === 0 && !isLoading ? (
        <EmptyState
          title="No transactions found"
          description={search ? 'No payments matching your query.' : 'Transactions will register as tenant subscriptions are paid.'}
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredPayments}
          loading={isLoading}
          rowKey={(r) => r.id ?? Math.random().toString()}
        />
      )}

      {/* Verify Payment Modal */}
      <Modal
        open={!!verifyTarget}
        onOpenChange={(open) => !open && setVerifyTarget(null)}
        title="Verify & Reconcile Payment"
        description="Manually confirm provider reference or bank transmission record."
        footer={
          <>
            <Button variant="secondary" onClick={() => setVerifyTarget(null)} disabled={verifyMutation.isPending}>
              Cancel
            </Button>
            <Button onClick={handleVerifySubmit} loading={verifyMutation.isPending}>
              Confirm Verification
            </Button>
          </>
        }
      >
        <form onSubmit={handleVerifySubmit} className="space-y-4">
          <Field id="provRef" label="Provider Reference / Transaction Hash" required>
            {(a) => (
              <Input
                {...a}
                value={verifyForm.providerReference}
                onChange={(e) => setVerifyForm((p) => ({ ...p, providerReference: e.target.value }))}
                placeholder="e.g. ch_3Mpdq2LkdCw..."
              />
            )}
          </Field>

          <Field id="verifyNotes" label="Audit / Verification Notes">
            {(a) => (
              <Input
                {...a}
                value={verifyForm.notes ?? ''}
                onChange={(e) => setVerifyForm((p) => ({ ...p, notes: e.target.value }))}
                placeholder="Verified against Stripe webhook or bank swift slip"
              />
            )}
          </Field>
        </form>
      </Modal>

      {/* Payment Detail Modal */}
      <Modal
        open={!!detailPaymentId}
        onOpenChange={(open) => !open && setDetailPaymentId(null)}
        title="Payment Transaction Breakdown"
        description={`Record ID: ${detailQuery.data?.id ?? detailPaymentId}`}
        footer={
          <Button variant="secondary" onClick={() => setDetailPaymentId(null)}>
            Close
          </Button>
        }
      >
        <div className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">School Organization</span>
              <p className="font-semibold text-ink">
                {detailQuery.data?.organizationId
                  ? orgMap.get(detailQuery.data.organizationId) ?? detailQuery.data.organizationId
                  : '-'}
              </p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Amount & Currency</span>
              <p className="font-semibold text-ink text-lg">
                {currFmt(detailQuery.data?.amount, detailQuery.data?.currency)}
              </p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Gateway Reference</span>
              <p className="text-xs font-mono font-medium text-ink break-all">
                {detailQuery.data?.providerReference ?? '-'}
              </p>
            </div>
            <div className="rounded-lg border border-line bg-surface-2 p-3">
              <span className="text-xs text-ink-3">Payment Provider</span>
              <p className="text-sm font-medium text-ink">
                {detailQuery.data?.provider ?? 'Direct'} ({detailQuery.data?.paymentMethod ?? 'Card'})
              </p>
            </div>
          </div>
        </div>
      </Modal>

      {/* Refund Confirmation */}
      <ConfirmDialog
        open={!!refundTarget}
        onOpenChange={(open) => !open && setRefundTarget(null)}
        title="Refund Payment"
        description={
          <>
            Initiate a full refund of <strong>{currFmt(refundTarget?.amount, refundTarget?.currency)}</strong>?
            This will reverse the payment entry in the financial ledger.
          </>
        }
        confirmLabel="Process Refund"
        danger
        onConfirm={handleRefund}
      />
    </div>
  )
}

