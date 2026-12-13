import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearch } from '@tanstack/react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { ShieldCheck } from 'lucide-react'
import { loginSchema, twoFactorCodeSchema, type LoginValues, type TwoFactorCodeValues } from './schemas'
import { useAuth } from '@/stores/auth'
import { api } from '@/lib/api/client'
import { ApiError, normalizeError } from '@/lib/api/errors'
import { getRecaptchaToken, isCaptchaFailure } from '@/lib/recaptcha'
import { Button } from '@/components/ui/button'
import { Field, Input, PasswordInput } from '@/components/ui/primitives'
import { Splash } from '@/components/layout/splash'
import { LegalLinks } from '@/features/legal/public-pages'

/** Only follow redirects that stay inside this school. Anything else is ignored. */
export const safeRedirect = (slug: string, redirect?: string) => {
  if (!redirect) return `/${slug}`
  if (!redirect.startsWith(`/${slug}/`)) return `/${slug}`
  if (redirect.startsWith('//')) return `/${slug}`
  // Reject protocol-relative or odd double-slash after slug, e.g. /slug//evil
  const rest = redirect.slice(`/${slug}/`.length)
  if (rest.startsWith('/')) return `/${slug}`
  return redirect
}

const countdown = (ms: number) => {
  const total = Math.max(0, Math.ceil(ms / 1000))
  return `${Math.floor(total / 60)}:${(total % 60).toString().padStart(2, '0')}`
}

/** Second login step: a TOTP code or a recovery code for the challenge issued by the password step. */
export function TwoFactorForm({ error, onError, onCancel }: {
  error: string | null
  onError: (message: string | null) => void
  onCancel: () => void
}) {
  const challenge = useAuth((s) => s.twoFactor)
  const complete = useAuth((s) => s.completeTwoFactorLogin)
  const [now, setNow] = useState(() => Date.now())
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<TwoFactorCodeValues>({ resolver: zodResolver(twoFactorCodeSchema), defaultValues: { code: '' } })

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000)
    return () => clearInterval(timer)
  }, [])

  const remaining = challenge ? challenge.expiresAt - now : 0
  const expired = remaining <= 0

  const onSubmit = handleSubmit(async (values) => {
    onError(null)
    try {
      await complete(values.code)
    } catch (e) {
      const err = normalizeError(e)
      if (err.kind === 'unauthorized') onError('That code did not work, or this sign-in has expired. Please sign in again.')
      else if (err.kind === 'rate_limited') onError(err.retryAfter ? `Too many attempts. Wait ${err.retryAfter} seconds and sign in again.` : 'Too many attempts. Wait a moment and sign in again.')
      else onError(err instanceof ApiError ? err.message : 'Something went wrong. Try again.')
    }
  })

  return (
    <form onSubmit={onSubmit} noValidate className="space-y-4">
      {error && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{error}</div>}
      <div className="flex items-start gap-2.5 rounded-lg border border-line bg-surface-2 px-3 py-2.5 text-sm text-ink-2">
        <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-brand" aria-hidden />
        <span>Two-factor authentication is on for this account. Open your authenticator app for the current code.</span>
      </div>
      <Field id="code" label="Verification code" required error={errors.code?.message}
        hint="Enter the 6-digit code, or one of your recovery codes.">
        {(a) => <Input {...a} autoFocus autoComplete="one-time-code" placeholder="123456" {...register('code')} />}
      </Field>
      <div className="flex items-center justify-between gap-3 text-xs text-ink-3">
        <span aria-live="polite">{expired ? 'This verification session has expired.' : `Time remaining ${countdown(remaining)}`}</span>
        <button type="button" onClick={() => { onError(null); onCancel() }} className="font-medium text-brand hover:underline">Sign in again</button>
      </div>
      <Button type="submit" className="w-full" loading={isSubmitting} disabled={expired}>Verify and sign in</Button>
      {expired && (
        <Button type="button" variant="secondary" className="w-full" onClick={() => { onCancel(); onError('That verification session expired. Sign in again.') }}>
          Start over
        </Button>
      )}
    </form>
  )
}

export function AuthLayout({ title, subtitle, children, slug }: { title: string; subtitle: string; children: React.ReactNode; slug?: string }) {
  const school = slug ? slug.split('-').map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(' ') : 'Your school'
  return (
    <div className="grid min-h-full lg:grid-cols-[1.05fr_1fr]">
      <aside className="relative hidden overflow-hidden bg-[#0b3d3a] p-12 text-white lg:flex lg:flex-col lg:justify-between">
        <div className="absolute -right-24 -top-24 h-96 w-96 rounded-full bg-teal-400/20 blur-3xl" aria-hidden />
        <div className="absolute -bottom-32 -left-20 h-96 w-96 rounded-full bg-emerald-300/10 blur-3xl" aria-hidden />
        <div className="relative flex flex-col items-start gap-2">
          <Link to="/" className="inline-flex items-center gap-2" aria-label="Go to School OS homepage">
            <img src="/brand/school-os-logo-on-dark.svg" alt="School OS" width={400} height={280} className="h-16 w-auto" />
          </Link>
          <span className="text-xs font-medium uppercase tracking-[0.18em] text-teal-100/80">One Platform, Every School</span>
        </div>
        <div className="relative max-w-md">
          <p className="text-sm font-medium uppercase tracking-widest text-teal-200">{school}</p>
          <h2 className="mt-3 text-4xl font-semibold leading-tight tracking-tight">Everything your school runs on, in one calm place.</h2>
          <p className="mt-4 text-teal-50/80">Students, classes, attendance, results and fees, shown only to the people who should see them.</p>
        </div>
        <p className="relative flex items-center gap-2 text-sm text-teal-100/80"><ShieldCheck className="h-4 w-4" aria-hidden /> Access follows each person's permissions and branch.</p>
      </aside>
      <main className="flex items-center justify-center p-6 sm:p-10">
        <div className="w-full max-w-sm">
          <div className="mb-6 lg:hidden">
            <Link to="/" className="inline-block" aria-label="Go to School OS homepage">
              <img src="/brand/school-os-logo-primary.svg" alt="School OS" width={400} height={280} className="h-12 w-auto dark:hidden" />
              <img src="/brand/school-os-logo-on-dark.svg" alt="School OS" width={400} height={280} className="hidden h-12 w-auto dark:block" />
            </Link>
          </div>
          <h1 className="text-2xl font-semibold tracking-tight text-ink">{title}</h1>
          <p className="mt-1.5 text-sm text-ink-2">{subtitle}</p>
          <div className="mt-8">{children}</div>
          <LegalLinks slug={slug} className="mt-10" />
        </div>
      </main>
    </div>
  )
}

export function LoginPage({ slug }: { slug: string }) {
  const status = useAuth((s) => s.status)
  const login = useAuth((s) => s.login)
  const restore = useAuth((s) => s.restore)
  const twoFactor = useAuth((s) => s.twoFactor)
  const cancelTwoFactor = useAuth((s) => s.cancelTwoFactor)
  const search = useSearch({ strict: false }) as { redirect?: string; verified?: string; verify?: string }
  const navigate = useNavigate()
  const [formError, setFormError] = useState<string | null>(null)
  const [needsVerification, setNeedsVerification] = useState(false)
  const [resendMessage, setResendMessage] = useState<string | null>(null)
  const [resending, setResending] = useState(false)
  const { register, handleSubmit, getValues, formState: { errors, isSubmitting } } = useForm<LoginValues>({ resolver: zodResolver(loginSchema), defaultValues: { email: '', password: '' } })

  useEffect(() => { if (status === 'idle') void restore() }, [status, restore])
  // The challenge lives in memory only. Leaving the sign-in screen throws it away.
  useEffect(() => () => { useAuth.getState().cancelTwoFactor() }, [])
  useEffect(() => {
    if (status === 'authenticated') navigate({ to: safeRedirect(slug, search.redirect) as never, replace: true })
  }, [status, slug, search.redirect, navigate])

  if (status === 'idle' || status === 'restoring' || status === 'authenticated') return <Splash label="One moment" />

  if (twoFactor) {
    return (
      <AuthLayout slug={slug} title="Two-step verification" subtitle="Confirm it's you to finish signing in.">
        <TwoFactorForm error={formError} onError={setFormError} onCancel={cancelTwoFactor} />
      </AuthLayout>
    )
  }

  const onSubmit = handleSubmit(async (values) => {
    setFormError(null)
    setNeedsVerification(false)
    setResendMessage(null)
    try {
      // Fresh token for every attempt: a token can be checked only once.
      const token = await getRecaptchaToken('login')
      await login(values.email, values.password, token)
    } catch (e) {
      const err = normalizeError(e)
      if (isCaptchaFailure(err)) { setFormError('We could not confirm you are not a robot. Please try again.'); return }
      if (err.code === 'EMAIL_NOT_VERIFIED') {
        setNeedsVerification(true)
        return
      }
      setFormError(
        err.kind === 'unauthorized' || err.kind === 'forbidden' || err.kind === 'validation'
          ? 'That email and password do not match. Check them and try again.'
          : err.kind === 'not_found' ? "We couldn't find this school. Check the address you were given."
          : err instanceof ApiError ? err.message : 'Something went wrong. Try again.',
      )
    }
  })

  const onResend = async () => {
    setResending(true)
    setResendMessage(null)
    try {
      await api.post('/auth/resend-verification', {
        email: getValues('email'),
        password: getValues('password'),
      })
      setResendMessage('A new verification link is on its way. Check your inbox.')
    } catch (e) {
      const err = normalizeError(e)
      setResendMessage(err.kind === 'rate_limited' ? err.message : 'We could not send a new link. Try again in a moment.')
    } finally {
      setResending(false)
    }
  }

  const confirmationBanner = search.verified === '1'
    ? <div role="status" className="mb-4 rounded-lg border border-ok/30 bg-ok-soft px-3 py-2.5 text-sm text-ok">Your school email is confirmed. You can sign in now.</div>
    : search.verify === 'expired'
      ? <div role="alert" className="mb-4 rounded-lg border border-warn/30 bg-warn-soft px-3 py-2.5 text-sm text-warn">That confirmation link is invalid or has expired. Check the email for a newer link or contact your school administrator.</div>
      : null

  return (
    <AuthLayout slug={slug} title="Welcome back" subtitle="Sign in to continue to your school workspace.">
      {confirmationBanner}
      <form onSubmit={onSubmit} noValidate className="space-y-4">
        {formError && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{formError}</div>}
        {needsVerification && (
          <div role="alert" className="space-y-2 rounded-lg border border-warn/30 bg-warn-soft px-3 py-2.5 text-sm text-warn">
            <p className="font-medium">Please confirm your school email before signing in.</p>
            <p>Check your inbox for the verification link, or send a fresh one.</p>
            <Button type="button" size="sm" variant="secondary" loading={resending} onClick={onResend}>Resend verification email</Button>
            {resendMessage && <p>{resendMessage}</p>}
          </div>
        )}
        <Field id="email" label="Email" required error={errors.email?.message}>
          {(a) => <Input {...a} type="email" autoComplete="username" autoFocus inputMode="email" placeholder="you@school.edu" {...register('email')} />}
        </Field>
        <Field id="password" label="Password" required error={errors.password?.message}>
          {(a) => <PasswordInput {...a} autoComplete="current-password" {...register('password')} />}
        </Field>
        <div className="-mt-2 text-right"><Link to={`/${slug}/forgot-password` as never} className="text-sm font-medium text-brand hover:underline">Forgot password?</Link></div>
        <Button type="submit" className="w-full" loading={isSubmitting}>Sign in</Button>
      </form>
      <p className="mt-6 text-center text-sm text-ink-2">
        Not your school?{' '}
        <Link to={'/school-finder' as never} className="font-medium text-brand hover:underline">Change school</Link>
      </p>
      <p className="mt-2 text-center text-sm text-ink-2">
        Setting up a new school?{' '}
        <Link to={'/register' as never} className="font-medium text-brand hover:underline">Register it</Link>
      </p>
    </AuthLayout>
  )
}
