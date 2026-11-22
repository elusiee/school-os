import { useMemo, useRef, useState } from 'react'
import { AlertCircle, Eye, EyeOff, Info, Mail, MessageSquare, Phone, Plus, Send, Settings, Trash2 } from 'lucide-react'
import { useRefresh, useRun } from '@/features/shared/actions'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { normalizeError } from '@/lib/api/errors'
import {
  getGetSettingsNotificationQueryKey,
  useGetSettingsNotification,
  useSaveSettings,
  useTestEmailConfiguration,
} from '@/lib/api/generated/endpoints/notification-controller/notification-controller'
import { Button } from '@/components/ui/button'
import { Card, Field, Input, Skeleton } from '@/components/ui/primitives'
import { Segmented, Select } from '@/components/ui/controls'
import { EmptyState, ErrorState } from '@/components/ui/states'
import {
  buildChanges,
  EMAIL_FIELDS,
  isSecretKey,
  PROVIDER_FIELDS,
  SMS_PROVIDERS,
  type FieldDef,
  type NewSetting,
} from './delivery-settings-model'

type ChannelMode = 'EMAIL' | 'SMS' | 'WHATSAPP' | 'CUSTOM'

function isMissingConfigError(err: unknown): boolean {
  if (!err) return false
  const msg = normalizeError(err).message.toLowerCase()
  return (
    msg.includes('missing') ||
    msg.includes('not found') ||
    msg.includes('cannot be initialized') ||
    msg.includes('no configuration')
  )
}

function SecretInput({
  id,
  value,
  onChange,
  readOnly,
  placeholder,
  autoComplete = 'off',
}: {
  id?: string
  value: string
  onChange: (e: React.ChangeEvent<HTMLInputElement>) => void
  readOnly?: boolean
  placeholder?: string
  autoComplete?: string
}) {
  const [visible, setVisible] = useState(false)
  return (
    <div className="relative">
      <Input
        id={id}
        autoComplete={autoComplete}
        readOnly={readOnly}
        type={visible ? 'text' : 'password'}
        value={value}
        onChange={onChange}
        placeholder={placeholder}
        className="pr-10"
      />
      <button
        type="button"
        tabIndex={-1}
        onClick={() => setVisible((v) => !v)}
        className="absolute right-2.5 top-1/2 -translate-y-1/2 text-ink-3 hover:text-ink focus:outline-none"
        aria-label={visible ? 'Hide secret' : 'Show secret'}
      >
        {visible ? <EyeOff className="h-4 w-4" aria-hidden /> : <Eye className="h-4 w-4" aria-hidden />}
      </button>
    </div>
  )
}

/** Read and change delivery settings for Email, SMS, WhatsApp, or custom groups, and test the email gateway. */
export function DeliverySettingsTab() {
  const { has } = usePermissions()
  const canChange = has('ANNOUNCEMENT_PUBLISH')
  const run = useRun(), refresh = useRefresh()
  const save = useSaveSettings(), testEmail = useTestEmailConfiguration()

  const [channel, setChannel] = useState<ChannelMode>('EMAIL')
  const [customDraft, setCustomDraft] = useState('')
  const [customGroup, setCustomGroup] = useState('')
  const [groupError, setGroupError] = useState('')
  const [showAdvanced, setShowAdvanced] = useState(false)

  const [edits, setEdits] = useState<Record<string, string>>({})
  const [added, setAdded] = useState<NewSetting[]>([])
  const [showError, setShowError] = useState(false)
  const [testResult, setTestResult] = useState('')
  const nextId = useRef(1)

  // In backend, PhoneGatewayClient dispatches both SMS and WHATSAPP via settings group "SMS"
  const activeGroup = channel === 'CUSTOM' ? customGroup : (channel === 'WHATSAPP' ? 'SMS' : channel)

  const q = useGetSettingsNotification(activeGroup, {
    query: {
      enabled: !!activeGroup,
      retry: false,
    },
  })

  const isMissing = q.isError && isMissingConfigError(q.error)
  const isFatalError = q.isError && !isMissing

  const existing: Record<string, string> = isMissing ? {} : (q.data ?? {})
  const changes = buildChanges(existing, edits, added)
  const count = Object.keys(changes.configurations).length

  const handleChannelSwitch = (newChannel: ChannelMode) => {
    setChannel(newChannel)
    setEdits({})
    setAdded([])
    setShowError(false)
    setGroupError('')
  }

  const loadCustomGroup = (e: React.FormEvent) => {
    e.preventDefault()
    const g = customDraft.trim().toUpperCase()
    if (!g) {
      setGroupError('Enter the setting group')
      return
    }
    setGroupError('')
    setCustomGroup(g)
    setEdits({})
    setAdded([])
    setShowError(false)
  }

  const submit = async () => {
    setShowError(true)
    if (!canChange || changes.error || count === 0 || !activeGroup) return
    const ok = await run(async () => {
      await save.mutateAsync({
        data: { settingGroup: activeGroup, configurations: changes.configurations },
      })
      await refresh(getGetSettingsNotificationQueryKey(activeGroup))
    }, 'Settings saved.')
    if (ok) {
      setEdits({})
      setAdded([])
      setShowError(false)
    }
  }

  // Active provider for SMS / WhatsApp
  const currentProvider = (edits['SMS_ACTIVE_PROVIDER'] ?? existing['SMS_ACTIVE_PROVIDER'] ?? 'TWILIO').toUpperCase()

  const predefinedFields: FieldDef[] = useMemo(() => {
    if (channel === 'EMAIL') return EMAIL_FIELDS
    if (channel === 'SMS') {
      return [
        {
          key: 'SMS_ACTIVE_PROVIDER',
          label: 'Active SMS Provider',
          type: 'select',
          defaultValue: 'TWILIO',
          options: SMS_PROVIDERS,
          hint: 'Primary provider for dispatching SMS alerts.',
        },
        ...(PROVIDER_FIELDS[currentProvider] ?? []),
      ]
    }
    if (channel === 'WHATSAPP') {
      const waProviders = [
        { value: 'TWILIO', label: 'Twilio' },
        { value: 'TERMII', label: 'Termii' },
        { value: 'SENDCHAMP', label: 'Sendchamp' },
      ]
      return [
        {
          key: 'SMS_ACTIVE_PROVIDER',
          label: 'Active Phone / WhatsApp Gateway',
          type: 'select',
          defaultValue: 'TWILIO',
          options: waProviders,
          hint: 'Select the provider configured for WhatsApp business messaging.',
        },
        ...(PROVIDER_FIELDS[currentProvider] ?? []),
      ]
    }
    return []
  }, [channel, currentProvider])

  const knownKeys = useMemo(() => new Set(predefinedFields.map((f) => f.key)), [predefinedFields])
  const customOrExtraKeys = useMemo(
    () => Object.keys(existing).filter((k) => !knownKeys.has(k)).sort((a, b) => a.localeCompare(b)),
    [existing, knownKeys]
  )

  const getValue = (key: string, fallbackDefault = '') => {
    if (key in edits) return edits[key]
    if (key in existing) return existing[key]
    return fallbackDefault
  }

  return (
    <div className="grid gap-6 lg:grid-cols-[1fr_20rem]">
      <Card className="p-5">
        <div className="flex flex-wrap items-center justify-between gap-3 mb-4">
          <div>
            <h2 className="font-medium text-ink">Delivery settings</h2>
            <p className="text-sm text-ink-2">
              Configure communication gateways for delivering automated messages, announcements, and alerts.
            </p>
          </div>
        </div>

        <div className="mb-5 space-y-1.5">
          <p className="text-xs font-semibold uppercase tracking-wide text-ink-3">Choose delivery channel</p>
          <Segmented
            label="Delivery channel"
            value={channel}
            onChange={handleChannelSwitch}
            options={[
              { value: 'EMAIL', label: 'Email (SMTP)' },
              { value: 'SMS', label: 'SMS Gateway' },
              { value: 'WHATSAPP', label: 'WhatsApp' },
              { value: 'CUSTOM', label: 'Custom group' },
            ]}
          />
        </div>

        {channel === 'CUSTOM' && (
          <form onSubmit={loadCustomGroup} noValidate className="mb-5 flex flex-wrap items-end gap-3 rounded-lg border border-line bg-surface-2 p-3">
            <div className="min-w-48 flex-1">
              <Field id="ds-custom-group" label="Setting group name" hint="e.g. EMAIL, SMS, PUSH">
                {(a) => <Input {...a} placeholder="e.g. SMS" value={customDraft} onChange={(e) => setCustomDraft(e.target.value)} />}
              </Field>
            </div>
            <Button type="submit" variant="secondary" loading={q.isFetching && !!activeGroup}>
              Load settings
            </Button>
          </form>
        )}
        {channel === 'CUSTOM' && groupError && (
          <p role="alert" className="mt-2 text-sm font-medium text-danger">{groupError}</p>
        )}

        {channel === 'WHATSAPP' && (
          <div className="mb-4 rounded-lg border border-line bg-surface-2 p-3 text-xs text-ink-2 space-y-1">
            <p className="font-medium text-ink flex items-center gap-1.5">
              <Info className="h-4 w-4 text-brand shrink-0" aria-hidden />
              WhatsApp Delivery Architecture
            </p>
            <p>
              WhatsApp messaging is dispatched through your school's phone gateway (<strong className="text-ink">Twilio</strong>, <strong className="text-ink">Sendchamp</strong>, or <strong className="text-ink">Termii</strong>). Phone numbers are automatically sanitized into standard E.164 Nigerian format (<code className="font-mono">234...</code>).
            </p>
          </div>
        )}

        {isMissing && (
          <div className="mb-4 rounded-lg border border-amber-200 bg-amber-50/70 p-3 text-xs text-amber-900 dark:border-amber-900 dark:bg-amber-950/30 dark:text-amber-200">
            <p className="font-medium flex items-center gap-1.5">
              <AlertCircle className="h-4 w-4 shrink-0" aria-hidden />
              No settings saved yet for {channel === 'CUSTOM' ? customGroup : channel}
            </p>
            <p className="mt-0.5">
              Fill in the configuration details below and click <strong>Save settings</strong> to initialize your gateway.
            </p>
          </div>
        )}

        {isFatalError ? (
          <ErrorState error={q.error} onRetry={() => q.refetch()} />
        ) : q.isPending && activeGroup ? (
          <div className="space-y-3">
            {[0, 1, 2, 3].map((i) => (
              <Skeleton key={i} className="h-10 w-full" />
            ))}
          </div>
        ) : activeGroup ? (
          <div className="space-y-4">
            {predefinedFields.map((field) => {
              const val = getValue(field.key, field.defaultValue ?? '')
              const isSecret = isSecretKey(field.key) || field.type === 'password'

              if (field.type === 'select') {
                return (
                  <Field key={field.key} id={`ds-${field.key}`} label={field.label} hint={field.hint} required={field.required}>
                    {(a) => (
                      <Select
                        {...a}
                        disabled={!canChange}
                        value={val}
                        onChange={(e) => setEdits((prev) => ({ ...prev, [field.key]: e.target.value }))}
                      >
                        {(field.options ?? []).map((opt) => (
                          <option key={opt.value} value={opt.value}>
                            {opt.label}
                          </option>
                        ))}
                      </Select>
                    )}
                  </Field>
                )
              }

              return (
                <Field key={field.key} id={`ds-${field.key}`} label={field.label} hint={field.hint} required={field.required}>
                  {(a) =>
                    isSecret ? (
                      <SecretInput
                        id={a.id}
                        placeholder={field.placeholder}
                        readOnly={!canChange}
                        value={val}
                        onChange={(e) => setEdits((prev) => ({ ...prev, [field.key]: e.target.value }))}
                      />
                    ) : (
                      <Input
                        {...a}
                        placeholder={field.placeholder}
                        autoComplete="off"
                        readOnly={!canChange}
                        type={field.type === 'number' ? 'number' : 'text'}
                        value={val}
                        onChange={(e) => setEdits((prev) => ({ ...prev, [field.key]: e.target.value }))}
                      />
                    )
                  }
                </Field>
              )
            })}

            {/* Custom or Extra Settings Accordion / Section */}
            {(customOrExtraKeys.length > 0 || added.length > 0 || channel === 'CUSTOM') && (
              <div className="mt-6 border-t border-line pt-4">
                <button
                  type="button"
                  onClick={() => setShowAdvanced((v) => !v)}
                  className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-ink-2 hover:text-ink"
                >
                  <span>{showAdvanced ? 'Hide additional settings' : 'Show additional settings'}</span>
                  {customOrExtraKeys.length > 0 && <span className="rounded bg-surface-2 px-1.5 py-0.2 text-[10px]">({customOrExtraKeys.length})</span>}
                </button>

                {showAdvanced && (
                  <div className="mt-3 space-y-3">
                    {customOrExtraKeys.map((k) => (
                      <Field key={k} id={`ds-extra-${k}`} label={k}>
                        {(a) =>
                          isSecretKey(k) ? (
                            <SecretInput
                              id={a.id}
                              readOnly={!canChange}
                              value={edits[k] ?? existing[k] ?? ''}
                              onChange={(e) => setEdits((x) => ({ ...x, [k]: e.target.value }))}
                            />
                          ) : (
                            <Input
                              {...a}
                              autoComplete="off"
                              readOnly={!canChange}
                              value={edits[k] ?? existing[k] ?? ''}
                              onChange={(e) => setEdits((x) => ({ ...x, [k]: e.target.value }))}
                            />
                          )
                        }
                      </Field>
                    ))}

                    {added.map((a) => (
                      <div key={a.id} className="flex items-end gap-2">
                        <div className="flex-1">
                          <Field id={`ds-new-key-${a.id}`} label="New setting name">
                            {(f) => (
                              <Input
                                {...f}
                                placeholder="SETTING_NAME"
                                value={a.key}
                                onChange={(e) => setAdded((l) => l.map((x) => (x.id === a.id ? { ...x, key: e.target.value } : x)))}
                              />
                            )}
                          </Field>
                        </div>
                        <div className="flex-1">
                          <Field id={`ds-new-value-${a.id}`} label="New setting value">
                            {(f) =>
                              isSecretKey(a.key) ? (
                                <SecretInput
                                  id={f.id}
                                  value={a.value}
                                  onChange={(e) => setAdded((l) => l.map((x) => (x.id === a.id ? { ...x, value: e.target.value } : x)))}
                                />
                              ) : (
                                <Input
                                  {...f}
                                  autoComplete="off"
                                  value={a.value}
                                  onChange={(e) => setAdded((l) => l.map((x) => (x.id === a.id ? { ...x, value: e.target.value } : x)))}
                                />
                              )
                            }
                          </Field>
                        </div>
                        <Button
                          variant="ghost"
                          aria-label="Remove new setting"
                          onClick={() => setAdded((l) => l.filter((x) => x.id !== a.id))}
                        >
                          <Trash2 className="h-4 w-4" aria-hidden />
                        </Button>
                      </div>
                    ))}

                    {canChange && (
                      <Button
                        type="button"
                        variant="secondary"
                        onClick={() => setAdded((l) => [...l, { id: nextId.current++, key: '', value: '' }])}
                      >
                        <Plus className="h-4 w-4" aria-hidden />
                        Add custom key
                      </Button>
                    )}
                  </div>
                )}
              </div>
            )}

            {canChange && showError && changes.error && (
              <p role="alert" className="mt-3 text-sm text-danger font-medium">
                {changes.error}
              </p>
            )}

            {canChange && (
              <div className="mt-5 flex flex-wrap items-center gap-3 border-t border-line pt-4">
                <span className="flex-1 text-xs text-ink-3">
                  {count > 0 ? (
                    <span className="font-medium text-ink">
                      {count} {count === 1 ? 'setting change' : 'setting changes'} ready to save
                    </span>
                  ) : (
                    'No unsaved changes'
                  )}
                </span>
                <Button onClick={submit} disabled={count === 0 && !changes.error} loading={save.isPending}>
                  Save settings
                </Button>
              </div>
            )}
          </div>
        ) : (
          <EmptyState title="Select a delivery channel above to inspect or configure its settings." />
        )}
      </Card>

      {/* Side card: Diagnostic test & quick help */}
      <div className="space-y-4">
        {canChange && (
          <Card className="p-5">
            <h2 className="font-medium text-ink flex items-center gap-2">
              <Mail className="h-4 w-4 text-brand" aria-hidden />
              Test Email Gateway
            </h2>
            <p className="mb-4 text-xs text-ink-2">
              Dispatches a diagnostic connection test to verify your school's SMTP settings with the mail server.
            </p>
            <Button
              variant="secondary"
              loading={testEmail.isPending}
              onClick={() =>
                void run(async () => {
                  const res = await testEmail.mutateAsync()
                  setTestResult(String(res))
                }, 'SMTP validation completed.')
              }
            >
              <Send className="h-4 w-4" aria-hidden />
              Test SMTP Connection
            </Button>
            {testResult && (
              <p role="status" className="mt-3 whitespace-pre-line rounded-lg bg-surface-2 p-3 text-xs font-mono text-ink">
                {testResult}
              </p>
            )}
          </Card>
        )}

        <Card className="p-5">
          <h2 className="text-sm font-semibold text-ink flex items-center gap-2">
            <Settings className="h-4 w-4 text-ink-3" aria-hidden />
            Gateway Guidelines
          </h2>
          <div className="mt-3 space-y-2.5 text-xs text-ink-2">
            <div>
              <p className="font-medium text-ink">Email (SMTP)</p>
              <p className="text-ink-3">
                For Gmail, generate an <strong>App Password</strong>. For Mailgun/Sendgrid, use your SMTP credentials.
              </p>
            </div>
            <div>
              <p className="font-medium text-ink">SMS & WhatsApp</p>
              <p className="text-ink-3">
                Nigerian schools typically use <strong>Termii</strong> or <strong>Sendchamp</strong> for local DND delivery, or <strong>Twilio</strong> for global delivery.
              </p>
            </div>
            <div>
              <p className="font-medium text-ink">Security</p>
              <p className="text-ink-3">
                Sensitive keys such as tokens, API keys, and passwords are encrypted by the backend vault before database persistence.
              </p>
            </div>
          </div>
        </Card>
      </div>
    </div>
  )
}
