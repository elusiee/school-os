import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearch } from '@tanstack/react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { ShieldCheck } from 'lucide-react'
import { loginSchema, type LoginValues } from './schemas'
import { useAuth } from '@/stores/auth'
import { ApiError, normalizeError } from '@/lib/api/errors'
import { config } from '@/lib/config'
import { getRecaptchaToken, isCaptchaFailure } from '@/lib/recaptcha'
import { Button } from '@/components/ui/button'
import { Field, Input, PasswordInput } from '@/components/ui/primitives'
import { Splash } from '@/components/layout/splash'
import { SchoolLogo } from '@/features/branding/school-logo'
import { LegalLinks } from '@/features/legal/public-pages'

/** Only follow redirects that stay inside this school. Anything else is ignored. */
export const safeRedirect = (slug: string, redirect?: string) => (redirect && redirect.startsWith(`/${slug}/`) && !redirect.startsWith('//') ? redirect : `/${slug}`)

export function AuthLayout({ title, subtitle, children, slug }: { title: string; subtitle: string; children: React.ReactNode; slug?: string }) {
  const school = slug ? slug.split('-').map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(' ') : 'Your school'
  return (
    <div className="grid min-h-full lg:grid-cols-[1.05fr_1fr]">
      <aside className="relative hidden overflow-hidden bg-[#0b3d3a] p-12 text-white lg:flex lg:flex-col lg:justify-between">
        <div className="absolute -right-24 -top-24 h-96 w-96 rounded-full bg-teal-400/20 blur-3xl" aria-hidden />
        <div className="absolute -bottom-32 -left-20 h-96 w-96 rounded-full bg-emerald-300/10 blur-3xl" aria-hidden />
        <div className="relative flex items-center gap-2.5">
          <div className="flex h-10 w-10 items-center justify-center overflow-hidden rounded-xl bg-white/15">
            <SchoolLogo slug={slug} className="h-full w-full object-contain" fallback={<svg viewBox="0 0 100 100" className="h-5 w-5"><path d="M50 22 78 74H64L50 46 36 74H22z" fill="white" /></svg>} />
          </div>
          <span className="text-lg font-semibold">{config.appName}</span>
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
  const search = useSearch({ strict: false }) as { redirect?: string }
  const navigate = useNavigate()
  const [formError, setFormError] = useState<string | null>(null)
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<LoginValues>({ resolver: zodResolver(loginSchema), defaultValues: { email: '', password: '' } })

  useEffect(() => { if (status === 'idle') void restore() }, [status, restore])
  useEffect(() => {
    if (status === 'authenticated') navigate({ to: safeRedirect(slug, search.redirect) as never, replace: true })
  }, [status, slug, search.redirect, navigate])

  if (status === 'idle' || status === 'restoring' || status === 'authenticated') return <Splash label="One moment" />

  const onSubmit = handleSubmit(async (values) => {
    setFormError(null)
    try {
      // Fresh token for every attempt: a token can be checked only once.
      const token = await getRecaptchaToken('login')
      await login(values.email, values.password, token)
    } catch (e) {
      const err = normalizeError(e)
      if (isCaptchaFailure(err)) { setFormError('We could not confirm you are not a robot. Please try again.'); return }
      setFormError(
        err.kind === 'unauthorized' || err.kind === 'forbidden' || err.kind === 'validation'
          ? 'That email and password do not match. Check them and try again.'
          : err.kind === 'not_found' ? "We couldn't find this school. Check the address you were given."
          : err instanceof ApiError ? err.message : 'Something went wrong. Try again.',
      )
    }
  })

  return (
    <AuthLayout slug={slug} title="Welcome back" subtitle="Sign in to continue to your school workspace.">
      <form onSubmit={onSubmit} noValidate className="space-y-4">
        {formError && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{formError}</div>}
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
        <Link to={'/' as never} className="font-medium text-brand hover:underline">Change school</Link>
      </p>
      <p className="mt-2 text-center text-sm text-ink-2">
        Setting up a new school?{' '}
        <Link to={'/register' as never} className="font-medium text-brand hover:underline">Register it</Link>
      </p>
    </AuthLayout>
  )
}
