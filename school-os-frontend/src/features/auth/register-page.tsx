import { useEffect, useState } from 'react'
import { Link, useSearch } from '@tanstack/react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { CheckCircle2 } from 'lucide-react'
import { getRecaptchaToken, isCaptchaFailure, tokenOrPlaceholder } from '@/lib/recaptcha'
import { rememberSchool } from './school-address'
import { registerSchema, slugify, type RegisterValues } from './schemas'
import { AuthLayout } from './login-page'
import { registerOrganization } from '@/lib/api/generated/endpoints/auth-controller/auth-controller'
import type { OrganizationRegistrationResponse } from '@/lib/api/generated/model'
import { ApiError, normalizeError } from '@/lib/api/errors'
import { Button } from '@/components/ui/button'
import { Field, Input, PasswordInput } from '@/components/ui/primitives'

export function RegisterPage() {
  const search = useSearch({ strict: false }) as { planId?: string; planCode?: string }
  const selectedPlanId = typeof search?.planId === 'string' ? search.planId : undefined
  const selectedPlanCode = typeof search?.planCode === 'string' ? search.planCode : undefined
  const [done, setDone] = useState<OrganizationRegistrationResponse | null>(null)
  const [formError, setFormError] = useState<string | null>(null)
  const { register, handleSubmit, setError, setValue, watch, formState: { errors, isSubmitting } } = useForm<RegisterValues>({ resolver: zodResolver(registerSchema) })
  // Auto-build the school address from the school name (read-only).
  const schoolName = watch('organizationName')
  useEffect(() => { setValue('schoolSlug', slugify(schoolName ?? ''), { shouldValidate: true }) }, [schoolName, setValue])
  const slugField = register('schoolSlug')

  const onSubmit = handleSubmit(async (v) => {
    setFormError(null)
    try {
      const token = await getRecaptchaToken('register')
      const created = await registerOrganization({
        recaptchaToken: tokenOrPlaceholder(token), organizationName: v.organizationName, schoolSlug: v.schoolSlug.toLowerCase(), email: v.email, address: v.address || undefined, phone: v.phone || undefined,
        ownerFirstName: v.ownerFirstName, ownerLastName: v.ownerLastName, ownerOtherNames: v.ownerOtherNames || undefined, ownerEmail: v.ownerEmail, ownerPhone: v.ownerPhone || undefined, ownerPassword: v.ownerPassword,
        ...(selectedPlanId ? { planId: selectedPlanId } : {}),
      } as any)
      if (created.schoolSlug) rememberSchool(created.schoolSlug)
      setDone(created)
    } catch (e) {
      const err = normalizeError(e)
      // 409 here means the address is taken (the only uniqueness rule on registration).
      if (isCaptchaFailure(err)) { setFormError('We could not confirm you are not a robot. Please try again.'); return }
      if (err.kind === 'conflict') { setError('schoolSlug', { message: 'That school address is already taken. Try another.' }); return }
      for (const [field, message] of Object.entries(err.fieldErrors)) setError(field as keyof RegisterValues, { message })
      setFormError(err instanceof ApiError ? err.message : 'Something went wrong. Try again.')
    }
  })

  if (done) {
    return (
      <AuthLayout title="Check the administrator email" subtitle="Confirm the address before signing in.">
        <div className="rounded-xl border border-ok/30 bg-ok-soft p-4 text-sm text-ok">
          <p className="flex items-center gap-2 font-medium"><CheckCircle2 className="h-4 w-4" aria-hidden />{done.organizationName} was created</p>
          <p className="mt-2 text-ink-2">We sent a confirmation link to the administrator email{done.ownerEmail ? ` (${done.ownerEmail})` : ''}. Confirm it before signing in.</p>
          <p className="mt-2 text-ink-2">Your school address is <span className="font-mono font-medium text-ink">/{done.schoolSlug}</span>. Share it with your staff. They can also find the school from the home page.</p>
        </div>
        <Button asChild variant="secondary" className="mt-6 w-full"><Link to={`/${done.schoolSlug}/login` as never}>Continue to sign in</Link></Button>
      </AuthLayout>
    )
  }

  return (
    <AuthLayout title="Register your school" subtitle="Create the school and its first administrator.">
      <form onSubmit={onSubmit} noValidate className="space-y-4">
        {selectedPlanCode && (
          <div className="rounded-lg border border-brand/20 bg-brand-soft px-3 py-2.5 text-sm text-ink-2">
            Selected plan: <span className="font-medium text-ink">{selectedPlanCode}</span>. You can confirm subscription after sign-in.
          </div>
        )}
        {formError && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{formError}</div>}
        <fieldset className="space-y-4">
          <legend className="mb-1 text-xs font-semibold uppercase tracking-wider text-ink-3">School</legend>
          <Field id="organizationName" label="School name" required error={errors.organizationName?.message}>{(a) => <Input {...a} autoComplete="organization" {...register('organizationName')} />}</Field>
          <Field id="schoolSlug" label="School address" required hint="This is built from your school name. You can't change it casually later." error={errors.schoolSlug?.message}>{(a) => <Input {...a} readOnly disabled aria-readonly="true" className="bg-surface-2 text-ink-3 cursor-not-allowed" autoCapitalize="none" autoCorrect="off" spellCheck={false} {...slugField} />}</Field>
          <Field id="email" label="School email" required error={errors.email?.message}>{(a) => <Input {...a} type="email" inputMode="email" {...register('email')} />}</Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="phone" label="Phone" error={errors.phone?.message}>{(a) => <Input {...a} type="tel" autoComplete="tel" {...register('phone')} />}</Field>
            <Field id="address" label="Address" error={errors.address?.message}>{(a) => <Input {...a} autoComplete="street-address" {...register('address')} />}</Field>
          </div>
        </fieldset>
        <fieldset className="space-y-4 pt-2">
          <legend className="mb-1 text-xs font-semibold uppercase tracking-wider text-ink-3">Administrator</legend>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="ownerFirstName" label="First name" required error={errors.ownerFirstName?.message}>{(a) => <Input {...a} autoComplete="given-name" {...register('ownerFirstName')} />}</Field>
            <Field id="ownerLastName" label="Last name" required error={errors.ownerLastName?.message}>{(a) => <Input {...a} autoComplete="family-name" {...register('ownerLastName')} />}</Field>
          </div>
          <Field id="ownerOtherNames" label="Other names" error={errors.ownerOtherNames?.message}>{(a) => <Input {...a} autoComplete="additional-name" {...register('ownerOtherNames')} />}</Field>
          <Field id="ownerEmail" label="Email" required error={errors.ownerEmail?.message}>{(a) => <Input {...a} type="email" inputMode="email" autoComplete="email" {...register('ownerEmail')} />}</Field>
          <Field id="ownerPhone" label="Phone" error={errors.ownerPhone?.message}>{(a) => <Input {...a} type="tel" {...register('ownerPhone')} />}</Field>
          <Field id="ownerPassword" label="Password" required hint="At least 8 characters." error={errors.ownerPassword?.message}>{(a) => <PasswordInput {...a} autoComplete="new-password" {...register('ownerPassword')} />}</Field>
        </fieldset>
        <Button type="submit" className="w-full" loading={isSubmitting}>Create school</Button>
      </form>
      <p className="mt-6 text-center text-sm text-ink-2">Already registered? <Link to={'/school-finder' as never} className="font-medium text-brand hover:underline">Find your school</Link></p>
    </AuthLayout>
  )
}
