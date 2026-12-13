import { useCallback, useEffect, useState } from 'react'
import { evaluationApi, type EvalTemplate } from '../evaluation-api'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input, Textarea } from '@/components/ui/primitives'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'
import { Skeleton } from '@/components/ui/primitives'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { useToasts } from '@/stores/toast'
import { ApiError } from '@/lib/api/errors'

type CriterionDraft = { label: string; description: string; required: boolean; weight: string }

const emptyCriterion = (): CriterionDraft => ({ label: '', description: '', required: false, weight: '' })

export function RecruitmentEvaluationTemplatesPage() {
  const { hasAny } = usePermissions()
  const canManage = hasAny(['CAREER_EVALUATION_TEMPLATE_MANAGE'])
  const { push } = useToasts()
  const [items, setItems] = useState<EvalTemplate[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<unknown>(null)
  const [name, setName] = useState('')
  const [desc, setDesc] = useState('')
  const [versionTarget, setVersionTarget] = useState<string | null>(null)
  const [vMin, setVMin] = useState('1')
  const [vMax, setVMax] = useState('5')
  const [criteria, setCriteria] = useState<CriterionDraft[]>([emptyCriterion()])
  const [busy, setBusy] = useState(false)

  const load = useCallback(async () => {
    if (!canManage) {
      setLoading(false)
      return
    }
    setLoading(true)
    setError(null)
    try {
      const res = await evaluationApi.listTemplates()
      setItems(res)
    } catch (e) {
      setError(e)
    } finally {
      setLoading(false)
    }
  }, [canManage])

  useEffect(() => {
    void load()
  }, [load])

  const createTemplate = async () => {
    if (!name.trim()) {
      push('Name is required.', 'danger')
      return
    }
    setBusy(true)
    setError(null)
    try {
      await evaluationApi.createTemplate({ name: name.trim(), description: desc.trim() || undefined })
      push('Template created.', 'ok')
      setName('')
      setDesc('')
      await load()
    } catch (e: unknown) {
      setError(e)
      const msg =
        e instanceof ApiError
          ? e.message
          : (e as { response?: { data?: { message?: string } } })?.response?.data?.message
      if (msg) push(msg, 'danger')
    } finally {
      setBusy(false)
    }
  }

  const addCriterionRow = () => setCriteria((c) => [...c, emptyCriterion()])
  const removeCriterionRow = (idx: number) => setCriteria((c) => c.filter((_, i) => i !== idx))
  const setCrit = (idx: number, patch: Partial<CriterionDraft>) => setCriteria((c) => c.map((x, i) => (i === idx ? { ...x, ...patch } : x)))

  const submitVersion = async (templateId: string) => {
    const min = Number(vMin)
    const max = Number(vMax)
    if (!Number.isInteger(min) || !Number.isInteger(max) || min >= max) {
      push('Invalid scoring scale (min < max).', 'danger')
      return
    }
    const crits = criteria
      .filter((c) => c.label.trim())
      .map((c) => ({
        label: c.label.trim(),
        description: c.description.trim() || undefined,
        required: c.required,
        weight: c.weight.trim() ? Number(c.weight) : null,
      }))
    if (crits.length === 0) {
      push('Add at least one criterion with a label.', 'danger')
      return
    }
    setBusy(true)
    setError(null)
    try {
      await evaluationApi.createVersion(templateId, { scoringScaleMin: min, scoringScaleMax: max, criteria: crits })
      push('Version created.', 'ok')
      setVersionTarget(null)
      setCriteria([emptyCriterion()])
      setVMin('1')
      setVMax('5')
      await load()
    } catch (e: unknown) {
      setError(e)
      const msg =
        e instanceof ApiError
          ? e.message
          : (e as { response?: { data?: { message?: string } } })?.response?.data?.message
      if (msg) {
        push(msg, 'danger')
      } else if (e instanceof ApiError && e.fieldErrors && Object.keys(e.fieldErrors).length) {
        push('Please fix validation errors.', 'danger')
      }
    } finally {
      setBusy(false)
    }
  }

  if (!canManage) {
    return (
      <div className="space-y-6">
        <PageHeader title="Evaluation templates" description="Manage interview evaluation templates and versions." />
        <ErrorState error={{ message: "You don't have permission to manage evaluation templates." }} />
      </div>
    )
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title="Evaluation templates"
        description="Create templates and add DRAFT/LOCKED versions. Assign a version to an interview from the Applications workspace (per interview)."
      />
      <Card className="space-y-3 p-5">
        <div className="text-sm font-medium text-ink">New template</div>
        <Field id="eval-template-name" label="Name">
          {(aria) => <Input {...aria} value={name} onChange={(e) => setName(e.target.value)} placeholder="e.g. Teaching interview rubric" />}
        </Field>
        <Field id="eval-template-desc" label="Description (optional)">
          {(aria) => <Textarea {...aria} rows={2} value={desc} onChange={(e) => setDesc(e.target.value)} />}
        </Field>
        <div className="flex justify-end">
          <Button disabled={busy} onClick={() => void createTemplate()}>
            Create template
          </Button>
        </div>
      </Card>

      {loading ? (
        <Skeleton className="h-40 w-full" />
      ) : (
        <div className="space-y-4">
          {items.map((t) => (
            <Card key={t.id} className="space-y-4 p-5">
              <div className="flex flex-wrap items-start justify-between gap-2">
                <div>
                  <div className="text-base font-semibold text-ink">{t.name}</div>
                  {t.description ? <div className="mt-1 text-sm text-ink-2">{t.description}</div> : null}
                  <div className="mt-1 text-xs text-ink-3">Status: {t.status}</div>
                </div>
                <Button size="sm" variant="secondary" onClick={() => setVersionTarget(versionTarget === t.id ? null : t.id)}>
                  {versionTarget === t.id ? 'Close version form' : 'Add version'}
                </Button>
              </div>
              <div className="space-y-2">
                <div className="text-sm font-medium text-ink">Versions</div>
                {(t.versions || []).length === 0 && <div className="text-sm text-ink-3">No versions yet.</div>}
                {(t.versions || []).map((v) => (
                  <div key={v.id} className="rounded-lg border border-line bg-surface-2/40 p-3 text-sm">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-medium">v{v.versionNumber}</span>
                      <Badge tone={v.status === 'LOCKED' ? 'neutral' : 'warn'}>{v.status}</Badge>
                      <span className="text-ink-3">Scale {v.scoringScaleMin}-{v.scoringScaleMax}</span>
                    </div>
                    <div className="mt-2 text-xs text-ink-2">{(v.criteria || []).length} criteria</div>
                    <ul className="mt-1 list-disc pl-5 text-xs text-ink-2">
                      {(v.criteria || []).map((c) => (
                        <li key={c.id}>
                          {c.label}
                          {c.required ? ' (required)' : ''}
                          {c.weight != null ? ` — weight ${c.weight}` : ''}
                        </li>
                      ))}
                    </ul>
                  </div>
                ))}
              </div>
              {versionTarget === t.id ? (
                <div className="space-y-3 rounded-xl border border-line p-4">
                  <div className="text-sm font-medium text-ink">New version (DRAFT)</div>
                  <div className="grid gap-3 md:grid-cols-2">
                    <Field id="eval-scale-min" label="Scale min">
                      {(aria) => <Input {...aria} type="number" value={vMin} onChange={(e) => setVMin(e.target.value)} />}
                    </Field>
                    <Field id="eval-scale-max" label="Scale max">
                      {(aria) => <Input {...aria} type="number" value={vMax} onChange={(e) => setVMax(e.target.value)} />}
                    </Field>
                  </div>
                  <div className="space-y-2">
                    <div className="text-xs font-medium text-ink-2">Criteria</div>
                    {criteria.map((c, idx) => (
                      <div key={idx} className="grid items-end gap-2 rounded-lg border border-line p-3 md:grid-cols-12">
                        <div className="md:col-span-4">
                          <Field id={`eval-crit-label-${idx}`} label="Label">
                            {(aria) => <Input {...aria} value={c.label} onChange={(e) => setCrit(idx, { label: e.target.value })} />}
                          </Field>
                        </div>
                        <div className="md:col-span-4">
                          <Field id={`eval-crit-desc-${idx}`} label="Description">
                            {(aria) => <Input {...aria} value={c.description} onChange={(e) => setCrit(idx, { description: e.target.value })} />}
                          </Field>
                        </div>
                        <div className="md:col-span-2">
                          <Field id={`eval-crit-weight-${idx}`} label="Weight">
                            {(aria) => <Input {...aria} type="number" value={c.weight} onChange={(e) => setCrit(idx, { weight: e.target.value })} placeholder="optional" />}
                          </Field>
                        </div>
                        <div className="flex flex-col gap-1 md:col-span-2">
                          <label className="flex items-center gap-1 text-xs text-ink-3">
                            <input type="checkbox" checked={c.required} onChange={(e) => setCrit(idx, { required: e.target.checked })} /> Required
                          </label>
                          {criteria.length > 1 ? (
                            <Button size="sm" variant="secondary" onClick={() => removeCriterionRow(idx)}>
                              Remove
                            </Button>
                          ) : null}
                        </div>
                      </div>
                    ))}
                    <Button size="sm" variant="secondary" onClick={addCriterionRow}>
                      Add criterion
                    </Button>
                  </div>
                  <div className="flex justify-end gap-2">
                    <Button variant="secondary" onClick={() => setVersionTarget(null)}>
                      Cancel
                    </Button>
                    <Button disabled={busy} onClick={() => void submitVersion(t.id)}>
                      Create version
                    </Button>
                  </div>
                </div>
              ) : null}
            </Card>
          ))}
          {items.length === 0 ? <EmptyState title="No templates" description="Create your first evaluation template above." /> : null}
        </div>
      )}
    </div>
  )
}
