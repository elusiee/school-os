import { useEffect, useState } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { ArrowLeft, Building2, Mail, ShieldCheck } from 'lucide-react'
import { AuthLayout, TwoFactorForm, safeRedirect } from './login-page'
import { startSchoolDiscovery, verifySchoolDiscoveryCode, listDiscoveredSchools, selectDiscoveredSchool, type DiscoveredSchool } from './discovery-api'
import { rememberSchool, readRememberedDiscovery, saveRememberedDiscovery, clearRememberedDiscovery, type RememberedDiscoveredSchool } from './school-address'
import { useAuth } from '@/stores/auth'
import { scope } from '@/lib/tenant/scope'
import { api } from '@/lib/api/client'
import { config } from '@/lib/config'
import { ApiError, normalizeError } from '@/lib/api/errors'
import { getRecaptchaToken, isCaptchaFailure } from '@/lib/recaptcha'
import { Button } from '@/components/ui/button'
import { Field, Input, PasswordInput } from '@/components/ui/primitives'
import { Splash } from '@/components/layout/splash'

const emailSchema = z.object({ email: z.string().trim().min(1, 'Enter your email address').email('Enter a valid email address') })
const codeSchema = z.object({ code: z.string().trim().regex(/^\d{6}$/, 'Enter the 6-digit code') })
const passwordSchema = z.object({ password: z.string().min(1, 'Enter your password') })

type Stage = 'email' | 'code' | 'select' | 'password'

function logoSrc(slug: string, logoUrl: string) {
  // The backend returns a school-scoped path; resolve against the API host.
  if (!logoUrl) return null
  if (/^https?:\/\//i.test(logoUrl)) return logoUrl
  const base = config.apiBaseUrl.replace(/\/$/, '')
  const path = logoUrl.startsWith('/') ? logoUrl : `/${logoUrl}`
  return base ? `${base}${path}` : `/${encodeURIComponent(slug)}/api/v1/auth/branding/logo`
}

function SchoolLogo({ slug, name, logoUrl }: { slug: string; name: string; logoUrl: string }) {
  const [broken, setBroken] = useState(false)
  const src = logoSrc(slug, logoUrl)
  if (!src || broken) {
    return (
      <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-line bg-surface-2 text-sm font-semibold text-ink-2" aria-hidden>
        {name.trim().charAt(0).toUpperCase() || <Building2 className="h-4 w-4" />}
      </span>
    )
  }
  return <img src={src} alt="" className="h-10 w-10 shrink-0 rounded-lg border border-line bg-white object-contain p-1" onError={() => setBroken(true)} />
}

export function DiscoveryLoginPage() {
  const navigate = useNavigate()
  const status = useAuth((s) => s.status)
  const login = useAuth((s) => s.login)
  const twoFactor = useAuth((s) => s.twoFactor)
  const cancelTwoFactor = useAuth((s) => s.cancelTwoFactor)
  const switchTenant = useAuth((s) => s.switchTenant)

  // Sensitive discovery state is memory-only.
  const [stage, setStage] = useState<Stage>('email')
  const [email, setEmail] = useState('')
  const [discoveryToken, setDiscoveryToken] = useState<string | null>(null)
  const [schools, setSchools] = useState<DiscoveredSchool[]>([])
  const [selected, setSelected] = useState<DiscoveredSchool | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const [info, setInfo] = useState<string | null>(null)
  const [needsVerification, setNeedsVerification] = useState(false)
  const [resendMessage, setResendMessage] = useState<string | null>(null)
  const [resending, setResending] = useState(false)
  const [selectingId, setSelectingId] = useState<string | null>(null)

  const emailForm = useForm<z.infer<typeof emailSchema>>({ resolver: zodResolver(emailSchema), defaultValues: { email: '' } })
  const codeForm = useForm<z.infer<typeof codeSchema>>({ resolver: zodResolver(codeSchema), defaultValues: { code: '' } })
  const passwordForm = useForm<z.infer<typeof passwordSchema>>({ resolver: zodResolver(passwordSchema), defaultValues: { password: '' } })

  useEffect(() => () => { useAuth.getState().cancelTwoFactor() }, [])

  useEffect(() => {
    if (status === 'authenticated' && selected) {
      rememberSchool(selected.schoolSlug)
      navigate({ to: safeRedirect(selected.schoolSlug) as never, replace: true })
    }
  }, [status, selected, navigate])

  const resetDiscovery = (message?: string) => {
    setStage('email')
    setDiscoveryToken(null)
    setSchools([])
    setSelected(null)
    setSelectingId(null)
    setNeedsVerification(false)
    setResendMessage(null)
    setInfo(null)
    setFormError(message ?? null)
    passwordForm.reset({ password: '' })
    codeForm.reset({ code: '' })
    cancelTwoFactor()
  }

  const beginPasswordFor = async (school: DiscoveredSchool, normalizedEmail: string, options?: { skipSelect?: boolean }) => {
    setSelectingId(school.schoolId)
    setFormError(null)
    try {
      if (!options?.skipSelect) {
        const res = await selectDiscoveredSchool(normalizedEmail, school.schoolId, school.selectionToken)
        // Bind auth to the selected school only after server-side selection validation.
        scope.setSlug(res.schoolSlug)
        switchTenant(res.schoolSlug)
        setSelected({ ...school, schoolSlug: res.schoolSlug, schoolName: res.schoolName || school.schoolName })
        setDiscoveryToken(null)
        setStage('password')
      } else {
        // Remembered-device convenience: no discovery token/select call. Auth still validates password.
        scope.setSlug(school.schoolSlug)
        switchTenant(school.schoolSlug)
        setSelected(school)
        setDiscoveryToken(null)
        setStage('password')
      }
    } catch (e) {
      const err = normalizeError(e)
      if (err.kind === 'unauthorized' || err.kind === 'forbidden') {
        resetDiscovery('Your sign-in verification expired. Start again to continue.')
      } else {
        setFormError(err instanceof ApiError ? err.message : 'Something went wrong. Try again.')
      }
    } finally {
      setSelectingId(null)
    }
  }

  const useRememberedSchools = (normalizedEmail: string, remembered: RememberedDiscoveredSchool[]) => {
    const found: DiscoveredSchool[] = remembered.map((s) => ({
      schoolId: s.schoolId || s.schoolSlug,
      schoolSlug: s.schoolSlug,
      schoolName: s.schoolName,
      logoUrl: s.logoUrl || '',
      selectionToken: '',
    }))
    setEmail(normalizedEmail)
    setSchools(found)
    setDiscoveryToken(null)
    setInfo('We found your schools on this device.')
    if (found.length === 1) {
      void beginPasswordFor(found[0], normalizedEmail, { skipSelect: true })
      return
    }
    setStage('select')
  }

  const onStart = emailForm.handleSubmit(async (values) => {
    setFormError(null)
    setInfo(null)
    const normalizedEmail = values.email.trim()
    const remembered = readRememberedDiscovery(normalizedEmail)
    if (remembered && remembered.schools.length > 0) {
      useRememberedSchools(normalizedEmail, remembered.schools)
      return
    }
    try {
      const token = await getRecaptchaToken('school-discovery')
      const res = await startSchoolDiscovery(normalizedEmail, token)
      setEmail(normalizedEmail)
      setInfo(res.message)
      setStage('code')
    } catch (e) {
      const err = normalizeError(e)
      if (isCaptchaFailure(err)) { setFormError('We could not confirm you are not a robot. Please try again.'); return }
      if (err.kind === 'rate_limited') { setFormError(err.message); return }
      setFormError(err instanceof ApiError ? err.message : 'Something went wrong. Try again.')
    }
  })

  const onVerify = codeForm.handleSubmit(async (values) => {
    setFormError(null)
    let verifiedToken: string | null = null
    try {
      const res = await verifySchoolDiscoveryCode(email, values.code)
      // Keep the discovery token in memory only.
      verifiedToken = res.discoveryToken
      setDiscoveryToken(res.discoveryToken)
    } catch (e) {
      const err = normalizeError(e)
      if (err.kind === 'unauthorized' || err.kind === 'forbidden') {
        setFormError('That code did not work, or it has expired. Check the code or request a new one.')
        return
      }
      if (err.kind === 'rate_limited') { setFormError(err.message); return }
      setFormError(err instanceof ApiError ? err.message : 'Something went wrong. Try again.')
      return
    }

    try {
      const listed = await listDiscoveredSchools(email, verifiedToken)
      const found = listed.schools ?? []
      // The discovery token is single-use server-side and no longer needed.
      setDiscoveryToken(null)
      setSchools(found)
      // Remember verified discovery on this browser/device so code is not needed next time.
      if (found.length > 0) {
        saveRememberedDiscovery(email, found.map((s) => ({ schoolId: s.schoolId, schoolSlug: s.schoolSlug, schoolName: s.schoolName, logoUrl: s.logoUrl })))
      }
      if (found.length === 0) {
        setSelected(null)
        setStage('select')
        return
      }
      if (found.length === 1) {
        await beginPasswordFor(found[0], email)
        return
      }
      setStage('select')
    } catch (e) {
      const err = normalizeError(e)
      // The discovery token is single-use and may already be consumed.
      if (err.kind === 'unauthorized' || err.kind === 'forbidden') {
        resetDiscovery('Your sign-in verification expired. Start again to continue.')
        return
      }
      resetDiscovery("We couldn't load your schools. Please start again.")
    }
  })

  const onSelectSchool = async (school: DiscoveredSchool) => {
    const remembered = readRememberedDiscovery(email)
    const skipSelect = !school.selectionToken && !!remembered
    await beginPasswordFor(school, email, { skipSelect })
  }

  const onPassword = passwordForm.handleSubmit(async (values) => {
    if (!selected) { resetDiscovery('Choose your school to continue.'); return }
    setFormError(null)
    setNeedsVerification(false)
    setResendMessage(null)
    try {
      const token = await getRecaptchaToken('login')
      // Re-assert the selected school synchronously right before auth so the request
      // cannot target a stale tenant even under rapid UI interactions.
      scope.setSlug(selected.schoolSlug)
      if (useAuth.getState().tenantSlug !== selected.schoolSlug) switchTenant(selected.schoolSlug)
      await login(email, values.password, token)
    } catch (e) {
      const err = normalizeError(e)
      if (isCaptchaFailure(err)) { setFormError('We could not confirm you are not a robot. Please try again.'); return }
      if (err.code === 'EMAIL_NOT_VERIFIED') { setNeedsVerification(true); return }
      if (err.kind === 'not_found') {
        clearRememberedDiscovery()
        setFormError("We couldn't find this school anymore. Please start over to find your school again.")
        return
      }
      setFormError(
        err.kind === 'unauthorized' || err.kind === 'forbidden' || err.kind === 'validation'
          ? 'That email and password do not match. Check them and try again.'
          : err instanceof ApiError ? err.message : 'Something went wrong. Try again.',
      )
    }
  })

  const onResendVerification = async () => {
    if (!selected) return
    setResending(true)
    setResendMessage(null)
    try {
      await api.post('/auth/resend-verification', {
        email,
        password: passwordForm.getValues('password'),
      })
      setResendMessage('A new verification link is on its way. Check your inbox.')
    } catch (e) {
      const err = normalizeError(e)
      setResendMessage(err.kind === 'rate_limited' ? err.message : 'We could not send a new link. Try again in a moment.')
    } finally {
      setResending(false)
    }
  }

  if (status === 'restoring') return <Splash label="One moment" />

  if (stage === 'password' && twoFactor && selected) {
    return (
      <AuthLayout title="Two-step verification" subtitle={`Confirm it's you to finish signing in to ${selected.schoolName}.`}>
        <TwoFactorForm
          error={formError}
          onError={setFormError}
          onCancel={() => { cancelTwoFactor(); setFormError(null) }}
        />
      </AuthLayout>
    )
  }

  return (
    <AuthLayout
      title={stage === 'password' && selected ? `Sign in to ${selected.schoolName}` : 'Sign in'}
      subtitle={
        stage === 'email' ? 'Enter your email and we’ll help you find your school.'
          : stage === 'code' ? 'Enter the 6-digit code we sent to your email.'
          : stage === 'select' ? 'Choose the school you want to sign in to.'
          : 'Enter your password for this school.'
      }
    >
      {formError && <div role="alert" className="mb-4 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{formError}</div>}

      {stage === 'email' && (
        <form onSubmit={onStart} noValidate className="space-y-4">
          <Field id="discovery-email" label="Email" required error={emailForm.formState.errors.email?.message}>
            {(a) => <Input {...a} type="email" autoComplete="username" autoFocus inputMode="email" placeholder="you@school.edu" {...emailForm.register('email')} />}
          </Field>
          <Button type="submit" className="w-full" loading={emailForm.formState.isSubmitting}>Continue</Button>
        </form>
      )}

      {stage === 'code' && (
        <form onSubmit={onVerify} noValidate className="space-y-4">
          {info && <div className="flex items-start gap-2.5 rounded-lg border border-line bg-surface-2 px-3 py-2.5 text-sm text-ink-2"><Mail className="mt-0.5 h-4 w-4 shrink-0 text-brand" aria-hidden /><span>{info}</span></div>}
          <Field id="discovery-code" label="Verification code" required error={codeForm.formState.errors.code?.message} hint="Enter the 6-digit code from your email.">
            {(a) => <Input {...a} autoFocus autoComplete="one-time-code" inputMode="numeric" placeholder="123456" {...codeForm.register('code')} />}
          </Field>
          <Button type="submit" className="w-full" loading={codeForm.formState.isSubmitting}>Verify email</Button>
          <button type="button" onClick={() => resetDiscovery()} className="flex w-full items-center justify-center gap-2 text-sm font-medium text-brand hover:underline">
            <ArrowLeft className="h-4 w-4" aria-hidden />Use a different email
          </button>
        </form>
      )}

      {stage === 'select' && (
        <div className="space-y-4">
          {info && <div className="rounded-lg border border-line bg-surface-2 px-3 py-2.5 text-sm text-ink-2">{info}</div>}
          {schools.length === 0 ? (
            <div className="rounded-lg border border-line bg-surface-2 px-3 py-3 text-sm text-ink-2">
              No active school accounts were found for this email address.
            </div>
          ) : (
            <ul className="space-y-2" aria-label="Schools">
              {schools.map((school) => (
                <li key={school.schoolId || school.schoolSlug}>
                  <button
                    type="button"
                    disabled={!!selectingId}
                    onClick={() => void onSelectSchool(school)}
                    className="flex w-full items-center gap-3 rounded-lg border border-line px-3 py-3 text-left hover:bg-surface-2 disabled:opacity-60"
                  >
                    <SchoolLogo slug={school.schoolSlug} name={school.schoolName} logoUrl={school.logoUrl} />
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-sm font-medium text-ink">{school.schoolName}</span>
                      <span className="block truncate text-xs text-ink-3">{school.schoolSlug}</span>
                    </span>
                    <span className="text-xs font-medium text-brand">{selectingId === school.schoolId ? 'Opening...' : 'Continue'}</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
          {readRememberedDiscovery(email) && (
            <button type="button" onClick={() => { clearRememberedDiscovery(); resetDiscovery(); }} className="flex w-full items-center justify-center gap-2 text-sm font-medium text-brand hover:underline">
              Not your schools? Verify with a code instead
            </button>
          )}
          <button type="button" onClick={() => resetDiscovery()} className="flex w-full items-center justify-center gap-2 text-sm font-medium text-brand hover:underline">
            <ArrowLeft className="h-4 w-4" aria-hidden />Use a different email
          </button>
        </div>
      )}

      {stage === 'password' && selected && (
        <form onSubmit={onPassword} noValidate className="space-y-4">
          <div className="flex items-center gap-3 rounded-lg border border-line bg-surface-2 px-3 py-3">
            <SchoolLogo slug={selected.schoolSlug} name={selected.schoolName} logoUrl={selected.logoUrl} />
            <div className="min-w-0">
              <p className="truncate text-sm font-medium text-ink">{selected.schoolName}</p>
              <p className="truncate text-xs text-ink-3">{email}</p>
            </div>
          </div>
          {needsVerification && (
            <div role="alert" className="space-y-2 rounded-lg border border-warn/30 bg-warn-soft px-3 py-2.5 text-sm text-warn">
              <p className="font-medium">Please confirm your school email before signing in.</p>
              <p>Check your inbox for the verification link, or send a fresh one.</p>
              <Button type="button" size="sm" variant="secondary" loading={resending} onClick={() => void onResendVerification()}>Resend verification email</Button>
              {resendMessage && <p>{resendMessage}</p>}
            </div>
          )}
          <Field id="discovery-password" label="Password" required error={passwordForm.formState.errors.password?.message}>
            {(a) => <PasswordInput {...a} autoComplete="current-password" autoFocus {...passwordForm.register('password')} />}
          </Field>
          <div className="-mt-2 text-right"><Link to={`/${selected.schoolSlug}/forgot-password` as never} className="text-sm font-medium text-brand hover:underline">Forgot password?</Link></div>
          <Button type="submit" className="w-full" loading={passwordForm.formState.isSubmitting}>Sign in</Button>
          <button type="button" onClick={() => resetDiscovery()} className="flex w-full items-center justify-center gap-2 text-sm font-medium text-brand hover:underline">
            <ArrowLeft className="h-4 w-4" aria-hidden />Use a different email
          </button>
        </form>
      )}

      <p className="mt-6 text-center text-sm text-ink-2">
        Know your school address?{' '}
        <Link to={'/school-finder' as never} className="font-medium text-brand hover:underline">Find your school</Link>
      </p>
      <p className="mt-2 text-center text-sm text-ink-2">
        Setting up a new school?{' '}
        <Link to={'/register' as never} className="font-medium text-brand hover:underline">Register it</Link>
      </p>
      {stage !== 'email' && (
        <p className="mt-4 flex items-center justify-center gap-2 text-xs text-ink-3">
          <ShieldCheck className="h-3.5 w-3.5" aria-hidden />Email is used only to find your school accounts.
        </p>
      )}
    </AuthLayout>
  )
}
