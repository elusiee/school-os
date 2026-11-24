import { useEffect, useMemo, useState } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { QRCodeSVG } from 'qrcode.react'
import { Check, Copy, Download, KeyRound, ShieldCheck, ShieldOff, Smartphone } from 'lucide-react'
import { twoFactorCodeSchema, type TwoFactorCodeValues } from '@/features/auth/schemas'
import {
  confirmTwoFactor, disableTwoFactor, getTwoFactorStatus, regenerateTwoFactorRecoveryCodes,
  setupTwoFactor, twoFactorStatusKey,
  type TwoFactorSetup,
} from '@/lib/api/two-factor'
import { ApiError, normalizeError } from '@/lib/api/errors'
import { api } from '@/lib/api/client'
import { saveBlob } from '@/lib/download'
import { useToasts } from '@/stores/toast'
import { Button } from '@/components/ui/button'
import { Modal } from '@/components/ui/dialog'
import { Badge, Card, Field, Input, PasswordInput, Skeleton } from '@/components/ui/primitives'
import { Switch } from '@/components/ui/controls'
import { ErrorState, PageHeader } from '@/components/ui/states'
import {
  schoolRecaptchaKey,
  useSchoolRecaptcha,
  useUpdateSchoolRecaptcha,
} from '@/lib/api/school-recaptcha'
import { usePermissions } from '@/lib/permissions/use-permissions'

const disableSchema = z.object({
  password: z.string().min(1, 'Enter your password'),
  code: z.string().trim().min(1, 'Enter the code from your authenticator app').max(32, 'That code is too long'),
})
type DisableValues = z.infer<typeof disableSchema>

/** The server hides whether a password or a code was wrong, so say both. */
const failureMessage = (error: ApiError): string => {
  if (error.status === 503) return 'Two-factor authentication is not available on this server right now.'
  if (error.kind === 'conflict') return 'Two-factor authentication has already changed. Refresh and try again.'
  if (error.kind === 'unauthorized') return 'That password or code did not match. Check it and try again.'
  if (error.kind === 'rate_limited') {
    return error.retryAfter
      ? `Too many attempts. Wait ${error.retryAfter} seconds and try again.`
      : 'Too many attempts. Wait a moment and try again.'
  }
  return error.message
}

const enabledAtLabel = (value?: string) => {
  if (!value) return '-'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '-' : new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(date)
}

const groupSecret = (secret: string) => secret.replace(/(.{4})/g, '$1 ').trim()

const downloadCodes = (codes: string[]) => {
  const text = [
    'School OS recovery codes',
    '',
    'Each code can be used once. Keep this file somewhere safe and offline.',
    '',
    ...codes,
  ].join('\r\n')
  saveBlob(new Blob([text], { type: 'text/plain;charset=utf-8' }), 'school-os-recovery-codes.txt')
}

/** Shown once, after codes are created. The user must acknowledge before leaving. */
function RecoveryCodesPanel({ codes, onDone }: { codes: string[]; onDone: () => void }) {
  const [acknowledged, setAcknowledged] = useState(false)
  const [copied, setCopied] = useState(false)
  const toast = useToasts((s) => s.push)

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(codes.join('\n'))
      setCopied(true)
      setTimeout(() => setCopied(false), 2000)
    } catch {
      toast('Copy failed. Select the codes and copy them by hand.', 'danger')
    }
  }

  return (
    <div className="space-y-4">
      <div role="alert" className="rounded-lg border border-warn/30 bg-warn-soft px-3 py-2.5 text-sm text-warn">
        These codes are shown once. Each one can be used a single time if you lose access to your authenticator app.
      </div>
      <ul className="grid gap-2 rounded-xl border border-line bg-surface-2 p-3 font-mono text-sm text-ink sm:grid-cols-2">
        {codes.map((code) => <li key={code} className="rounded-md bg-surface px-2.5 py-1.5 tracking-wide">{code}</li>)}
      </ul>
      <div className="flex flex-wrap gap-2">
        <Button variant="secondary" size="sm" onClick={copy}>
          <Copy className="h-4 w-4" aria-hidden />{copied ? 'Copied' : 'Copy all'}
        </Button>
        <Button variant="secondary" size="sm" onClick={() => downloadCodes(codes)}>
          <Download className="h-4 w-4" aria-hidden />Download
        </Button>
      </div>
      <label className="flex items-start gap-2 text-sm text-ink-2">
        <input type="checkbox" className="mt-0.5 h-4 w-4 accent-[var(--brand)]" checked={acknowledged} onChange={(e) => setAcknowledged(e.target.checked)} />
        <span>I have saved these codes somewhere safe. I understand they will not be shown again.</span>
      </label>
      <Button className="w-full" disabled={!acknowledged} onClick={onDone}>Done</Button>
    </div>
  )
}

function SetupDialog({ data, onClose, onFinished }: { data: TwoFactorSetup | null; onClose: () => void; onFinished: () => void }) {
  const [codes, setCodes] = useState<string[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [now, setNow] = useState(() => Date.now())
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<TwoFactorCodeValues>({ resolver: zodResolver(twoFactorCodeSchema), defaultValues: { code: '' } })
  const expiresAt = useMemo(() => (data ? Date.now() + data.expiresIn * 1000 : 0), [data])
  const remaining = Math.max(0, Math.ceil((expiresAt - now) / 1000))
  const expired = remaining <= 0

  // Each setup run starts clean: a later run must never show the previous recovery codes.
  useEffect(() => {
    if (data) return
    setCodes(null)
    setError(null)
    reset({ code: '' })
  }, [data, reset])

  useEffect(() => {
    if (!data || codes) return
    setNow(Date.now())
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [data, codes])

  // While the one-time codes are on screen the only way out is the acknowledged "Done" button.
  const close = () => {
    if (!codes) onClose()
  }

  const submit = handleSubmit(async (values) => {
    setError(null)
    try {
      const res = await confirmTwoFactor(values.code)
      setCodes(res.recoveryCodes)
    } catch (e) {
      setError(failureMessage(normalizeError(e)))
    }
  })

  return (
    <Modal
      open={!!data}
      onOpenChange={(open) => { if (!open) close() }}
      title={codes ? 'Save your recovery codes' : 'Set up two-factor authentication'}
      description={codes ? undefined : 'Scan the code with an authenticator app, then enter the 6-digit code it shows.'}
      footer={codes ? undefined : (
        <>
          <Button variant="secondary" onClick={onClose}>Cancel</Button>
          <Button form="two-factor-confirm" type="submit" loading={isSubmitting} disabled={expired}>Turn on</Button>
        </>
      )}
    >
      {codes ? <RecoveryCodesPanel codes={codes} onDone={onFinished} /> : data && (
        <div className="space-y-4">
          {error && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{error}</div>}
          <div className="flex flex-col items-center gap-3 rounded-xl border border-line bg-surface p-4 sm:flex-row sm:items-start">
            <div className="shrink-0 rounded-lg bg-white p-2">
              <QRCodeSVG value={data.otpauthUri} size={148} marginSize={0} aria-label="Two-factor setup QR code" />
            </div>
            <div className="min-w-0 space-y-2 text-sm text-ink-2">
              <p className="font-medium text-ink">Can't scan it?</p>
              <p>Enter this key in your authenticator app instead.</p>
              <p className="break-all rounded-lg bg-surface-2 px-2.5 py-2 font-mono text-sm tracking-wider text-ink">{groupSecret(data.secret)}</p>
              <p className="text-xs text-ink-3">{data.issuer} · {data.account}</p>
            </div>
          </div>
          <form id="two-factor-confirm" onSubmit={submit} noValidate className="space-y-4">
            <Field id="two-factor-code" label="Verification code" required error={errors.code?.message}
              hint={expired ? 'This setup has expired. Cancel and start again.' : `Enter the code from your app. Setup expires in ${Math.floor(remaining / 60)}:${(remaining % 60).toString().padStart(2, '0')}.`}>
              {(a) => <Input {...a} autoFocus autoComplete="one-time-code" placeholder="123456" {...register('code')} />}
            </Field>
          </form>
        </div>
      )}
    </Modal>
  )
}

function RegenerateDialog({ open, onOpenChange, onFinished }: { open: boolean; onOpenChange: (open: boolean) => void; onFinished: () => void }) {
  const [codes, setCodes] = useState<string[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<TwoFactorCodeValues>({ resolver: zodResolver(twoFactorCodeSchema), defaultValues: { code: '' } })

  useEffect(() => {
    if (!open) {
      reset({ code: '' })
      setCodes(null)
      setError(null)
    }
  }, [open, reset])

  const submit = handleSubmit(async (values) => {
    setError(null)
    try {
      const res = await regenerateTwoFactorRecoveryCodes(values.code)
      setCodes(res.recoveryCodes)
    } catch (e) {
      setError(failureMessage(normalizeError(e)))
    }
  })

  const finish = () => {
    onOpenChange(false)
    onFinished()
  }

  return (
    <Modal
      open={open}
      // The fresh codes must be acknowledged; Done is the only way out once they are shown.
      onOpenChange={(next) => { if (!next && !codes) finish() }}
      title={codes ? 'Save your new recovery codes' : 'Regenerate recovery codes'}
      description={codes ? undefined : 'Every code you were given before will stop working as soon as new ones are created.'}
      footer={codes ? undefined : (
        <>
          <Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button>
          <Button form="two-factor-regenerate" type="submit" loading={isSubmitting}>Regenerate</Button>
        </>
      )}
    >
      {codes ? <RecoveryCodesPanel codes={codes} onDone={finish} /> : (
        <form id="two-factor-regenerate" onSubmit={submit} noValidate className="space-y-4">
          {error && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{error}</div>}
          <Field id="regenerate-code" label="Verification code" required error={errors.code?.message}
            hint="Enter the current 6-digit code from your authenticator app, or an unused recovery code.">
            {(a) => <Input {...a} autoFocus autoComplete="one-time-code" placeholder="123456" {...register('code')} />}
          </Field>
        </form>
      )}
    </Modal>
  )
}

function DisableDialog({ open, onOpenChange, onFinished }: { open: boolean; onOpenChange: (open: boolean) => void; onFinished: () => void }) {
  const [error, setError] = useState<string | null>(null)
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } = useForm<DisableValues>({ resolver: zodResolver(disableSchema), defaultValues: { password: '', code: '' } })

  useEffect(() => {
    if (!open) {
      reset({ password: '', code: '' })
      setError(null)
    }
  }, [open, reset])

  const submit = handleSubmit(async (values) => {
    setError(null)
    try {
      await disableTwoFactor(values.password, values.code)
      onOpenChange(false)
      onFinished()
    } catch (e) {
      setError(failureMessage(normalizeError(e)))
    }
  })

  return (
    <Modal
      open={open}
      onOpenChange={onOpenChange}
      title="Turn off two-factor authentication"
      description="Your authenticator app, recovery codes and any sign-in waiting for a code will stop working immediately."
      size="sm"
      footer={<>
        <Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button>
        <Button variant="danger" form="two-factor-disable" type="submit" loading={isSubmitting}>Turn off 2FA</Button>
      </>}
    >
      <form id="two-factor-disable" onSubmit={submit} noValidate className="space-y-4">
        {error && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{error}</div>}
        <Field id="disable-password" label="Password" required error={errors.password?.message}>
          {(a) => <PasswordInput {...a} autoComplete="current-password" {...register('password')} />}
        </Field>
        <Field id="disable-code" label="Verification code" required error={errors.code?.message}
          hint="Enter the current 6-digit code, or an unused recovery code.">
          {(a) => <Input {...a} autoComplete="one-time-code" placeholder="123456" {...register('code')} />}
        </Field>
      </form>
    </Modal>
  )
}

const changePasswordSchema = z.object({
  currentPassword: z.string().min(1, 'Enter your current password'),
  newPassword: z.string().min(8, 'Use at least 8 characters'),
  confirmPassword: z.string().min(1, 'Confirm your new password'),
})
type ChangePasswordValues = z.infer<typeof changePasswordSchema>

function ChangePasswordDialog({
  open,
  onOpenChange,
  onFinished,
}: {
  open: boolean
  onOpenChange: (open: boolean) => void
  onFinished: () => void
}) {
  const [error, setError] = useState<string | null>(null)
  const [loading, setLoading] = useState(false)
  const { register, handleSubmit, reset, formState: { errors, isSubmitting } } =
    useForm<ChangePasswordValues>({ resolver: zodResolver(changePasswordSchema), defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' } })

  useEffect(() => {
    if (!open) {
      reset({ currentPassword: '', newPassword: '', confirmPassword: '' })
      setError(null)
    }
  }, [open, reset])

  const submit = handleSubmit(async (values) => {
    setError(null)
    setLoading(true)
    try {
      if (values.newPassword !== values.confirmPassword) {
        setError('The two passwords are not the same.')
        return
      }
      await api.post('/auth/change-password', {
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
      })
      onOpenChange(false)
      onFinished()
    } catch (e) {
      const err = normalizeError(e)
      setError(err.kind === 'unauthorized' ? 'Your current password is incorrect.' : err instanceof ApiError ? err.message : 'Something went wrong. Try again.')
    } finally {
      setLoading(false)
    }
  })

  return (
    <Modal
      open={open}
      onOpenChange={onOpenChange}
      title="Change password"
      description="Enter your current password and choose a new one. All other sessions will be signed out."
      size="sm"
      footer={<>
        <Button variant="secondary" onClick={() => onOpenChange(false)}>Cancel</Button>
        <Button variant="primary" form="change-password" type="submit" loading={isSubmitting}>Change password</Button>
      </>}
    >
      <form id="change-password" onSubmit={submit} noValidate className="space-y-4">
        {error && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{error}</div>}
        <Field id="change-current-password" label="Current password" required error={errors.currentPassword?.message}>
          {(a) => <PasswordInput {...a} autoComplete="current-password" {...register('currentPassword')} />}
        </Field>
        <Field id="change-new-password" label="New password" required error={errors.newPassword?.message}>
          {(a) => <PasswordInput {...a} autoComplete="new-password" {...register('newPassword')} />}
        </Field>
        <Field id="change-confirm-password" label="Confirm new password" required error={errors.confirmPassword?.message}>
          {(a) => <PasswordInput {...a} autoComplete="new-password" {...register('confirmPassword')} />}
        </Field>
      </form>
    </Modal>
  )
}

function RecaptchaSection() {
  const { has } = usePermissions()
  const canEdit = has('SCHOOL_SETTINGS_UPDATE')
  const settings = useSchoolRecaptcha()
  const update = useUpdateSchoolRecaptcha()
  const queryClient = useQueryClient()
  const toast = useToasts((s) => s.push)

  const toggle = async (enabled: boolean) => {
    try {
      await update.mutateAsync(enabled)
      await queryClient.invalidateQueries({ queryKey: schoolRecaptchaKey })
      toast(enabled ? 'reCAPTCHA is on for this school.' : 'reCAPTCHA is off for this school.', 'ok')
    } catch (e) {
      toast(normalizeError(e).message, 'danger')
    }
  }

  if (settings.isLoading) {
    return <Card className="mt-4 p-5 sm:p-6"><Skeleton className="h-20 w-full" /></Card>
  }
  if (settings.isError) {
    return <Card className="mt-4 p-5 sm:p-6"><ErrorState error={settings.error} onRetry={() => void settings.refetch()} /></Card>
  }

  const platformEnabled = !!settings.data?.platformEnabled
  const schoolEnabled = !!settings.data?.schoolEnabled

  return (
    <Card className="mt-4 p-5 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h2 className="font-semibold text-ink">reCAPTCHA</h2>
          <p className="mt-1 max-w-2xl text-sm text-ink-2">
            {platformEnabled
              ? 'The platform allows reCAPTCHA. You can choose whether this school asks visitors to complete it.'
              : 'The platform administrator has turned reCAPTCHA off. School-level settings are locked until the platform enables it.'}
          </p>
        </div>
        <Switch
          label="reCAPTCHA for this school"
          checked={schoolEnabled}
          disabled={!platformEnabled || !canEdit || update.isPending}
          onCheckedChange={(v) => void toggle(v)}
        />
      </div>
      {!platformEnabled && (
        <p className="mt-3 text-xs text-ink-3">Controlled by the platform administrator.</p>
      )}
      {platformEnabled && !canEdit && (
        <p className="mt-3 text-xs text-ink-3">You can view this setting but cannot change it.</p>
      )}
    </Card>
  )
}

export function SecurityPage() {
  const query = useQuery({ queryKey: twoFactorStatusKey, queryFn: getTwoFactorStatus, retry: false })
  const queryClient = useQueryClient()
  const toast = useToasts((s) => s.push)
  const [setup, setSetup] = useState<TwoFactorSetup | null>(null)
  const [starting, setStarting] = useState(false)
  const [actionError, setActionError] = useState<string | null>(null)
  const [regenerateOpen, setRegenerateOpen] = useState(false)
  const [disableOpen, setDisableOpen] = useState(false)
  const [changePasswordOpen, setChangePasswordOpen] = useState(false)

  const status = query.data
  const refresh = () => queryClient.invalidateQueries({ queryKey: twoFactorStatusKey })
  const unavailable = query.error instanceof ApiError && query.error.status === 503

  const startSetup = async () => {
    setActionError(null)
    setStarting(true)
    try {
      setSetup(await setupTwoFactor())
    } catch (e) {
      const error = normalizeError(e)
      if (error.kind === 'conflict') {
        toast('Two-factor authentication is already on.', 'ok')
        await refresh()
      } else {
        setActionError(failureMessage(error))
      }
    } finally {
      setStarting(false)
    }
  }

  const lowOnCodes = !!status?.enabled && status.recoveryCodesRemaining <= 2

  return (
    <>
      <PageHeader title="Security" description="How you sign in, and how you get back in if you lose your phone." />
      <RecaptchaSection />

      {unavailable ? (
        <Card className="p-6">
          <div className="flex items-start gap-3">
            <div className="rounded-full bg-surface-2 p-2 text-ink-3"><ShieldOff className="h-5 w-5" aria-hidden /></div>
            <div>
              <p className="font-medium text-ink">Two-factor authentication is not available</p>
              <p className="mt-1 text-sm text-ink-2">This school's server has the feature turned off. Nothing is needed from you.</p>
            </div>
          </div>
        </Card>
      ) : query.isError ? (
        <ErrorState error={query.error} onRetry={() => void query.refetch()} />
      ) : query.isPending ? (
        <Card className="space-y-3 p-6">
          <Skeleton className="h-5 w-52" />
          <Skeleton className="h-4 w-full max-w-lg" />
          <Skeleton className="h-9 w-48" />
        </Card>
      ) : status ? (
        <>
          <Card className="p-5 sm:p-6">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div className="flex items-start gap-3">
                <div className={`rounded-full p-2 ${status.enabled ? 'bg-ok-soft text-ok' : 'bg-surface-2 text-ink-3'}`}>
                  <ShieldCheck className="h-5 w-5" aria-hidden />
                </div>
                <div>
                  <h2 className="font-semibold text-ink">Two-factor authentication</h2>
                  <p className="mt-1 max-w-xl text-sm text-ink-2">
                    {status.enabled
                      ? 'Signing in asks for a code from your authenticator app after your password.'
                      : 'Add a second step to signing in. After your password, you enter a 6-digit code from an authenticator app.'}
                  </p>
                </div>
              </div>
              <Badge tone={status.enabled ? 'ok' : 'neutral'}>{status.enabled ? 'On' : 'Off'}</Badge>
            </div>

            {status.enabled ? (
              <>
                <dl className="mt-5 grid gap-3 rounded-xl border border-line bg-surface-2 p-4 text-sm sm:grid-cols-2">
                  <div>
                    <dt className="text-xs font-medium uppercase tracking-wide text-ink-3">Turned on</dt>
                    <dd className="mt-0.5 text-ink">{enabledAtLabel(status.enabledAt)}</dd>
                  </div>
                  <div>
                    <dt className="text-xs font-medium uppercase tracking-wide text-ink-3">Recovery codes</dt>
                    <dd className="mt-0.5 flex flex-wrap items-center gap-2 text-ink">
                      {status.recoveryCodesRemaining} unused
                      {lowOnCodes && <Badge tone="warn">Running low</Badge>}
                    </dd>
                  </div>
                </dl>
                {status.recoveryCodesRemaining === 0 && (
                  <div role="alert" className="mt-3 rounded-lg border border-warn/30 bg-warn-soft px-3 py-2.5 text-sm text-warn">
                    You have no recovery codes left. Create a new set now, before you need one.
                  </div>
                )}
                <div className="mt-4 flex flex-wrap gap-2">
                  <Button variant="secondary" onClick={() => setRegenerateOpen(true)}><KeyRound className="h-4 w-4" aria-hidden />Regenerate recovery codes</Button>
                  <Button variant="danger" onClick={() => setDisableOpen(true)}><ShieldOff className="h-4 w-4" aria-hidden />Turn off</Button>
                </div>
              </>
            ) : (
              <>
                {status.pendingEnrollment && (
                  <div className="mt-4 rounded-lg border border-warn/30 bg-warn-soft px-3 py-2.5 text-sm text-warn">
                    You started setting this up but did not finish. Start again for a fresh key.
                  </div>
                )}
                <div className="mt-4 flex flex-wrap items-center gap-3">
                  <Button onClick={startSetup} loading={starting}><ShieldCheck className="h-4 w-4" aria-hidden />Set up two-factor authentication</Button>
                  <span className="text-xs text-ink-3">Takes about a minute.</span>
                </div>
              </>
            )}
            {actionError && <div role="alert" className="mt-4 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{actionError}</div>}
          </Card>

          <Card className="mt-4 p-5 sm:p-6">
            <div className="flex items-start gap-3">
              <div className="rounded-full bg-brand-soft p-2 text-brand"><Smartphone className="h-5 w-5" aria-hidden /></div>
              <div className="min-w-0">
                <h2 className="font-semibold text-ink">What you need</h2>
                <ul className="mt-2 space-y-1.5 text-sm text-ink-2">
                  <li>An authenticator app such as Google Authenticator, Microsoft Authenticator, 1Password or Authy.</li>
                  <li>Your recovery codes, kept somewhere offline. They are the only way in if you lose the app.</li>
                  <li>A device clock set to the correct time. Codes rotate every 30 seconds.</li>
                </ul>
                <p className="mt-3 flex items-start gap-1.5 text-xs text-ink-3">
                  <Check className="mt-0.5 h-3.5 w-3.5 shrink-0" aria-hidden />
                  Two-factor challenges are single-use and expire after five minutes.
                </p>
              </div>
            </div>
          </Card>

          <Card className="mt-4 p-5 sm:p-6">
            <div className="flex items-start gap-3">
              <div className="rounded-full bg-brand-soft p-2 text-brand"><KeyRound className="h-5 w-5" aria-hidden /></div>
              <div className="min-w-0">
                <h2 className="font-semibold text-ink">Change password</h2>
                <p className="mt-1 text-sm text-ink-2">
                  Replace your current password with a new one. Every other signed-in session will be signed out.
                </p>
                <Button className="mt-3" onClick={() => setChangePasswordOpen(true)}><KeyRound className="h-4 w-4" aria-hidden />Change password</Button>
              </div>
            </div>
          </Card>
        </>
      ) : null}

      <SetupDialog
        data={setup}
        onClose={() => setSetup(null)}
        onFinished={() => {
          setSetup(null)
          toast('Two-factor authentication is on.', 'ok')
          void refresh()
        }}
      />
      <RegenerateDialog
        open={regenerateOpen}
        onOpenChange={setRegenerateOpen}
        onFinished={() => { toast('New recovery codes created.', 'ok'); void refresh() }}
      />
      <DisableDialog
        open={disableOpen}
        onOpenChange={setDisableOpen}
        onFinished={() => { toast('Two-factor authentication is off.', 'ok'); void refresh() }}
      />
      <ChangePasswordDialog
        open={changePasswordOpen}
        onOpenChange={setChangePasswordOpen}
        onFinished={() => { toast('Password changed. Other sessions are signed out.', 'ok'); void refresh() }}
      />
    </>
  )
}
