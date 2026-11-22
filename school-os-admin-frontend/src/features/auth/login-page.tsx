import { useEffect, useState } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { ShieldCheck, Loader2 } from 'lucide-react'
import { useAdminAuth } from '@/stores/auth'
import { Button } from '@/components/ui/button'
import { Card, Field, Input, PasswordInput } from '@/components/ui/primitives'

const loginSchema = z.object({
  email: z.string().email('Please enter a valid email address.').min(1, 'Email is required.'),
  password: z.string().min(1, 'Password is required.'),
})

type LoginValues = z.infer<typeof loginSchema>

const twoFactorSchema = z.object({
  code: z
    .string()
    .trim()
    .min(1, 'Enter the 6-digit code or recovery code.')
    .max(32, 'Code is too long.'),
})

type TwoFactorValues = z.infer<typeof twoFactorSchema>

const safeRedirect = (url?: string) => {
  if (url && url.startsWith('/') && !url.startsWith('//')) {
    return url
  }
  return '/'
}

function TwoFactorChallengeForm({
  onError,
  onCancel,
  redirectUrl,
}: {
  onError: (err: string | null) => void
  onCancel: () => void
  redirectUrl?: string
}) {
  const challenge = useAdminAuth((s) => s.twoFactor)
  const completeTwoFactorLogin = useAdminAuth((s) => s.completeTwoFactorLogin)
  const navigate = useNavigate()
  const [now, setNow] = useState(() => Date.now())

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<TwoFactorValues>({
    resolver: zodResolver(twoFactorSchema),
    defaultValues: { code: '' },
  })

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [])

  const remainingSec = challenge ? Math.max(0, Math.floor((challenge.expiresAt - now) / 1000)) : 0
  const expired = remainingSec <= 0

  const onSubmit = handleSubmit(async (values) => {
    onError(null)
    try {
      await completeTwoFactorLogin(values.code)
      await navigate({ to: safeRedirect(redirectUrl) as any, replace: true })
    } catch (err: any) {
      onError(err?.message ?? 'Invalid verification code or session expired.')
    }
  })

  return (
    <form onSubmit={onSubmit} noValidate className="space-y-4">
      <div className="flex items-start gap-2.5 rounded-lg border border-line bg-surface-2 p-3 text-xs text-ink-2">
        <ShieldCheck className="h-5 w-5 shrink-0 text-brand mt-0.5" />
        <div>
          <p className="font-semibold text-ink">Two-Factor Authentication Required</p>
          <p className="mt-0.5">
            Enter the 6-digit code from your Google Authenticator app, or an unused emergency recovery code.
          </p>
        </div>
      </div>

      <Field
        id="totp-code"
        label="Authentication Code"
        required
        error={errors.code?.message}
        hint="6-digit TOTP code or XXXXX-XXXXX recovery code"
      >
        {(a) => (
          <Input
            {...a}
            autoFocus
            autoComplete="one-time-code"
            placeholder="123456"
            className="font-mono text-center text-lg tracking-widest"
            {...register('code')}
          />
        )}
      </Field>

      <div className="flex items-center justify-between text-xs text-ink-3">
        <span>
          {expired ? (
            <span className="font-semibold text-danger">Verification session expired</span>
          ) : (
            `Expires in ${Math.floor(remainingSec / 60)}:${(remainingSec % 60).toString().padStart(2, '0')}`
          )}
        </span>
        <button
          type="button"
          onClick={() => {
            onError(null)
            onCancel()
          }}
          className="font-medium text-brand hover:underline"
        >
          Sign in again
        </button>
      </div>

      <Button type="submit" variant="primary" className="w-full" disabled={isSubmitting || expired} loading={isSubmitting}>
        Verify & Access Console
      </Button>
    </form>
  )
}

export function LoginPage({ redirectUrl }: { redirectUrl?: string }) {
  const status = useAdminAuth((s) => s.status)
  const login = useAdminAuth((s) => s.login)
  const restore = useAdminAuth((s) => s.restore)
  const twoFactor = useAdminAuth((s) => s.twoFactor)
  const cancelTwoFactor = useAdminAuth((s) => s.cancelTwoFactor)
  const navigate = useNavigate()
  const [serverError, setServerError] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  })

  // Attempt restore on mount if idle
  useEffect(() => {
    if (status === 'idle') {
      void restore()
    }
  }, [status, restore])

  // Clear challenge on unmount
  useEffect(() => () => { useAdminAuth.getState().cancelTwoFactor() }, [])

  // If already authenticated, redirect immediately
  useEffect(() => {
    if (status === 'authenticated') {
      void navigate({ to: safeRedirect(redirectUrl) as any, replace: true })
    }
  }, [status, redirectUrl, navigate])

  const onSubmit = handleSubmit(async (values) => {
    setServerError(null)
    try {
      await login(values.email, values.password)
      if (useAdminAuth.getState().status === 'authenticated') {
        await navigate({ to: safeRedirect(redirectUrl) as any, replace: true })
      }
    } catch (err: any) {
      setServerError(err?.message ?? 'Failed to authenticate platform administrator.')
    }
  })

  if (status === 'restoring') {
    return (
      <div className="flex min-h-screen items-center justify-center bg-bg p-4 sm:p-6 text-ink">
        <div className="flex flex-col items-center">
          <Loader2 className="h-8 w-8 animate-spin text-brand" />
          <p className="mt-3 text-sm text-ink-3">Verifying administrator session…</p>
        </div>
      </div>
    )
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-bg p-4 sm:p-6">
      <Card className="w-full max-w-md p-6 sm:p-8 shadow-sm">
        <div className="mb-6 flex flex-col items-center text-center">
          <div className="inline-flex">
            <img src="/brand/school-os-logo-primary.svg" alt="School OS" width={400} height={280} className="h-14 w-auto dark:hidden" />
            <img src="/brand/school-os-logo-on-dark.svg" alt="School OS" width={400} height={280} className="hidden h-14 w-auto dark:block" />
          </div>
          <span className="mt-2 rounded bg-brand-soft px-2 py-0.5 text-[10px] font-bold uppercase tracking-wider text-brand">Admin</span>
          {twoFactor ? (
            <h1 className="mt-3 text-xl font-semibold text-ink">Two-Step Verification</h1>
          ) : (
            <h1 className="sr-only">School OS Admin</h1>
          )}
          <p className="mt-1 text-sm text-ink-2">
            {twoFactor
              ? 'Enter your authentication code to verify your administrator identity.'
              : 'Sign in to manage the multi-tenant school platform.'}
          </p>
        </div>

        {serverError && (
          <div className="mb-4 rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
            {serverError}
          </div>
        )}

        {twoFactor ? (
          <TwoFactorChallengeForm
            onError={setServerError}
            onCancel={cancelTwoFactor}
            redirectUrl={redirectUrl}
          />
        ) : (
          <form onSubmit={onSubmit} noValidate className="space-y-4">
            <Field id="email" label="Admin Email" required error={errors.email?.message}>
              {(a) => (
                <Input
                  {...a}
                  type="email"
                  autoComplete="email"
                  placeholder="admin@platform.com"
                  disabled={isSubmitting}
                  autoFocus
                  {...register('email')}
                />
              )}
            </Field>

            <Field id="password" label="Password" required error={errors.password?.message}>
              {(a) => (
                <PasswordInput
                  {...a}
                  autoComplete="current-password"
                  placeholder="••••••••••••"
                  disabled={isSubmitting}
                  {...register('password')}
                />
              )}
            </Field>

            <div className="flex items-center justify-end">
              <Link to="/forgot-password" className="text-xs font-medium text-brand hover:underline">
                Forgot password?
              </Link>
            </div>

            <Button
              type="submit"
              variant="primary"
              className="w-full"
              loading={isSubmitting}
            >
              Sign In to Platform Console
            </Button>
          </form>
        )}
      </Card>
    </div>
  )
}
