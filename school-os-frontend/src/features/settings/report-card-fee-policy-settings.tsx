import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { ShieldAlert, ShieldCheck } from 'lucide-react'
import {
  getReportCardFeePolicy,
  reportCardFeePolicyKeys,
  saveReportCardFeePolicy,
  type ReportCardFeePolicyInput,
} from '@/lib/api/report-card-fee-policy'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useRun } from '@/features/shared/actions'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { Switch } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { ErrorState } from '@/components/ui/states'

/**
 * School Owner configuration card for fee-based parent report-card access controls.
 * Mounted inside Payment Settings; editable only by SCHOOL_OWNER.
 */
export function ReportCardFeePolicySettings() {
  const { isSchoolOwner } = usePermissions()
  const qc = useQueryClient()
  const run = useRun()
  const query = useQuery({
    queryKey: reportCardFeePolicyKeys.policy,
    queryFn: getReportCardFeePolicy,
    retry: false,
  })
  const [form, setForm] = useState<ReportCardFeePolicyInput | null>(null)

  useEffect(() => {
    if (query.data) {
      setForm({
        allowPartPaymentAccess: query.data.allowPartPaymentAccess,
        allowOwingSchoolFees: query.data.allowOwingSchoolFees,
        allowOwingOtherFees: query.data.allowOwingOtherFees,
      })
    }
  }, [query.data])

  const save = useMutation({
    mutationFn: (payload: ReportCardFeePolicyInput) => saveReportCardFeePolicy(payload),
    onSuccess: (updated) => {
      qc.setQueryData(reportCardFeePolicyKeys.policy, updated)
      void qc.invalidateQueries({ queryKey: ['report-card', 'access'] })
    },
  })

  const dirty = !!form && !!query.data && (
    form.allowPartPaymentAccess !== query.data.allowPartPaymentAccess
    || form.allowOwingSchoolFees !== query.data.allowOwingSchoolFees
    || form.allowOwingOtherFees !== query.data.allowOwingOtherFees
  )

  const onSave = () => {
    if (!form || !isSchoolOwner) return
    void run(async () => {
      await save.mutateAsync(form)
    }, 'Report card access & fee clearance policy saved.')
  }

  return (
    <Card id="report-card-fee-policy" className="space-y-4 p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="font-semibold text-ink">Report Card Access &amp; Fee Clearance Policy</h2>
          <p className="mt-0.5 text-sm text-ink-2">
            Choose whether parents and guardians can view their children&apos;s report cards when school or other fee obligations remain unpaid. Staff and teachers keep their existing access.
          </p>
        </div>
        {query.data && (
          <Badge tone={query.data.allowPartPaymentAccess && query.data.allowOwingSchoolFees && query.data.allowOwingOtherFees ? 'ok' : 'brand'}>
            {query.data.configured ? 'Configured' : 'Default (Unrestricted)'}
          </Badge>
        )}
      </div>

      {!isSchoolOwner && (
        <p className="flex items-center gap-2 rounded-lg bg-surface-2 px-3 py-2 text-xs text-ink-2">
          <ShieldAlert className="h-4 w-4 shrink-0 text-warn" aria-hidden />
          Only the School Owner can modify report-card fee clearance policies.
        </p>
      )}

      {query.isPending ? (
        <Skeleton className="h-36 w-full" />
      ) : query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : !form ? null : (
        <div className="space-y-4 divide-y divide-line">
          <div className="flex items-start justify-between gap-4 pt-1">
            <div>
              <p className="text-sm font-medium text-ink">
                Can parents or guardians of students who have made part payment of school fees view their children&apos;s results?
              </p>
              <p className="mt-1 text-xs text-ink-3">
                {form.allowPartPaymentAccess
                  ? 'Yes — Parents who have made a verified part payment toward school fees can view results, subject to the other restrictions below.'
                  : 'No — Report cards stay locked for part-paid students until the applicable school-fee balance is settled in full.'}
              </p>
            </div>
            <div className="flex shrink-0 items-center gap-2">
              <span className="text-xs font-medium text-ink-2">{form.allowPartPaymentAccess ? 'Yes' : 'No'}</span>
              <Switch
                label="Allow report card access for part payment of school fees"
                checked={form.allowPartPaymentAccess}
                disabled={!isSchoolOwner || save.isPending}
                onCheckedChange={(v) => setForm((prev) => (prev ? { ...prev, allowPartPaymentAccess: v } : prev))}
              />
            </div>
          </div>

          <div className="flex items-start justify-between gap-4 pt-4">
            <div>
              <p className="text-sm font-medium text-ink">
                Can parents or guardians of students who have outstanding school fees view their children&apos;s results?
              </p>
              <p className="mt-1 text-xs text-ink-3">
                {form.allowOwingSchoolFees
                  ? 'Yes — Parents can view report cards even when no payment has been recorded against outstanding school fees, subject to other restrictions.'
                  : 'No — Report cards are restricted when a student has unpaid school fees with no verified payment.'}
              </p>
            </div>
            <div className="flex shrink-0 items-center gap-2">
              <span className="text-xs font-medium text-ink-2">{form.allowOwingSchoolFees ? 'Yes' : 'No'}</span>
              <Switch
                label="Allow report card access when owing school fees"
                checked={form.allowOwingSchoolFees}
                disabled={!isSchoolOwner || save.isPending}
                onCheckedChange={(v) => setForm((prev) => (prev ? { ...prev, allowOwingSchoolFees: v } : prev))}
              />
            </div>
          </div>

          <div className="flex items-start justify-between gap-4 pt-4">
            <div>
              <p className="text-sm font-medium text-ink">
                Can parents or guardians of students who have outstanding fees other than school fees view their children&apos;s results?
              </p>
              <p className="mt-1 text-xs text-ink-3">
                {form.allowOwingOtherFees
                  ? 'Yes — Outstanding balances on non-school fees (such as levies, transport, or uniforms) do not block report-card access.'
                  : 'No — Parents must clear outstanding non-school fee obligations before report cards become accessible.'}
              </p>
            </div>
            <div className="flex shrink-0 items-center gap-2">
              <span className="text-xs font-medium text-ink-2">{form.allowOwingOtherFees ? 'Yes' : 'No'}</span>
              <Switch
                label="Allow report card access when owing other fees"
                checked={form.allowOwingOtherFees}
                disabled={!isSchoolOwner || save.isPending}
                onCheckedChange={(v) => setForm((prev) => (prev ? { ...prev, allowOwingOtherFees: v } : prev))}
              />
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 pt-4">
            <p className="flex items-center gap-1.5 text-xs text-ink-3">
              <ShieldCheck className="h-3.5 w-3.5 text-brand" aria-hidden />
              Changes apply immediately to subsequent parent report-card views across all academic sessions.
            </p>
            {isSchoolOwner && (
              <Button size="sm" variant="secondary" disabled={!dirty || save.isPending} loading={save.isPending} onClick={onSave}>
                Save access policy
              </Button>
            )}
          </div>
        </div>
      )}
    </Card>
  )
}
