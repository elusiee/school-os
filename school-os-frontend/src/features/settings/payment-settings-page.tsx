import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Badge, Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Select, Switch } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'
import { PageHeader, ErrorState } from '@/components/ui/states'
import {
  getSchoolPaymentSettings,
  saveSchoolPaymentSettings,
  type PaymentSettingsInput,
  type SchoolPaymentSettings,
} from '@/lib/api/payment-settings'
import { useRun } from '@/features/shared/actions'

const KEY = ['finance', 'payment-settings'] as const

/** School-owned payment details: what parents pay into and which provider to use. */
export function PaymentSettingsPage() {
  const queryClient = useQueryClient()
  const run = useRun()
  const query = useQuery({ queryKey: KEY, queryFn: getSchoolPaymentSettings })
  const [form, setForm] = useState<PaymentSettingsInput | null>(null)

  useEffect(() => {
    if (query.data && !form) {
      const d: SchoolPaymentSettings = query.data
      setForm({
        manualPaymentEnabled: d.manualPaymentEnabled,
        bankName: d.bankName ?? '',
        accountName: d.accountName ?? '',
        accountNumber: d.accountNumber ?? '',
        paymentInstructions: d.paymentInstructions ?? '',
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
            <div className="grid gap-4 sm:grid-cols-2">
              <Field id="bank-name" label="Bank name">
                {(a) => <Input {...a} value={form.bankName ?? ''} onChange={(e) => update('bankName', e.target.value)} placeholder="e.g. Access Bank" />}
              </Field>
              <Field id="account-name" label="Account name">
                {(a) => <Input {...a} value={form.accountName ?? ''} onChange={(e) => update('accountName', e.target.value)} placeholder="School official account name" />}
              </Field>
              <Field id="account-number" label="Account number">
                {(a) => <Input {...a} value={form.accountNumber ?? ''} onChange={(e) => update('accountNumber', e.target.value)} placeholder="0123456789" />}
              </Field>
              <Field id="payment-instructions" label="Instructions for parents" hint="Shown above the receipt upload.">
                {(a) => <Input {...a} value={form.paymentInstructions ?? ''} onChange={(e) => update('paymentInstructions', e.target.value)} placeholder="Include the student name as the transfer narrative." />}
              </Field>
            </div>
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
        </div>
      )}
    </>
  )
}
