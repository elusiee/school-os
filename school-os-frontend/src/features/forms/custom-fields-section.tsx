import { useCallback, useMemo, useState } from 'react'
import { AlertCircle } from 'lucide-react'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { ApiError, normalizeError } from '@/lib/api/errors'
import { useStudentOnboarding, useUserRegistration } from '@/lib/api/generated/endpoints/custom-field-definition-controller/custom-field-definition-controller'
import { Skeleton } from '@/components/ui/primitives'
import { DynamicFieldForm } from './dynamic-fields'
import {
  buildCreatePayload, buildUpdatePayload, initialValues, localErrors, mapServerErrors, STALE_MESSAGE, visibleFields,
  type FieldErrors, type Values,
} from './field-model'

export type CustomFieldsKind = 'user' | 'student'

export interface CustomFieldsOptions {
  kind: CustomFieldsKind
  /** The dialog is open. The definition is only fetched while it is. */
  open: boolean
  mode: 'create' | 'edit'
  /** When editing: the record's saved customFields, loaded from its own GET (lists never carry them). */
  saved?: Values | null
  /** When editing: whether that record has finished loading. Until it has, nothing is shown, so nobody edits blind. */
  savedStatus?: 'pending' | 'error' | 'ready'
}

/**
 * Everything a create or edit dialog needs for the "Additional information" section:
 * the school's definition, what the person typed, checks, the payload to send and the server's complaints.
 * It renders nothing at all when the school has no active fields or the person may not read them.
 */
export function useCustomFields({ kind, open, mode, saved, savedStatus = 'ready' }: CustomFieldsOptions) {
  const { has } = usePermissions()
  const userDef = useUserRegistration({ query: { enabled: open && kind === 'user', retry: false } })
  const studentDef = useStudentOnboarding({ query: { enabled: open && kind === 'student', retry: false } })
  const def = kind === 'user' ? userDef : studentDef
  const editing = mode === 'edit'
  const refetchDefinition = def.refetch

  const fields = useMemo(() => visibleFields(def.data?.fields, { canSeeSensitive: has('FORM_SENSITIVE_VIEW'), editing }), [def.data, has, editing])
  // `null` means the person has not typed anything yet, so the saved record is what they see.
  const [typed, setTyped] = useState<Values | null>(null)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [notice, setNotice] = useState<string | null>(null)
  const [openFlag, setOpenFlag] = useState(open)
  if (openFlag !== open) { setOpenFlag(open); if (open) { setTyped(null); setErrors({}); setNotice(null) } }

  const values = useMemo(() => typed ?? initialValues(fields, saved), [typed, fields, saved])
  const ready = !editing || savedStatus === 'ready'
  const show = ready && fields.length > 0

  const setValues = useCallback((next: Values) => {
    setTyped(next)
    setErrors((prev) => {
      const changed = Object.keys(prev).filter((k) => next[k] !== values[k])
      if (changed.length === 0) return prev
      const copy = { ...prev }
      for (const k of changed) delete copy[k]
      return copy
    })
  }, [values])

  /** Quick checks before sending. Returns true when it is fine to go on. */
  const validate = useCallback((): boolean => {
    if (!show) return true
    const e = localErrors(fields, values, mode, saved)
    setErrors(e)
    return Object.keys(e).length === 0
  }, [show, fields, values, mode, saved])

  /** The `customFields` value to put in the request, or undefined to leave the property out. */
  const payload = useCallback((): Values | undefined => {
    if (!show) return undefined
    return editing ? buildUpdatePayload(fields, values, saved) : buildCreatePayload(fields, values)
  }, [show, editing, fields, values, saved])

  /**
   * Call from a catch block. Puts the server's messages under their inputs, reloads the definition when it is out of date,
   * and returns the error to rethrow (with a clearer message when the problem is only in this section).
   */
  const intercept = useCallback((e: unknown): ApiError => {
    const err = normalizeError(e)
    const m = mapServerErrors(err, 'customFields')
    if (m.stale) {
      setNotice(STALE_MESSAGE)
      setErrors(m.byKey)
      void refetchDefinition()
      return new ApiError({ message: STALE_MESSAGE, status: err.status, kind: 'validation', fieldErrors: err.fieldErrors })
    }
    const here = Object.keys(m.byKey).length > 0 || !!m.whole
    if (!here) return err
    setErrors(m.byKey)
    setNotice(m.whole ?? null)
    const onlyHere = Object.keys(m.rest).length === 0
    return onlyHere ? new ApiError({ message: m.whole ?? 'Check the highlighted fields under Additional information.', status: err.status, kind: err.kind, fieldErrors: err.fieldErrors }) : err
  }, [refetchDefinition])

  return { show, loading: open && (def.isPending || (editing && savedStatus === 'pending')) && !def.isError, fields, values, errors, notice, setValues, validate, payload, intercept }
}

export type CustomFields = ReturnType<typeof useCustomFields>

export function CustomFieldsSection({ cf, idPrefix = 'cf' }: { cf: CustomFields; idPrefix?: string }) {
  if (cf.loading) return <div aria-hidden className="space-y-2"><Skeleton className="h-4 w-40" /><Skeleton className="h-10 w-full" /></div>
  if (!cf.show) return null
  return (
    <section aria-label="Additional information" className="space-y-4 border-t border-line pt-4">
      <h3 className="text-sm font-semibold text-ink">Additional information</h3>
      {cf.notice && <p role="alert" className="flex gap-2 rounded-lg bg-warn-soft p-3 text-sm text-warn"><AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden /><span>{cf.notice}</span></p>}
      <DynamicFieldForm fields={cf.fields} values={cf.values} onChange={cf.setValues} errors={cf.errors} idPrefix={idPrefix} />
    </section>
  )
}
