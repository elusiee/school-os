import { useState } from 'react'
import { Link, useParams, useSearch } from '@tanstack/react-router'
import { AlertCircle, ArrowLeft, CheckCircle2, LogIn } from 'lucide-react'
import { normalizeError } from '@/lib/api/errors'
import { useAuth } from '@/stores/auth'
import { useGetPublicForm, useSubmitPublicForm } from './public-form-api'
import { Button } from '@/components/ui/button'
import { Card, Skeleton } from '@/components/ui/primitives'
import { ErrorState } from '@/components/ui/states'
import { DynamicFieldForm } from './dynamic-fields'
import { activeFields, buildCreatePayload, localErrors, STALE_MESSAGE, type FieldErrors, type Values } from './field-model'
import type { FieldResponse } from '@/lib/api/generated/model'

/** Public, unauthenticated form view/fill. */
export function PublicFormFillPage() {
  const { schoolSlug, formId } = useParams({ strict: false }) as { schoolSlug: string; formId: string }
  const search = useSearch({ strict: false }) as { branchId?: string }
  const branchId = search?.branchId
  const q = useGetPublicForm(formId, branchId ? { branchId } : undefined, { query: { retry: false } })
  const submit = useSubmitPublicForm(formId, branchId ? { branchId } : undefined)
  const [values, setValues] = useState<Values>({})
  const [errors, setErrors] = useState<FieldErrors>({})
  const [banner, setBanner] = useState<string | null>(null)
  const [done, setDone] = useState(false)
  const form = q.data
  // Public API returns active fields only; normalise so shared helpers (activeFields/buildCreatePayload) keep them.
  const rawFields = ((form?.fields ?? []) as unknown as FieldResponse[]).map((f) => ({ ...f, active: f.active ?? true }))
  const fields = activeFields(rawFields)
  const requiresSignIn = form?.allowMultipleSubmissions === false
  const isSignedIn = useAuth((s) => s.status === 'authenticated')
  const signedInFillPath = `/${schoolSlug}/forms/${formId}/fill`
  const loginTo = `/${schoolSlug}/login?redirect=${encodeURIComponent(signedInFillPath)}` as never

  const back = <Link to={loginTo} className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-ink"><ArrowLeft className="h-4 w-4" aria-hidden />School sign in</Link>

  if (q.isError) {
    const err = normalizeError(q.error)
    const description = err.kind === 'not_found'
      ? 'This form is not available. It may be private, closed, or not published yet.'
      : err.message
    return (
      <div className="mx-auto max-w-2xl px-4 py-10">
        {back}
        <Card className="p-6">
          <h2 className="text-lg font-semibold text-ink">Form not available</h2>
          <p className="mt-1 text-sm text-ink-2">{description}</p>
          <div className="mt-4"><Button variant="secondary" onClick={() => void q.refetch()}>Try again</Button></div>
        </Card>
      </div>
    )
  }
  if (!form) return <div className="mx-auto max-w-2xl px-4 py-10">{back}<Skeleton className="h-10 w-72" /><Skeleton className="mt-4 h-64 w-full" /></div>

  if (done) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-10">
        {back}
        <Card role="status" className="mx-auto flex max-w-lg flex-col items-center px-6 py-12 text-center">
          <div className="mb-3 rounded-full bg-ok-soft p-3 text-ok"><CheckCircle2 className="h-7 w-7" aria-hidden /></div>
          <h1 className="text-xl font-semibold text-ink">Thank you</h1>
          <p className="mt-1 text-sm text-ink-2">Your response to "{form.title}" was received.</p>
        </Card>
      </div>
    )
  }

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setBanner(null)
    if (requiresSignIn) {
      setBanner('Sign in is required to submit this form.')
      return
    }
    const local = localErrors(fields, values, 'create')
    setErrors(local)
    if (Object.keys(local).length) return setBanner('Some answers need your attention.')
    try {
      await submit.mutateAsync({ answers: buildCreatePayload(fields, values) ?? {} })
      setDone(true)
    } catch (err) {
      const n = normalizeError(err)
      if (n.status === 403) {
        setBanner('Sign in is required to submit this form.')
        return
      }
      if (n.kind === 'conflict') {
        setBanner(n.message || 'This form is not accepting responses right now.')
        return
      }
      if (n.kind === 'validation') {
        setBanner(n.message || 'Some answers need your attention.')
        return
      }
      setBanner(n.message)
    }
  }

  return (
    <div className="mx-auto max-w-2xl px-4 py-10">
      {back}
      <h1 className="text-2xl font-semibold tracking-tight text-ink">{form.title}</h1>
      {form.description && <p className="mt-1 whitespace-pre-line text-sm text-ink-2">{form.description}</p>}
      {requiresSignIn && (
        <div className="mt-4 flex items-start gap-2 rounded-lg border border-line bg-surface-2 px-3 py-3 text-sm text-ink-2">
          <LogIn className="mt-0.5 h-4 w-4 shrink-0" aria-hidden />
          <div>
            <p>This form allows one response per person and requires sign-in before submitting.</p>
            <Link to={(isSignedIn ? signedInFillPath : loginTo) as never} className="mt-1 inline-block font-medium text-brand hover:underline">
              {isSignedIn ? 'Continue as signed-in user' : 'Sign in to continue'}
            </Link>
          </div>
        </div>
      )}
      <form onSubmit={onSubmit} noValidate className="mt-6 space-y-4">
        {banner && <p role="alert" className="flex gap-2 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger"><AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden /><span>{banner}</span></p>}
        {fields.length === 0 ? <p className="text-sm text-ink-2">This form has no questions at the moment.</p>
          : <DynamicFieldForm fields={fields} values={values} errors={errors} idPrefix="public-fill" disabled={submit.isPending}
              onChange={(next) => { setValues(next); setErrors((prev) => { const c = { ...prev }; for (const k of Object.keys(c)) if (next[k] !== values[k]) delete c[k]; return c }) }} />}
        <div className="flex justify-end">
          {requiresSignIn
            ? <Link to={(isSignedIn ? signedInFillPath : loginTo) as never}><Button type="button">{isSignedIn ? 'Continue to form' : 'Sign in to submit'}</Button></Link>
            : <Button type="submit" loading={submit.isPending} disabled={fields.length === 0}>Submit</Button>}
        </div>
      </form>
    </div>
  )
}
