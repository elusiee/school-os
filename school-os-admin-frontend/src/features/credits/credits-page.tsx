import { useState } from 'react'
import {
  Wallet,
  Plus,
  Search,
  Sparkles,
  History,
  Building2,
  Coins,
} from 'lucide-react'
import {
  useGetAllWallets,
  useGetWalletByOrg,
  useAllocateCredits,
  useGetCreditTransactionsSummary,
  getGetAllWalletsQueryKey,
} from '@/lib/api/generated/endpoints/platform-credit-manager-controller/platform-credit-manager-controller'
import { useGetAll } from '@/lib/api/generated/endpoints/platform-organization-manager-controller/platform-organization-manager-controller'
import type { PlatformCreditWalletResponse, PlatformCreditTopUpRequest } from '@/lib/api/generated/model'
import { DataTable, type Column } from '@/components/ui/data-table'
import { Card, Badge, Input, Field } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { PageHeader, EmptyState, ErrorState } from '@/components/ui/states'
import { useToasts } from '@/stores/toast'
import { queryClient } from '@/lib/api/query-client'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'

const nf = new Intl.NumberFormat('en-US')

export function CreditsPage() {
  const { has } = useAdminPermissions()
  const canManage = has('PAYMENT_MANAGE')
  const canViewOrganizations = has('ORGANIZATION_VIEW')
  const [search, setSearch] = useState('')
  const [allocateTarget, setAllocateTarget] = useState<PlatformCreditWalletResponse | null>(null)
  const [allocateForm, setAllocateForm] = useState<PlatformCreditTopUpRequest>({
    credits: 500,
    reason: '',
  })
  const [formError, setFormError] = useState<string | null>(null)
  const [viewHistory, setViewHistory] = useState(false)

  const { push: toast } = useToasts()

  // Queries
  const walletsQuery = useGetAllWallets()
  const transactionsQuery = useGetCreditTransactionsSummary()
  const { data: orgs } = useGetAll({ query: { enabled: canViewOrganizations } })

  const allocateMutation = useAllocateCredits()

  const orgMap = new Map((orgs ?? []).map((o) => [o.id, o.name]))

  const handleOpenAllocate = (wallet?: PlatformCreditWalletResponse) => {
    setAllocateTarget(wallet ?? null)
    setAllocateForm({ credits: 500, reason: '' })
    setFormError(null)
  }

  const handleAllocateSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!canManage || !allocateTarget?.organizationId || allocateForm.credits <= 0 || !allocateForm.reason) {
      setFormError('Please provide a valid school, credit count, and allocation rationale.')
      return
    }

    try {
      await allocateMutation.mutateAsync({
        id: allocateTarget.organizationId,
        data: allocateForm,
      })
      toast(`Successfully credited ${nf.format(allocateForm.credits)} AI/SMS credits.`, 'ok')
      queryClient.invalidateQueries({ queryKey: getGetAllWalletsQueryKey() })
      setAllocateTarget(null)
    } catch (err: any) {
      setFormError(err?.message ?? 'Failed to allocate credits.')
    }
  }

  const filteredWallets = (walletsQuery.data ?? []).filter((w) => {
    const orgName = w.organizationId ? orgMap.get(w.organizationId) ?? '' : ''
    return (
      !search ||
      orgName.toLowerCase().includes(search.toLowerCase()) ||
      w.organizationId?.toLowerCase().includes(search.toLowerCase())
    )
  })

  const columns: Column<PlatformCreditWalletResponse>[] = [
    {
      header: 'School Organization',
      primary: true,
      cell: (row) => (
        <div>
          <span className="font-semibold text-ink">
            {row.organizationId ? orgMap.get(row.organizationId) ?? row.organizationId : 'Unknown School'}
          </span>
          <p className="text-xs text-ink-3">org: {row.organizationId?.slice(0, 8)}...</p>
        </div>
      ),
    },
    {
      header: 'Available Balance',
      cell: (row) => (
        <div className="flex items-center gap-1.5">
          <Coins className="h-4 w-4 text-brand" />
          <span className="text-base font-semibold tabular-nums text-ink">
            {row.balance !== undefined ? nf.format(row.balance) : 0}
          </span>
          <span className="text-xs text-ink-3">credits</span>
        </div>
      ),
    },
    {
      header: 'Last Recharge',
      cell: (row) => (
        <span className="text-xs text-ink-3">
          {row.updatedAt ? new Date(row.updatedAt).toLocaleString() : 'Never'}
        </span>
      ),
    },
    {
      header: 'Actions',
      className: 'text-right',
      cell: (row) => canManage ? (
        <Button
          variant="secondary"
          size="sm"
          onClick={() => handleOpenAllocate(row)}
        >
          <Plus className="h-4 w-4 mr-1" />
          Allocate Credits
        </Button>
      ) : null,
    },
  ]

  return (
    <div className="space-y-6">
      <PageHeader
        title="Credit Wallets & Quotas"
        description="Monitor multi-tenant compute, SMS/WhatsApp notification balances, and AI tokens. Grant bonus or contracted credits."
        actions={
          <Button variant="secondary" onClick={() => setViewHistory(!viewHistory)}>
            <History className="h-4 w-4 mr-1.5" />
            {viewHistory ? 'Show Active Wallets' : 'Show Credit History'}
          </Button>
        }
      />

      {walletsQuery.error && (
        <ErrorState error={walletsQuery.error} onRetry={() => walletsQuery.refetch()} />
      )}

      <Card className="p-4">
        <div className="relative max-w-md">
          <Search className="absolute left-3 top-2.5 h-4 w-4 text-ink-3" />
          <Input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search school credit wallets..."
            className="pl-9"
          />
        </div>
      </Card>

      {viewHistory ? (
        <div className="space-y-3">
          <h3 className="text-sm font-semibold text-ink">Historical Transactions</h3>
          <DataTable
            columns={columns}
            rows={transactionsQuery.data ?? []}
            loading={transactionsQuery.isLoading}
            rowKey={(r) => r.organizationId ?? Math.random().toString()}
          />
        </div>
      ) : filteredWallets.length === 0 && !walletsQuery.isLoading ? (
        <EmptyState
          title="No credit wallets found"
          description="School credit wallets are initialized as tenants join the platform."
        />
      ) : (
        <DataTable
          columns={columns}
          rows={filteredWallets}
          loading={walletsQuery.isLoading}
          rowKey={(r) => r.organizationId ?? Math.random().toString()}
        />
      )}

      {/* Allocate Credits Modal */}
      <Modal
        open={!!allocateTarget && canManage}
        onOpenChange={(open) => !open && setAllocateTarget(null)}
        title="Allocate Credits to School"
        description={`Grant notification or compute credits to ${
          allocateTarget?.organizationId ? orgMap.get(allocateTarget.organizationId) ?? 'selected school' : 'school'
        }.`}
        footer={
          <>
            <Button variant="secondary" onClick={() => setAllocateTarget(null)} disabled={allocateMutation.isPending}>
              Cancel
            </Button>
            <Button onClick={handleAllocateSubmit} loading={allocateMutation.isPending}>
              Deposit Credits
            </Button>
          </>
        }
      >
        <form onSubmit={handleAllocateSubmit} className="space-y-4">
          {formError && (
            <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
              {formError}
            </div>
          )}

          <Field id="targetSchool" label="Target School Tenant" required>
            {(a) => (
              <Select
                {...a}
                value={allocateTarget?.organizationId ?? ''}
                onChange={(e) => {
                  const targetOrg = (walletsQuery.data ?? []).find((w) => w.organizationId === e.target.value)
                  if (targetOrg) setAllocateTarget(targetOrg)
                }}
              >
                {(orgs ?? []).map((org) => (
                  <option key={org.id} value={org.id}>
                    {org.name}
                  </option>
                ))}
              </Select>
            )}
          </Field>

          <Field id="creditAmount" label="Number of Credits" required>
            {(a) => (
              <Input
                {...a}
                type="number"
                min="1"
                step="50"
                value={allocateForm.credits}
                onChange={(e) => setAllocateForm((p) => ({ ...p, credits: parseInt(e.target.value) || 0 }))}
              />
            )}
          </Field>

          <Field id="creditReason" label="Reason / Memo for Ledger Audit" required>
            {(a) => (
              <Input
                {...a}
                value={allocateForm.reason}
                onChange={(e) => setAllocateForm((p) => ({ ...p, reason: e.target.value }))}
                placeholder="e.g. Annual contractual allowance or promotional grant"
              />
            )}
          </Field>
        </form>
      </Modal>
    </div>
  )
}

