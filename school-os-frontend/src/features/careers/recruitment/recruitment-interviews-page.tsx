import { useCallback, useEffect, useState } from 'react'
import { recruitmentApi, type InterviewItem } from '../recruitment-api'
import { evaluationApi, type EvalSummary } from '../evaluation-api'
import { Button } from '@/components/ui/button'
import { Card, Input } from '@/components/ui/primitives'
import { ErrorState, PageHeader } from '@/components/ui/states'
import { Skeleton } from '@/components/ui/primitives'
import { usePermissions } from '@/lib/permissions/use-permissions'
import { scope } from '@/lib/tenant/scope'

function evalProgressLabel(summary: EvalSummary | undefined): { label: string; tone: 'neutral' | 'warn' | 'ok' } {
  if (!summary) return { label: 'Not started', tone: 'neutral' }
  const submitted = summary.submittedCount ?? 0
  const assigned = summary.assignedCount ?? 0
  if (submitted >= assigned && assigned > 0) return { label: `Submitted (${submitted}/${assigned})`, tone: 'ok' }
  if (submitted > 0) return { label: `In progress (${submitted}/${assigned})`, tone: 'warn' }
  if (summary.myEvaluation?.status === 'DRAFT') return { label: 'Draft (mine)', tone: 'warn' }
  if (assigned > 0) return { label: `Not started (0/${assigned})`, tone: 'neutral' }
  return { label: 'No evaluators assigned', tone: 'neutral' }
}

export function RecruitmentInterviewsPage() {
  const { hasAny } = usePermissions()
  const canView = hasAny(['CAREER_INTERVIEW_VIEW', 'CAREER_INTERVIEW_ASSIGNED_VIEW', 'CAREER_INTERVIEW_MANAGE'])
  const canAllCampuses = hasAny(['CAREER_RECRUITMENT_MANAGE_ALL_BRANCHES'])
  const canEvalView = hasAny(['CAREER_EVALUATION_VIEW', 'CAREER_EVALUATION_SUBMIT'])
  const canEvalViewOnly = hasAny(['CAREER_EVALUATION_VIEW']) && !hasAny(['CAREER_EVALUATION_SUBMIT'])
  const [scopeChoice, setScopeChoice] = useState<'CURRENT_BRANCH' | 'ALL_CAMPUSES'>('CURRENT_BRANCH')
  const [from, setFrom] = useState(() => new Date(Date.now() - 7 * 86400000).toISOString().slice(0, 10))
  const [to, setTo] = useState(() => new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10))
  const [items, setItems] = useState<InterviewItem[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<unknown>(null)
  const [evalSummaries, setEvalSummaries] = useState<Record<string, EvalSummary>>({})

  useEffect(() => {
    scope.setRecruitmentScope(canAllCampuses ? scopeChoice : 'CURRENT_BRANCH')
    return () => {
      scope.setRecruitmentScope('CURRENT_BRANCH')
    }
  }, [scopeChoice, canAllCampuses])

  const load = useCallback(async () => {
    if (!canView) return
    setLoading(true)
    setError(null)
    try {
      const f = new Date(from + 'T00:00:00Z').toISOString()
      const t = new Date(to + 'T23:59:59.999Z').toISOString()
      const res = await recruitmentApi.listSchoolInterviews({ from: f, to: t })
      setItems(res)
      if (canEvalView) {
        const entries = await Promise.all(
          res.map(async (iv) => {
            try {
              const s = await evaluationApi.summary(iv.id)
              return [iv.id, s] as const
            } catch {
              return [iv.id, undefined] as const
            }
          }),
        )
        const map: Record<string, EvalSummary> = {}
        for (const [id, s] of entries) {
          if (s) map[id] = s
        }
        setEvalSummaries(map)
      } else {
        setEvalSummaries({})
      }
    } catch (e) {
      setError(e)
    } finally {
      setLoading(false)
    }
  }, [canView, from, to, canEvalView])

  useEffect(() => {
    void load()
  }, [load])

  if (!canView) {
    return (
      <div className="space-y-6">
        <PageHeader title="Interview calendar" description="Upcoming and past interviews." />
        <ErrorState error={{ message: "You don't have permission to view interviews." }} />
      </div>
    )
  }

  return (
    <div className="space-y-6">
      <PageHeader title="Interview calendar" description="View upcoming and previous interviews across recruitment (scope-aware)." />
      <Card className="space-y-4 p-5">
        <div className="flex flex-wrap gap-2">
          <Button type="button" size="sm" variant={scopeChoice === 'CURRENT_BRANCH' ? 'primary' : 'secondary'} onClick={() => setScopeChoice('CURRENT_BRANCH')}>
            Current branch
          </Button>
          {canAllCampuses && (
            <Button type="button" size="sm" variant={scopeChoice === 'ALL_CAMPUSES' ? 'primary' : 'secondary'} onClick={() => setScopeChoice('ALL_CAMPUSES')}>
              All campuses
            </Button>
          )}
        </div>
        <div className="grid gap-3 md:grid-cols-3">
          <div>
            <label className="mb-1 block text-xs text-ink-3">From</label>
            <Input type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
          </div>
          <div>
            <label className="mb-1 block text-xs text-ink-3">To</label>
            <Input type="date" value={to} onChange={(e) => setTo(e.target.value)} />
          </div>
          <div className="flex items-end">
            <Button onClick={() => void load()}>Refresh</Button>
          </div>
        </div>
      </Card>
      {error ? <ErrorState error={error} onRetry={() => void load()} /> : null}
      {loading ? (
        <Skeleton className="h-40 w-full" />
      ) : (
        <Card className="overflow-hidden">
          <div className="divide-y divide-line">
            {items.map((iv) => {
              const prog = canEvalView ? evalProgressLabel(evalSummaries[iv.id]) : null
              const summary = evalSummaries[iv.id]
              return (
                <div key={iv.id} className="px-5 py-4 text-sm">
                  <div className="font-medium text-ink">
                    {iv.vacancyTitle || 'Vacancy'} — {iv.applicationCandidateName || 'Candidate'}
                  </div>
                  <div className="text-xs text-ink-3">
                    {iv.mode} · {new Date(iv.scheduledStartAt).toLocaleString()} – {new Date(iv.scheduledEndAt).toLocaleString()} ({iv.timezone})
                  </div>
                  <div className="text-xs text-ink-2">Status: {String(iv.status).replace(/_/g, ' ')}</div>
                  {canEvalView && prog && (
                    <div className="mt-2 rounded-lg border border-line bg-surface-2/40 px-2 py-1.5 text-xs">
                      <span className="font-medium text-ink-2">Evaluation: </span>
                      <span className={prog.tone === 'ok' ? 'text-emerald-700' : prog.tone === 'warn' ? 'text-amber-700' : 'text-ink-3'}>
                        {prog.label}
                      </span>
                      {canEvalViewOnly && summary?.submittedEvaluations && summary.submittedEvaluations.length > 0 && (
                        <span className="ml-2 text-ink-3">(submitted count shown; detailed feedback restricted)</span>
                      )}
                    </div>
                  )}
                </div>
              )
            })}
            {items.length === 0 && <div className="p-5 text-sm text-ink-3">No interviews in range.</div>}
          </div>
        </Card>
      )}
    </div>
  )
}
