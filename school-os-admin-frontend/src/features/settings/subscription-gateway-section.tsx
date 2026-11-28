import { useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { CreditCard, KeyRound } from 'lucide-react'
import {
  getGetAllSettingsQueryKey,
  useSaveOrUpdateSetting,
} from '@/lib/api/generated/endpoints/platform-setting-controller/platform-setting-controller'
import type { PlatformSettingResponse } from '@/lib/api/generated/model'
import {
  listSubscriptionProviders,
  subscriptionBillingKeys,
} from '@/lib/api/subscription-billing'
import { useAdminPermissions } from '@/lib/permissions/use-admin-permissions'
import { queryClient } from '@/lib/api/query-client'
import { useToasts } from '@/stores/toast'
import { Card, Badge, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { Button } from '@/components/ui/button'

const KEYS = {
  provider: 'SUBSCRIPTION.PAYMENT_PROVIDER',
  secret: 'SUBSCRIPTION.PAYSTACK.SECRET_KEY',
  webhookSecret: 'SUBSCRIPTION.PAYSTACK.WEBHOOK_SECRET',
  callbackUrl: 'SUBSCRIPTION.PAYMENT.CALLBACK_URL',
  returnUrl: 'SUBSCRIPTION.PAYMENT.RETURN_URL',
  initializeUrl: 'SUBSCRIPTION.PAYSTACK.INITIALIZE_URL',
  verifyUrl: 'SUBSCRIPTION.PAYSTACK.VERIFY_URL',
} as const

type Form = {
  provider: string
  secret: string
  webhookSecret: string
  callbackUrl: string
  returnUrl: string
  initializeUrl: string
  verifyUrl: string
}

const EMPTY_FORM: Form = {
  provider: '', secret: '', webhookSecret: '', callbackUrl: '', returnUrl: '', initializeUrl: '', verifyUrl: '',
}

function settingValue(settings: PlatformSettingResponse[], key: string): string {
  return settings.find((s) => s.settingKey === key)?.settingValue ?? ''
}

function isConfigured(settings: PlatformSettingResponse[], key: string): boolean {
  const value = settingValue(settings, key)
  return value.trim() !== '' && value !== '********'
}

export function SubscriptionGatewaySection({ settings }: { settings: PlatformSettingResponse[] }) {
  const { push: toast } = useToasts()
  const { allows } = useAdminPermissions()
  const canManage = allows({ permission: 'SYSTEM_MANAGE' })
  const save = useSaveOrUpdateSetting()
  const providersQuery = useQuery({
    queryKey: subscriptionBillingKeys.providers,
    queryFn: listSubscriptionProviders,
    retry: false,
  })

  const [form, setForm] = useState<Form>(EMPTY_FORM)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    setForm({
      provider: settingValue(settings, KEYS.provider) || 'MANUAL',
      // Never prefill a masked secret: an empty field means "keep current value".
      secret: '',
      webhookSecret: '',
      callbackUrl: settingValue(settings, KEYS.callbackUrl),
      returnUrl: settingValue(settings, KEYS.returnUrl),
      initializeUrl: settingValue(settings, KEYS.initializeUrl),
      verifyUrl: settingValue(settings, KEYS.verifyUrl),
    })
  }, [settings])

  const providerOptions = Array.from(new Set(['MANUAL', 'PAYSTACK', ...Object.keys(providersQuery.data ?? {})]))
  const secretConfigured = isConfigured(settings, KEYS.secret)
  const webhookConfigured = isConfigured(settings, KEYS.webhookSecret)

  const update = (field: keyof Form, value: string) => setForm((current) => ({ ...current, [field]: value }))

  const handleSave = async () => {
    setError(null)
    const entries: { key: string; value: string; sensitive: boolean; description: string }[] = [
      { key: KEYS.provider, value: form.provider, sensitive: false, description: 'Default subscription payment provider code.' },
      { key: KEYS.callbackUrl, value: form.callbackUrl.trim(), sensitive: false, description: 'Provider callback URL after subscription checkout.' },
      { key: KEYS.returnUrl, value: form.returnUrl.trim(), sensitive: false, description: 'Return URL shown after checkout.' },
      { key: KEYS.initializeUrl, value: form.initializeUrl.trim(), sensitive: false, description: 'Optional Paystack initialize URL override.' },
      { key: KEYS.verifyUrl, value: form.verifyUrl.trim(), sensitive: false, description: 'Optional Paystack verify URL override.' },
    ]
    if (form.secret.trim()) {
      entries.push({ key: KEYS.secret, value: form.secret.trim(), sensitive: true, description: 'Paystack secret key for subscriptions (encrypted).' })
    }
    if (form.webhookSecret.trim()) {
      entries.push({ key: KEYS.webhookSecret, value: form.webhookSecret.trim(), sensitive: true, description: 'Paystack webhook secret for subscriptions (encrypted).' })
    }

    try {
      for (const entry of entries) {
        await save.mutateAsync({
          data: {
            settingKey: entry.key,
            settingValue: entry.value,
            description: entry.description,
            isSensitive: entry.sensitive,
          },
        })
      }
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: getGetAllSettingsQueryKey() }),
        queryClient.invalidateQueries({ queryKey: subscriptionBillingKeys.providers }),
      ])
      setForm((current) => ({ ...current, secret: '', webhookSecret: '' }))
      toast('Subscription gateway settings saved.', 'ok')
    } catch (err) {
      const message = err instanceof Error && err.message ? err.message : 'Failed to save subscription gateway settings.'
      setError(message)
      toast(message, 'danger')
    }
  }

  return (
    <Card className="p-5">
      <div className="mb-4 flex items-start gap-3">
        <div className="rounded-xl bg-brand-soft p-2.5 text-brand"><CreditCard className="h-5 w-5" /></div>
        <div>
          <h3 className="text-base font-semibold text-ink">Subscription payment gateway</h3>
          <p className="mt-1 text-sm text-ink-2">
            Keys live here as Platform properties. Secrets are encrypted at rest and never displayed again.
          </p>
        </div>
      </div>

      {error && <p role="alert" className="mb-3 rounded-lg bg-danger-soft px-3 py-2 text-sm text-danger">{error}</p>}
      {!canManage && (
        <p className="mb-3 rounded-lg bg-warn-soft px-3 py-2 text-sm text-warn">
          You need <strong>SYSTEM_MANAGE</strong> to update these values.
        </p>
      )}

      <div className="grid gap-4 lg:grid-cols-2">
        <Field id="gateway-provider" label="Default provider">
          {(a) => (
            <Select {...a} value={form.provider} onChange={(e) => update('provider', e.target.value)} disabled={!canManage}>
              {providerOptions.map((code) => <option key={code} value={code}>{code}</option>)}
            </Select>
          )}
        </Field>

        <Field id="gateway-secret" label="Paystack secret key" hint="Leave blank to keep the current key.">
          {(a) => (
            <Input
              {...a}
              type="password"
              autoComplete="new-password"
              value={form.secret}
              onChange={(e) => update('secret', e.target.value)}
              placeholder={secretConfigured ? '•••••••••••• (configured)' : 'Enter secret key'}
              disabled={!canManage}
            />
          )}
        </Field>

        <Field id="gateway-webhook-secret" label="Paystack webhook secret" hint="Leave blank to keep the current key.">
          {(a) => (
            <Input
              {...a}
              type="password"
              autoComplete="new-password"
              value={form.webhookSecret}
              onChange={(e) => update('webhookSecret', e.target.value)}
              placeholder={webhookConfigured ? '•••••••••••• (configured)' : 'Enter webhook secret'}
              disabled={!canManage}
            />
          )}
        </Field>

        <Field id="gateway-callback" label="Admin checkout callback URL" hint="Where platform-admin subscription payments redirect. Blank uses the admin portal's /billing/callback.">
          {(a) => <Input {...a} value={form.callbackUrl} onChange={(e) => update('callbackUrl', e.target.value)} placeholder="http://localhost:5174/billing/callback" disabled={!canManage} />}
        </Field>

        <Field id="gateway-return" label="School portal base URL" hint="Base URL used to build each school's /{slug}/subscription/callback redirect. Blank uses the configured school portal base URL.">
          {(a) => <Input {...a} value={form.returnUrl} onChange={(e) => update('returnUrl', e.target.value)} placeholder="http://localhost:5173" disabled={!canManage} />}
        </Field>

        <div className="flex items-end gap-2">
          <Badge tone={secretConfigured ? 'ok' : 'warn'}>
            <KeyRound className="mr-1 h-3 w-3" />
            {secretConfigured ? 'Key configured' : 'Key not configured'}
          </Badge>
          <Badge tone={webhookConfigured ? 'ok' : 'warn'}>
            {webhookConfigured ? 'Webhook secret configured' : 'Webhook secret missing'}
          </Badge>
        </div>
      </div>

      <details className="mt-4 rounded-xl border border-line bg-surface-2">
        <summary className="cursor-pointer px-3 py-2 text-xs font-medium text-ink-2">Advanced provider URLs</summary>
        <div className="grid gap-4 p-3 sm:grid-cols-2">
          <Field id="gateway-init-url" label="Initialize URL">
            {(a) => <Input {...a} value={form.initializeUrl} onChange={(e) => update('initializeUrl', e.target.value)} placeholder="https://api.paystack.co/transaction/initialize" disabled={!canManage} />}
          </Field>
          <Field id="gateway-verify-url" label="Verify URL">
            {(a) => <Input {...a} value={form.verifyUrl} onChange={(e) => update('verifyUrl', e.target.value)} placeholder="https://api.paystack.co/transaction/verify/" disabled={!canManage} />}
          </Field>
        </div>
      </details>

      <div className="mt-4 flex justify-end">
        <Button onClick={handleSave} loading={save.isPending} disabled={!canManage}>
          Save gateway settings
        </Button>
      </div>
    </Card>
  )
}
