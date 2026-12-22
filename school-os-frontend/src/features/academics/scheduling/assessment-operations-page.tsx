import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Download, Plus } from 'lucide-react'
import { useRun } from '@/features/shared/actions'
import {
  downloadAssessmentCsv, getAssessmentIncidents, getAssessmentOperationsSummary,
  getAssessmentQuestionAnalytics, recordAssessmentIncident,
} from '@/lib/api/assessment-operations'
import { useListAssessments, listAssessmentSessions } from '@/lib/api/generated/endpoints/assessment-controller/assessment-controller'
import { Button } from '@/components/ui/button'
import { Badge, Card, Field, Input } from '@/components/ui/primitives'
import { Select } from '@/components/ui/controls'
import { EmptyState, ErrorState, PageHeader } from '@/components/ui/states'

const incidentTypes = [
  'SUSPECTED_CHEATING', 'IDENTITY_VERIFICATION', 'TECHNICAL_COMPUTER',
  'CONNECTIVITY', 'DISRUPTIVE_BEHAVIOUR', 'MEDICAL_EMERGENCY',
]

export function AssessmentOperationsPage() {
  const run = useRun()
  const [assessmentId, setAssessmentId] = useState('')
  const [sessionId, setSessionId] = useState('')
  const [incidentType, setIncidentType] = useState('')
  const [observedFacts, setObservedFacts] = useState('')
  const [allegation, setAllegation] = useState('')

  const assessments = useListAssessments({})
  const sessions = useQuery({
    queryKey: ['assessment-operations-sessions', assessmentId],
    queryFn: () => listAssessmentSessions(assessmentId),
    enabled: !!assessmentId,
  })
  const summary = useQuery({
    queryKey: ['assessment-operations-summary', assessmentId, sessionId],
    queryFn: () => getAssessmentOperationsSummary(assessmentId, sessionId),
    enabled: !!assessmentId && !!sessionId,
    refetchInterval: 15_000,
  })
  const analytics = useQuery({
    queryKey: ['assessment-operations-question-analytics', assessmentId, sessionId],
    queryFn: () => getAssessmentQuestionAnalytics(assessmentId, sessionId),
    enabled: !!assessmentId && !!sessionId,
  })
  const incidents = useQuery({
    queryKey: ['assessment-operations-incidents', assessmentId, sessionId],
    queryFn: () => getAssessmentIncidents(assessmentId, sessionId),
    enabled: !!assessmentId && !!sessionId,
  })

  const reportIncident = async () => {
    if (!incidentType || !observedFacts.trim()) return
    await run(async () => {
      await recordAssessmentIncident(assessmentId, sessionId, {
        incidentType,
        observedFacts: observedFacts.trim(),
        allegation: allegation.trim() || undefined,
      })
      setIncidentType('')
      setObservedFacts('')
      setAllegation('')
      await incidents.refetch()
    }, 'Assessment incident recorded.')
  }

  return (
    <>
      <PageHeader
        title="Assessment operations"
        description="Live completion, question analytics, attendance exceptions and incident records for assigned sittings."
        actions={assessmentId && sessionId
          ? <Button variant="secondary" onClick={() => void downloadAssessmentCsv(assessmentId, sessionId)}>
              <Download className="h-4 w-4" aria-hidden />Export CSV
            </Button>
          : undefined}
      />
      <Card className="mb-5 p-4">
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id="operations-assessment" label="Assessment">
            {(a) => <Select {...a} value={assessmentId} onChange={(event) => { setAssessmentId(event.target.value); setSessionId('') }}>
              <option value="">Choose an assessment</option>
              {(assessments.data ?? []).map((assessment) => <option key={assessment.id} value={assessment.id}>{assessment.name}</option>)}
            </Select>}
          </Field>
          <Field id="operations-session" label="Sitting">
            {(a) => <Select {...a} value={sessionId} onChange={(event) => setSessionId(event.target.value)} disabled={!assessmentId}>
              <option value="">Choose a sitting</option>
              {(sessions.data ?? []).map((session) => <option key={session.id} value={session.id}>
                {session.assessmentDate} · {session.startTime?.slice(0, 5)} · {session.subjectName ?? 'Session'}
              </option>)}
            </Select>}
          </Field>
        </div>
      </Card>

      {!sessionId
        ? <EmptyState title="Choose a sitting" description="Select an assessment and sitting to view live operations." />
        : (
          <>
            {summary.isError ? <ErrorState error={summary.error} onRetry={() => summary.refetch()} /> : null}
            {summary.data && (
              <div className="mb-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
                {[
                  ['Candidates', summary.data.candidateCount],
                  ['Checked in', summary.data.checkedInCount],
                  ['In progress', summary.data.inProgressCount],
                  ['Submitted', summary.data.submittedCount],
                  ['Absent', summary.data.absentCount],
                  ['Incidents', summary.data.incidentCount],
                  ['Open incidents', summary.data.openIncidentCount],
                ].map(([label, value]) => (
                  <Card key={String(label)} className="p-4">
                    <p className="text-xs font-medium uppercase tracking-wide text-ink-3">{label}</p>
                    <p className="mt-1 text-2xl font-semibold tabular-nums text-ink">{value}</p>
                  </Card>
                ))}
              </div>
            )}

            <Card className="mb-5 p-4">
              <h2 className="mb-3 font-semibold text-ink">Question performance</h2>
              {analytics.isError ? <ErrorState error={analytics.error} onRetry={() => analytics.refetch()} />
                : (analytics.data ?? []).length === 0 ? <EmptyState title="No submitted question marks" description="Question statistics appear after submitted attempts are marked." />
                  : <div className="divide-y divide-line">
                    {(analytics.data ?? []).map((row) => (
                      <div key={row.questionNumber} className="grid gap-2 py-3 sm:grid-cols-[5rem_1fr_8rem_8rem]">
                        <p className="font-medium text-ink">Q{row.questionNumber}</p>
                        <p className="text-sm text-ink-2">{row.percentageCorrect}% average score</p>
                        <Badge tone="neutral">{row.autoMarkedCount} auto</Badge>
                        <Badge tone={row.manualReviewCount > 0 ? 'warn' : 'ok'}>{row.manualReviewCount} manual review</Badge>
                      </div>
                    ))}
                  </div>}
            </Card>

            <Card className="mb-5 p-4">
              <h2 className="mb-3 font-semibold text-ink">Record incident</h2>
              <div className="grid gap-3 sm:grid-cols-2">
                <Field id="incident-type" label="Incident type" required>
                  {(a) => <Select {...a} value={incidentType} onChange={(event) => setIncidentType(event.target.value)}>
                    <option value="">Choose a type</option>
                    {incidentTypes.map((type) => <option key={type} value={type}>{type.replaceAll('_', ' ').toLowerCase()}</option>)}
                  </Select>}
                </Field>
                <Field id="incident-allegation" label="Allegation" hint="Optional. Keep allegations separate from facts.">
                  {(a) => <Input {...a} value={allegation} onChange={(event) => setAllegation(event.target.value)} maxLength={2000} />}
                </Field>
              </div>
              <div className="mt-3">
                <Field id="incident-facts" label="Observed facts" required>
                  {(a) => <Input {...a} value={observedFacts} onChange={(event) => setObservedFacts(event.target.value)} maxLength={5000} />}
                </Field>
              </div>
              <Button className="mt-3" disabled={!incidentType || !observedFacts.trim()} onClick={() => void reportIncident}>
                <Plus className="h-4 w-4" aria-hidden />Record incident
              </Button>
            </Card>

            <Card className="p-4">
              <h2 className="mb-3 font-semibold text-ink">Incident register</h2>
              {incidents.isError ? <ErrorState error={incidents.error} onRetry={() => incidents.refetch()} />
                : (incidents.data ?? []).length === 0 ? <EmptyState title="No incidents" description="No incidents have been recorded for this sitting." />
                  : <div className="divide-y divide-line">
                    {(incidents.data ?? []).map((incident) => (
                      <div key={incident.id} className="py-3">
                        <div className="flex items-center justify-between gap-3">
                          <p className="font-medium text-ink">{incident.incidentType.replaceAll('_', ' ').toLowerCase()
                            .replace(/^\w/, (char) => char.toUpperCase())}</p>
                          <Badge tone={incident.status === 'OPEN' ? 'danger' : incident.status === 'RESOLVED' ? 'ok' : 'warn'}>{incident.status}</Badge>
                        </div>
                        <p className="mt-1 text-sm text-ink-2">{incident.observedFacts}</p>
                        {incident.outcome && <p className="mt-1 text-sm text-ink-3">Outcome: {incident.outcome}</p>}
                      </div>
                    ))}
                  </div>}
            </Card>
          </>
        )}
    </>
  )
}
