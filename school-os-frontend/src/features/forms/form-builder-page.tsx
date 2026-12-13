import { useState } from 'react'
import { Link, useNavigate, useParams } from '@tanstack/react-router'
import { useQueryClient } from '@tanstack/react-query'
import { AlertTriangle, ArrowLeft, Copy, Globe2, Lock, Pencil } from 'lucide-react'
import { useRun } from '@/features/shared/actions'
import { useLocale } from '@/features/settings/brand-context'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useAuth } from '@/stores/auth'
import { useWorkspace } from '@/stores/workspace'
import { useToasts } from '@/stores/toast'
import {
  getAvailableQueryKey, getGetFormQueryKey, getListFormQueryKey, useArchiveForm, useClose, useGetForm, usePublishForm,
} from '@/lib/api/generated/endpoints/form-controller/form-controller'
import type { FormResponse } from '@/lib/api/generated/model'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/dialog'
import { Badge, Card, Skeleton } from '@/components/ui/primitives'
import { ErrorState } from '@/components/ui/states'
import { DynamicFieldForm } from './dynamic-fields'
import { FieldManager } from './field-manager'
import { FormDialog } from './form-dialog'
import { FormAccessBadge, FormStatusBadge } from './status-badge'
import {
  accessAudienceSummary, activeFields, formActions, formatFormRoleName, formSharePath, type Values,
} from './field-model'

/** The live preview. Typing here changes nothing on the server. */
export function FormPreview({ form }: { form: FormResponse }) {
  const [values, setValues] = useState<Values>({})
  const fields = activeFields(form.fields)
  return (
    <Card className="p-4">
      <p className="mb-1 text-xs font-medium uppercase tracking-wide text-ink-3">Preview</p>
      {fields.length === 0 ? <p className="text-sm text-ink-2">Active fields will show up here as you add them.</p> : (
        <div className="space-y-4">
          {(form.title || form.description) && <div>{form.title && <h2 className="text-lg font-semibold text-ink">{form.title}</h2>}{form.description && <p className="mt-1 whitespace-pre-line text-sm text-ink-2">{form.description}</p>}</div>}
          <DynamicFieldForm fields={fields} values={values} onChange={setValues} idPrefix="preview" />
        </div>
      )}
    </Card>
  )
}

export function FormBuilderPage() {
  const { formId } = useParams({ strict: false }) as { formId: string }
  const slug = useAuth((s) => s.tenantSlug)!
  const branchId = useWorkspace((s) => s.activeBranchId)
  const toast = useToasts((s) => s.push)
  const navigate = useNavigate()
  const qc = useQueryClient()
  const { has } = usePermissions()
  const { dateTime } = useLocale()
  const run = useRun()
  const q = useGetForm(formId)
  const publish = usePublishForm(), close = useClose(), archive = useArchiveForm()
  const [editing, setEditing] = useState(false)
  const [confirm, setConfirm] = useState<'archive' | 'close' | null>(null)
  const form = q.data
  const a = formActions(form)

  /** Whatever the server returns replaces what we hold, so the screen cannot drift from it. */
  const replace = (f: FormResponse) => {
    qc.setQueryData(getGetFormQueryKey(formId), f)
    void qc.invalidateQueries({ queryKey: getListFormQueryKey() })
    void qc.invalidateQueries({ queryKey: getAvailableQueryKey() })
  }

  const back = <Link to={`/${slug}/forms` as never} className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-ink-2 hover:text-ink"><ArrowLeft className="h-4 w-4" aria-hidden />All forms</Link>
  if (q.isError) return <>{back}<ErrorState error={q.error} onRetry={() => q.refetch()} /></>
  if (!form) return <>{back}<Skeleton className="h-10 w-72" /><Skeleton className="mt-4 h-64 w-full" /></>

  const canUpdate = has('FORM_UPDATE')
  const isPublic = form.accessMode === 'PUBLIC'
  const sharePath = formSharePath(slug, formId, form.accessMode, branchId)
  const shareUrl = `${window.location.origin}${sharePath}`
  const copyLink = async () => {
    try {
      await navigator.clipboard.writeText(shareUrl)
      toast(isPublic ? 'Public form link copied.' : 'Private form link copied. Respondents must sign in.', 'ok')
      return
    } catch {}
    window.prompt(isPublic ? 'Copy public link' : 'Copy private link (sign-in required)', shareUrl)
  }

  return (
    <>
      {back}
      <div className="mb-6 flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-2xl font-semibold tracking-tight text-ink">{form.title}</h1>
            <FormStatusBadge status={form.status} />
            <FormAccessBadge accessMode={form.accessMode} />
          </div>
          {form.description && <p className="mt-1 max-w-2xl whitespace-pre-line text-sm text-ink-2">{form.description}</p>}
          <p className="mt-1 text-xs text-ink-3">
            {accessAudienceSummary(form)} · {form.opensAt ? `Opens ${dateTime(form.opensAt)}` : 'Opens when published'} · {form.closesAt ? `Closes ${dateTime(form.closesAt)}` : 'No closing time'} · {form.allowMultipleSubmissions === false ? 'One response per person' : 'More than one response allowed'}
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {!a.builtIn && (
            <Button variant="secondary" onClick={() => void copyLink()}>
              <Copy className="h-4 w-4" aria-hidden />
              {isPublic ? 'Copy public link' : 'Copy private link'}
            </Button>
          )}
          {canUpdate && a.canEditDetails && <Button variant="secondary" onClick={() => setEditing(true)}><Pencil className="h-4 w-4" aria-hidden />Edit details</Button>}
          {has('FORM_SUBMISSION_VIEW') && <Button variant="secondary" onClick={() => navigate({ to: `/${slug}/forms/${formId}/submissions` as never })}>Responses</Button>}
          {has('FORM_SUBMIT') && form.status === 'PUBLISHED' && <Button variant="secondary" onClick={() => navigate({ to: `/${slug}/forms/${formId}/fill` as never })}>Fill in</Button>}
          {has('FORM_PUBLISH') && a.canClose && <Button variant="secondary" onClick={() => setConfirm('close')}>Close</Button>}
          {has('FORM_DELETE') && a.canArchive && <Button variant="secondary" onClick={() => setConfirm('archive')}>Archive</Button>}
          {has('FORM_PUBLISH') && a.canPublish && (
            <Button disabled={a.publishBlocked} title={a.publishBlocked ? 'Add at least one active field first.' : undefined}
              loading={publish.isPending} onClick={() => void run(async () => replace(await publish.mutateAsync({ formId })), form.status === 'CLOSED' ? 'The form is open again.' : 'The form is published.')}>{a.publishLabel}</Button>
          )}
        </div>
      </div>
      {has('FORM_PUBLISH') && a.canPublish && a.publishBlocked && <p className="-mt-3 mb-4 text-right text-xs text-ink-3">Add at least one active field before you can {a.publishLabel.toLowerCase()} this form.</p>}

      {a.archived && <p className="mb-4 rounded-lg bg-surface-2 p-3 text-sm text-ink-2">This form is archived. It is read-only, and its responses are kept.</p>}
      {form.status === 'PUBLISHED' && canUpdate && (
        <p role="note" className="mb-4 flex gap-2 rounded-lg bg-warn-soft p-3 text-sm text-warn"><AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden /><span>This form is live. Changing its fields changes what new people see. Earlier responses are not rewritten, and nothing records which version each person answered.</span></p>
      )}

      {!a.builtIn && (
        <Card className="mb-6 p-4">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="min-w-0 space-y-1.5">
              <div className="flex flex-wrap items-center gap-2">
                {isPublic
                  ? <Globe2 className="h-4 w-4 text-ok" aria-hidden />
                  : <Lock className="h-4 w-4 text-ink-3" aria-hidden />}
                <h2 className="text-sm font-semibold text-ink">Access, audience & sharing</h2>
                <span className="text-xs text-ink-2">{accessAudienceSummary(form)}</span>
              </div>
              <p className="text-xs text-ink-3">
                {isPublic
                  ? 'Anyone with the public link can open and submit this form without signing in (subject to status and schedule window).'
                  : 'Authentication required — respondents must sign in to School OS and meet the form audience rules.'}
              </p>
              {isPublic && form.audienceMode === 'SELECTED' && (
                <p className="text-xs text-warn">
                  Public link overrides role restrictions while Access Mode is Public.
                </p>
              )}
              {form.audienceMode === 'SELECTED' && (form.targetRoles?.length ?? 0) > 0 && (
                <div className="flex flex-wrap items-center gap-1.5 pt-1">
                  <span className="text-xs text-ink-3">Selected roles:</span>
                  {form.targetRoles!.map((r) => (
                    <Badge key={r.id ?? r.name} tone="neutral">{formatFormRoleName(r.name)}</Badge>
                  ))}
                </div>
              )}
              <p className="truncate pt-1 font-mono text-xs text-ink-3">{sharePath}</p>
            </div>
            <div className="flex flex-wrap items-center gap-2">
              <Button variant="secondary" size="sm" onClick={() => void copyLink()}>
                <Copy className="h-3.5 w-3.5" aria-hidden />
                {isPublic ? 'Copy public link' : 'Copy private link'}
              </Button>
              {canUpdate && a.canEditDetails && (
                <Button variant="ghost" size="sm" onClick={() => setEditing(true)}>Change</Button>
              )}
            </div>
          </div>
        </Card>
      )}

      <div className="grid gap-6 lg:grid-cols-2">
        <section aria-label="Fields">
          <h2 className="mb-3 text-sm font-semibold text-ink">Fields</h2>
          <FieldManager form={form} onForm={replace} editable={canUpdate && a.canEditFields} readOnlyReason={a.archived ? 'Archived forms cannot be changed.' : !canUpdate ? 'You can look at this form but not change it.' : undefined} />
        </section>
        <section aria-label="Preview" className="lg:sticky lg:top-4 lg:self-start"><FormPreview form={form} /></section>
      </div>

      <FormDialog form={form} open={editing} onOpenChange={setEditing} onSaved={replace} />
      <ConfirmDialog open={confirm === 'archive'} onOpenChange={(o) => !o && setConfirm(null)} danger title={`Archive "${form.title}"?`} confirmLabel="Archive form"
        description="The form stops accepting responses and becomes read-only for good. Responses already collected are kept."
        onConfirm={async () => { await run(async () => { await archive.mutateAsync({ formId }); void qc.invalidateQueries({ queryKey: getListFormQueryKey() }); void qc.invalidateQueries({ queryKey: getAvailableQueryKey() }); void navigate({ to: `/${slug}/forms` as never }) }, 'The form was archived.') }} />
      <ConfirmDialog open={confirm === 'close'} onOpenChange={(o) => !o && setConfirm(null)} title={`Close "${form.title}"?`} confirmLabel="Close form"
        description="People will no longer be able to respond. You can reopen it later."
        onConfirm={async () => { await run(async () => replace(await close.mutateAsync({ formId })), 'The form is closed.') }} />
    </>
  )
}
