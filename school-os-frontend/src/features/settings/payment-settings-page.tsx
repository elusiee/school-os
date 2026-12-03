import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Badge, Card, Field, Input, Skeleton, Textarea } from '@/components/ui/primitives'
import { Select, Switch } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { PageHeader, ErrorState } from '@/components/ui/states'
import {
  getSchoolPaymentSettings,
  saveSchoolPaymentSettings,
  getSchoolCurrency,
  saveSchoolCurrency,
  type PaymentSettingsInput,
  type SchoolPaymentSettings,
} from '@/lib/api/payment-settings'
import { CURRENCIES } from '@/features/settings/validate'
import { getGetMyOrganizationQueryKey } from '@/lib/api/generated/endpoints/organization-controller/organization-controller'
import { useRun } from '@/features/shared/actions'
import { ReportCardFeePolicySettings } from './report-card-fee-policy-settings'

const KEY = ['finance', 'payment-settings'] as const

/** School-owned payment details: what parents pay into and which provider to use. */
export function PaymentSettingsPage() {
  const queryClient = useQueryClient()
  const run = useRun()
  const query = useQuery({ queryKey: KEY, queryFn: getSchoolPaymentSettings })
  const [form, setForm] = useState<PaymentSettingsInput | null>(null)
  const [currency, setCurrency] = useState('')
  const currencyQuery = useQuery({ queryKey: ['finance', 'school-currency'], queryFn: getSchoolCurrency })
  const currencySave = useMutation({
    mutationFn: (code: string) => saveSchoolCurrency(code),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: getGetMyOrganizationQueryKey() })
      await queryClient.invalidateQueries({ queryKey: ['finance', 'school-currency'] })
    },
  })

  useEffect(() => {
    if (currencyQuery.data && !currency) setCurrency(currencyQuery.data.currency)
  }, [currencyQuery.data, currency])

  useEffect(() => {
    if (query.data && !form) {
      const d: SchoolPaymentSettings = query.data
      setForm({
        manualPaymentEnabled: d.manualPaymentEnabled,
        bankName: d.bankName ?? '',
        accountName: d.accountName ?? '',
        accountNumber: d.accountNumber ?? '',
        paymentInstructions: d.paymentInstructions ?? '',
        bankDetails: d.bankDetails ?? '',
        paymentProvider: d.paymentProvider || 'PAYSTACK',
        paystackPublicKey: d.paystackPublicKey ?? '',
      })
    }
  }, [query.data, form])

  const save = useMutation({
    mutationFn: (data: PaymentSettingsInput) => saveSchoolPaymentSettings(data),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: KEY }),
  })

  const update = <K extends keyof PaymentSettingsInput>(key: K, value: PaymentSettingsInput[K]) =>
    setForm((prev) => (prev ? { ...prev, [key]: value } : prev))

  const onSave = () => {
    if (!form) return
    void run(async () => {
      await save.mutateAsync(form)
    }, 'Payment settings saved.')
  }

  return (
    <>
      <PageHeader
        title="Payment settings"
        description="Tell parents where to pay by bank transfer, and choose the online payment provider for this school."
      />
      {query.isPending ? (
        <Card className="p-6"><Skeleton className="h-40 w-full" /></Card>
      ) : query.isError ? (
        <ErrorState error={query.error} onRetry={() => query.refetch()} />
      ) : !form ? null : (
        <div className="space-y-5">
          <Card className="space-y-4 p-5">
            <div className="flex items-center justify-between">
              <div>
                <h2 className="font-semibold text-ink">Manual bank payment</h2>
                <p className="text-sm text-ink-2">Parents see these details on the Bills page and upload their transfer receipt.</p>
              </div>
              <Switch
                label="Enable manual bank payment"
                checked={form.manualPaymentEnabled}
                onCheckedChange={(v) => update('manualPaymentEnabled', v)}
              />
            </div>
            <Field
              id="bank-details"
              label="Transfer details"
              hint="Write everything parents need: bank name, account name and number, routing/branch codes, and any instructions. Shown exactly as typed on the Bills page."
            >
              {(a) => (
                <Textarea
                  {...a}
                  rows={7}
                  value={form.bankDetails ?? ''}
                  onChange={(e) => update('bankDetails', e.target.value)}
                  placeholder={'Bank: Access Bank\nAccount name: Greenfield Academy\nAccount number: 0123456789\nBranch / routing code: …\nInstructions: use the student name as the transfer narrative.'}
                />
              )}
            </Field>
          </Card>

          <Card className="space-y-3 p-5">
            <div>
              <h2 className="font-semibold text-ink">Base currency</h2>
              <p className="text-sm text-ink-2">One currency for the whole school. Fees, bills, payments, receipts and every parent screen use it automatically. Online checkout charges in this currency too.</p>
            </div>
            <div className="flex flex-wrap items-end gap-3">
              <div className="w-64">
                <Field id="school-currency" label="Currency">
                  {(a) => (
                    <Select {...a} value={currency} onChange={(e) => setCurrency(e.target.value)}>
                      {!CURRENCIES.some((c) => c.code === currency) && <option>{currency}</option>}
                      {CURRENCIES.map((c) => <option key={c.code} value={c.code}>{c.code} · {c.name}</option>)}
                    </Select>
                  )}
                </Field>
              </div>
              <Button
                variant="secondary"
                disabled={!currency || currency === currencyQuery.data?.currency || currencySave.isPending}
                onClick={() => void run(async () => {
                  await currencySave.mutateAsync(currency)
                }, 'School currency updated everywhere.')}
              >
                Save currency
              </Button>
            </div>
            <Badge tone="ok">
              Preview: {currencyQuery.data?.symbol ?? ''}{new Intl.NumberFormat(currencyQuery.data?.locale ?? 'en-NG').format(125000.5)}
            </Badge>
          </Card>

          <Card className="space-y-4 p-5">
            <div>
              <h2 className="font-semibold text-ink">Online payment provider</h2>
              <p className="text-sm text-ink-2">Keys are encrypted at rest and are never shown again after saving.</p>
            </div>
            <Field id="payment-provider" label="Provider">
              {(a) => (
                <Select {...a} value={form.paymentProvider} onChange={(e) => update('paymentProvider', e.target.value)}>
                  <option value="PAYSTACK">Paystack</option>
                </Select>
              )}
            </Field>
            <div className="grid gap-4 sm:grid-cols-2">
              <Field id="public-key" label="Paystack public key">
                {(a) => <Input {...a} value={form.paystackPublicKey ?? ''} onChange={(e) => update('paystackPublicKey', e.target.value)} placeholder="Paste your Paystack public key" />}
              </Field>
              <Field id="secret-key" label="Paystack secret key" hint="Leave blank to keep the stored key.">
                {(a) => <Input {...a} type="password" value={form.paystackSecretKey ?? ''} onChange={(e) => update('paystackSecretKey', e.target.value)} placeholder={query.data?.paystackSecretConfigured ? '••••••••' : 'Paste your Paystack secret key'} />}
              </Field>
            </div>
            <Badge tone={query.data?.paystackSecretConfigured ? 'ok' : 'warn'}>
              {query.data?.paystackSecretConfigured ? 'Secret key configured' : 'Using the deployment-wide key'}
            </Badge>
          </Card>

          <div className="flex justify-end">
            <Button onClick={onSave} disabled={save.isPending}>Save payment settings</Button>
          </div>

          <ReportCardFeePolicySettings />
        </div>
      )}
    </>
  )
}
