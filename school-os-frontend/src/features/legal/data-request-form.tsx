import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Field, Input, Textarea } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { normalizeError } from '@/lib/api/errors'
import type { RequestReceivedResponse } from '@/lib/api/generated/model'
import { useSubmitDataRequest } from '@/lib/api/generated/endpoints/public-legal-controller/public-legal-controller'
import { useDataRequest } from '@/lib/api/generated/endpoints/legal-controller/legal-controller'
import { plainDate } from './dates'

export const REQUEST_TYPES = [
  { value: 'ACCESS', label: 'Get a copy of my data' },
  { value: 'CORRECTION', label: 'Correct my data' },
  { value: 'DELETION', label: 'Delete my data' },
  { value: 'RESTRICTION', label: 'Limit how my data is used' },
  { value: 'PORTABILITY', label: 'Move my data elsewhere' },
  { value: 'OBJECTION', label: 'Object to how my data is used' },
  { value: 'OTHER', label: 'Something else' },
] as const
export const RELATIONSHIPS = [
  { value: 'PARENT', label: 'Parent or guardian' },
  { value: 'STUDENT', label: 'Student' },
  { value: 'STAFF', label: 'Staff member' },
  { value: 'OTHER', label: 'Other' },
] as const
type ReqType = typeof REQUEST_TYPES[number]['value']
type Rel = typeof RELATIONSHIPS[number]['value']
const reqTypes = REQUEST_TYPES.map((r) => r.value) as [ReqType, ...ReqType[]]
const rels = RELATIONSHIPS.map((r) => r.value) as [Rel, ...Rel[]]

// Mirrors CreatePublicRequest and CreateOwnRequest.
export const publicSchema = z.object({
  name: z.string().trim().min(2, 'Enter your full name').max(120, 'Use 120 characters or fewer'),
  email: z.string().trim().min(1, 'Enter your email address').email('Enter a valid email address').max(254),
  phone: z.string().trim().max(40, 'Use 40 characters or fewer').optional(),
  relationship: z.enum(rels, { message: 'Choose how you are connected to the school' }),
  schoolName: z.string().trim().max(200, 'Use 200 characters or fewer').optional(),
  requestType: z.enum(reqTypes, { message: 'Choose what you are asking for' }),
  details: z.string().trim().max(4000, 'Use 4000 characters or fewer').optional(),
})
export const ownSchema = z.object({
  relationship: z.enum(rels).optional().or(z.literal('')),
  requestType: z.enum(reqTypes, { message: 'Choose what you are asking for' }),
  details: z.string().trim().max(4000, 'Use 4000 characters or fewer').optional(),
})

export function Receipt({ result, onDone }: { result: RequestReceivedResponse; onDone?: () => void }) {
  return (
    <div role="status" className="space-y-3 rounded-xl border border-line bg-surface-2 p-4 text-sm">
      <p className="font-medium text-ink">{result.message || 'We have received your request.'}</p>
      {result.reference && <p className="text-ink-2">Your reference: <span className="font-mono font-semibold text-ink">{result.reference}</span></p>}
      {result.dueAt && <p className="text-ink-2">We will respond by {plainDate(result.dueAt)}.</p>}
      {onDone && <Button variant="secondary" onClick={onDone}>Done</Button>}
    </div>
  )
}

function TypeFields({ register, errors }: { register: any; errors: any }) {
  return (
    <>
      <Field id="dr-type" label="What would you like to do?" required error={errors.requestType?.message}>
        {(a) => <Select {...a} placeholder="Choose one" {...register('requestType')}>{REQUEST_TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}</Select>}
      </Field>
      <Field id="dr-details" label="Details" hint="Anything that helps us find and handle your request." error={errors.details?.message}>
        {(a) => <Textarea {...a} rows={4} maxLength={4000} {...register('details')} />}
      </Field>
    </>
  )
}

/** For anyone, signed in or not: POST /public/legal/data-requests. */
export function PublicDataRequestForm() {
  const submit = useSubmitDataRequest()
  const [result, setResult] = useState<RequestReceivedResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<z.infer<typeof publicSchema>>({ resolver: zodResolver(publicSchema), defaultValues: { name: '', email: '', phone: '', schoolName: '', details: '' } })
  if (result) return <Receipt result={result} />
  const onSubmit = handleSubmit(async (v) => {
    setError(null)
    try {
      setResult(await submit.mutateAsync({ data: { ...v, phone: v.phone || undefined, schoolName: v.schoolName || undefined, details: v.details || undefined } }))
    } catch (e) { setError(normalizeError(e).message) }
  })
  return (
    <form onSubmit={onSubmit} noValidate className="space-y-4">
      {error && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{error}</div>}
      <Field id="dr-name" label="Full name" required error={errors.name?.message}>{(a) => <Input {...a} autoComplete="name" {...register('name')} />}</Field>
      <Field id="dr-email" label="Email" required hint="We reply to this address." error={errors.email?.message}>{(a) => <Input {...a} type="email" autoComplete="email" inputMode="email" {...register('email')} />}</Field>
      <Field id="dr-phone" label="Phone" error={errors.phone?.message}>{(a) => <Input {...a} type="tel" autoComplete="tel" {...register('phone')} />}</Field>
      <Field id="dr-rel" label="Your connection to the school" required error={errors.relationship?.message}>
        {(a) => <Select {...a} placeholder="Choose one" {...register('relationship')}>{RELATIONSHIPS.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}</Select>}
      </Field>
      <Field id="dr-school" label="School" error={errors.schoolName?.message}>{(a) => <Input {...a} {...register('schoolName')} />}</Field>
      <TypeFields register={register} errors={errors} />
      <Button type="submit" className="w-full" loading={isSubmitting}>Send request</Button>
    </form>
  )
}

/** For a signed-in person: POST /legal/data-requests. The school already knows who they are. */
export function OwnDataRequestForm({ onDone }: { onDone?: () => void }) {
  const submit = useDataRequest()
  const [result, setResult] = useState<RequestReceivedResponse | null>(null)
  const [error, setError] = useState<string | null>(null)
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<z.infer<typeof ownSchema>>({ resolver: zodResolver(ownSchema), defaultValues: { relationship: '', details: '' } })
  if (result) return <Receipt result={result} onDone={onDone} />
  const onSubmit = handleSubmit(async (v) => {
    setError(null)
    try {
      setResult(await submit.mutateAsync({ data: { requestType: v.requestType, relationship: v.relationship ? v.relationship : undefined, details: v.details || undefined } }))
    } catch (e) { setError(normalizeError(e).message) }
  })
  return (
    <form id="own-data-request" onSubmit={onSubmit} noValidate className="space-y-4">
      {error && <div role="alert" className="rounded-lg border border-danger/30 bg-danger-soft px-3 py-2.5 text-sm text-danger">{error}</div>}
      <Field id="dr-rel" label="Your connection to the school" error={errors.relationship?.message}>
        {(a) => <Select {...a} placeholder="Not sure" {...register('relationship')}>{RELATIONSHIPS.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}</Select>}
      </Field>
      <TypeFields register={register} errors={errors} />
      <Button type="submit" loading={isSubmitting}>Send request</Button>
    </form>
  )
}
