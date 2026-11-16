import { useState } from 'react'
import { Link, useParams } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { AlertCircle, ArrowLeft, CheckCircle2 } from 'lucide-react'
import { useAuth } from '@/stores/auth'
import { normalizeError } from '@/lib/api/errors'
import { getAvailableQueryKey, getGetForFillingQueryKey, useGetForFilling } from '@/lib/api/generated/endpoints/form-controller/form-controller'
import { useSubmitFormSubmission } from '@/lib/api/generated/endpoints/form-submission-controller/form-submission-controller'
import { Button } from '@/components/ui/button'
import { Card, Skeleton } from '@/components/ui/primitives'
import { ErrorState } from '@/components/ui/states'
import { DynamicFieldForm } from './dynamic-fields'
import { activeFields, buildCreatePayload, isDuplicateRequest, localErrors, mapServerErrors, STALE_MESSAGE, type FieldErrors, type Values } from './field-model'

/** Fill in and submit a published form. */
export function FormFillPage() {
  const { formId } = useParams({ strict: false }) as { formId: string }
  const slug = useAuth((s) => s.tenantSlug)!
  const qc = useQueryClient()
  const q = useGetForFilling(formId, { query: { retry: false } })
  const submit = useSubmitFormSubmission()
  const [values, setValues] = useState<Values>({})
  const [errors, setErrors] = useState<FieldErrors>({})
  const [banner, setBanner] = useState<string | null>(null)
  const [done, setDone] = useState<null | 'sent' | 'probably'>(null)
  const form = q.data
  const fields = activeFields(form?.fields)

  const back = <Link to={`/${slug}/forms` as never} className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-ink"><ArrowLeft className="h-4 w-4" aria-hidden />Forms</Link>
  const refreshLists = () => { void qc.invalidateQueries({ queryKey: getAvailableQueryKey() }) }

  if (q.isError) return <>{back}<ErrorState error={q.error} onRetry={() => q.refetch()} /></>
  if (!form) return <>{back}<Skeleton className="h-10 w-72" /><Skeleton className="mt-4 h-64 w-full" /></>

  if (done) {
    return (
      <>
        {back}
        <Card role="status" className="mx-auto flex max-w-lg flex-col items-center px-6 py-12 text-center">
          <div className="mb-3 rounded-full bg-ok-soft p-3 text-ok"><CheckCircle2 className="h-7 w-7" aria-hidden /></div>
          <h1 className="text-xl font-semibold text-ink">{done === 'sent' ? 'Thank you' : 'We have your response'}</h1>
          <p className="mt-1 text-sm text-ink-2">{done === 'sent' ? `Your response to "${form.title}" was received.` : `Your response to "${form.title}" has probably been received already. If you are unsure, ask whoever sent you the form.`}</p>
          <div className="mt-5 flex gap-2">
            <Link to={`/${slug}/forms` as never}><Button variant="secondary">Back to forms</Button></Link>
            {form.allowMultipleSubmissions !== false && <Button onClick={() => { setValues({}); setErrors({}); setBanner(null); setDone(null) }}>Fill in again</Button>}
          </div>
        </Card>
      </>
    )
  }

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setBanner(null)
    const local = localErrors(fields, values, 'create')
    setErrors(local)
    if (Object.keys(local).length) return setBanner('Some answers need your attention.')
    try {
      await submit.mutateAsync({ formId, data: { answers: buildCreatePayload(fields, values) ?? {} } })
      refreshLists()
      setDone('sent')
    } catch (err) {
      const n = normalizeError(err)
      if (isDuplicateRequest(err)) { refreshLists(); return setDone('probably') } // the first attempt most likely went through
      const m = mapServerErrors(err, 'answers')
      if (m.stale) {
        // A field was switched off while this page was open. Reload the definition; typed values stay, because they are keyed by field.
        setErrors(m.byKey); setBanner(STALE_MESSAGE)
        void qc.invalidateQueries({ queryKey: getGetForFillingQueryKey(formId) })
        return
      }
      setErrors(m.byKey)
      if (n.kind === 'conflict') refreshLists() // closed, or already responded: the available list is out of date
      setBanner(Object.keys(m.byKey).length && !m.whole ? 'Some answers need your attention.' : m.whole ?? n.message)
    }
  }

  return (
    <>
      {back}
      <div className="mx-auto max-w-2xl">
        <h1 className="text-2xl font-semibold tracking-tight text-ink">{form.title}</h1>
        {form.description && <p className="mt-1 whitespace-pre-line text-sm text-ink-2">{form.description}</p>}
        <form onSubmit={onSubmit} noValidate className="mt-6 space-y-4">
          {banner && <p role="alert" className="flex gap-2 rounded-lg border border-danger/30 bg-danger-soft px-3 py-2 text-sm text-danger"><AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden /><span>{banner}</span></p>}
          {fields.length === 0 ? <p className="text-sm text-ink-2">This form has no questions at the moment.</p>
            : <DynamicFieldForm fields={fields} values={values} errors={errors} idPrefix="fill" disabled={submit.isPending}
                onChange={(next) => { setValues(next); setErrors((prev) => { const c = { ...prev }; for (const k of Object.keys(c)) if (next[k] !== values[k]) delete c[k]; return c }) }} />}
          <div className="flex justify-end"><Button type="submit" loading={submit.isPending} disabled={fields.length === 0}>Submit</Button></div>
        </form>
      </div>
    </>
  )
}
