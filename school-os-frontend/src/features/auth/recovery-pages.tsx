import { useState } from 'react'
import { Link, useSearch } from '@tanstack/react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { CheckCircle2 } from 'lucide-react'
import { AuthLayout } from './login-page'
import { ApiError, normalizeError } from '@/lib/api/errors'
import { getRecaptchaToken, isCaptchaFailure, tokenOrPlaceholder } from '@/lib/recaptcha'
import { forgotPassword, resetPasswordAuth } from '@/lib/api/generated/endpoints/auth-controller/auth-controller'
import { Button } from '@/components/ui/button'
import { Field, Input, PasswordInput } from '@/components/ui/primitives'

const forgotSchema = z.object({ email: z.string().trim().min(1, 'Enter your email').email('Enter a valid email address') })
const resetSchema = z.object({ newPassword: z.string().min(8, 'Use at least 8 characters'), confirm: z.string() }).refine((v) => v.newPassword === v.confirm, { path: ['confirm'], message: 'The two passwords are not the same' })

export function ForgotPasswordPage({ slug }: { slug: string }) {
  const [sent, setSent] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<z.infer<typeof forgotSchema>>({ resolver: zodResolver(forgotSchema) })
  const onSubmit = handleSubmit(async (v) => {
    setFormError(null)
    try {
      const token = await getRecaptchaToken('forgot_password')
      await forgotPassword({ email: v.email, recaptchaToken: tokenOrPlaceholder(token) })
      setSent(true)
    } catch (e) {
      const err = normalizeError(e)
      setFormError(isCaptchaFailure(err) ? 'We could not confirm you are not a robot. Please try again.' : err instanceof ApiError ? err.message : 'Something went wrong. Try again.')
    }
  })
  return (
    <AuthLayout slug={slug} title="Reset your password" subtitle="Enter your email and we will send you a link to choose a new one.">
      {sent ? (
        <div className="rounded-xl border border-ok/30 bg-ok-soft p-4 text-sm text-ok">
          <p className="flex items-center gap-2 font-medium"><CheckCircle2 className="h-4 w-4" aria-hidden />Check your email</p>
          <p className="mt-2 text-ink-2">If an account exists for that address, a reset link is on its way. It can take a few minutes.</p>
        </div>
      ) : (
        <form onSubmit={onSubmit} noValidate className="space-y-4">
          {formError && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{formError}</div>}
          <Field id="fp-email" label="Email" required error={errors.email?.message}>{(a) => <Input {...a} type="email" autoComplete="username" autoFocus inputMode="email" {...register('email')} />}</Field>
          <Button type="submit" className="w-full" loading={isSubmitting}>Send reset link</Button>
        </form>
      )}
      <p className="mt-6 text-center text-sm"><Link to={`/${slug}/login` as never} className="font-medium text-brand hover:underline">Back to sign in</Link></p>
    </AuthLayout>
  )
}

export function ResetPasswordPage({ slug }: { slug: string }) {
  const search = useSearch({ strict: false }) as { token?: string }
  const [done, setDone] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<z.infer<typeof resetSchema>>({ resolver: zodResolver(resetSchema) })
  const onSubmit = handleSubmit(async (v) => {
    setFormError(null)
    try { await resetPasswordAuth({ token: search.token ?? '', newPassword: v.newPassword }); setDone(true) } catch (e) {
      const err = normalizeError(e)
      setFormError(err.kind === 'validation' || err.kind === 'not_found' ? 'This link has expired or was already used. Ask for a new one.' : err instanceof ApiError ? err.message : 'Something went wrong. Try again.')
    }
  })
  return (
    <AuthLayout slug={slug} title="Choose a new password" subtitle="Pick something you do not use anywhere else.">
      {!search.token ? (
        <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">This link is incomplete. Open the link from your email again, or <Link to={`/${slug}/forgot-password` as never} className="font-medium underline">ask for a new one</Link>.</div>
      ) : done ? (
        <div className="rounded-xl border border-ok/30 bg-ok-soft p-4 text-sm text-ok">
          <p className="flex items-center gap-2 font-medium"><CheckCircle2 className="h-4 w-4" aria-hidden />Password changed</p>
          <Button asChild className="mt-4 w-full"><Link to={`/${slug}/login` as never}>Continue to sign in</Link></Button>
        </div>
      ) : (
        <form onSubmit={onSubmit} noValidate className="space-y-4">
          {formError && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{formError}</div>}
          <Field id="rp-new" label="New password" required error={errors.newPassword?.message}>{(a) => <PasswordInput {...a} autoComplete="new-password" autoFocus {...register('newPassword')} />}</Field>
          <Field id="rp-confirm" label="Type it again" required error={errors.confirm?.message}>{(a) => <PasswordInput {...a} autoComplete="new-password" {...register('confirm')} />}</Field>
          <Button type="submit" className="w-full" loading={isSubmitting}>Change password</Button>
        </form>
      )}
    </AuthLayout>
  )
}
