import { readFileSync, writeFileSync } from 'fs';
const p = 'src/features/careers/recruitment/recruitment-applications-page.tsx';
let s = readFileSync(p, 'utf8');
const start = s.indexOf('              {canInterviewView && (');
const endMarker = '\n              )}\n\n              {canManage && (';
const end = s.indexOf(endMarker, start);
if (start < 0 || end < 0) {
  console.error('not found', start, end);
  process.exit(1);
}
const replacement =               {canInterviewView && (
                <div className="space-y-3 rounded-xl border border-line p-4">
                  <div className="text-sm font-medium text-ink">Interviews</div>
                  <div className="space-y-3">
                    {interviews.map((iv) => {
                      const summary = evalSummaries[iv.id];
                      const tplPick = evalAssignPick[iv.id] || '';
                      const draftMap = evalDraft[iv.id] || {};
                      const overall = evalOverall[iv.id] || '';
                      const assignedVersionId = summary?.myEvaluation?.templateVersionId;
                      let criteriaForDraft = [];
                      if (assignedVersionId) {
                        for (const t of evalTemplates) {
                          const v = (t.versions || []).find((x) => x.id === assignedVersionId);
                          if (v) { criteriaForDraft = v.criteria || []; break; }
                        }
                      }
                      if (criteriaForDraft.length === 0 && summary?.myEvaluation?.scores?.length) {
                        criteriaForDraft = summary.myEvaluation.scores.map((s2) => ({ id: s2.criterionId, label: s2.criterionLabel, required: s2.required, weight: s2.weight }));
                      }
                      return (
                        <div key={iv.id} className="space-y-3 rounded-lg border border-line bg-surface-2/40 px-3 py-3 text-sm">
                          <div className="font-medium text-ink">{iv.mode} · {new Date(iv.scheduledStartAt).toLocaleString()} ({iv.timezone})</div>
                          <div className="text-xs text-ink-3">Status: {String(iv.status).replace(/_/g, ' ')}</div>
                          {iv.location ? <div className="text-xs text-ink-2">Location: {iv.location}</div> : null}
                          {iv.meetingUrl ? <div className="text-xs text-ink-2">Link: {iv.meetingUrl}</div> : null}
                          {iv.instructionsForCandidate ? <div className="mt-1 text-xs text-ink-2">Candidate notes: {iv.instructionsForCandidate}</div> : null}
                          {canInterviewManage && (
                            <div className="mt-2 flex flex-wrap gap-2">
                              {['DRAFT', 'SCHEDULED', 'INVITATION_SENT', 'CONFIRMED'].includes(iv.status) && (
                                <Button size="sm" variant="secondary" disabled={interviewBusy} onClick={() => void sendInvite(iv.id)}>Send invite</Button>
                              )}
                              {!['CANCELLED', 'COMPLETED', 'CANDIDATE_ABSENT', 'INTERVIEWER_ABSENT', 'RESCHEDULED'].includes(iv.status) && (
                                <>
                                  <Button size="sm" variant="secondary" disabled={interviewBusy} onClick={() => void cancelInterview(iv.id)}>Cancel</Button>
                                  <Button size="sm" variant="secondary" disabled={interviewBusy} onClick={() => void completeInterview(iv.id, 'COMPLETED')}>Mark completed</Button>
                                  <Button size="sm" variant="secondary" disabled={interviewBusy} onClick={() => void completeInterview(iv.id, 'CANDIDATE_ABSENT')}>Candidate absent</Button>
                                  <Button size="sm" variant="secondary" disabled={interviewBusy} onClick={() => void completeInterview(iv.id, 'INTERVIEWER_ABSENT')}>Interviewer absent</Button>
                                </>
                              )}
                            </div>
                          )}
                          <div className="space-y-2 border-t border-line pt-3">
                            <div className="text-xs font-medium uppercase tracking-wide text-ink-2">Evaluation</div>
                            {canEvalTemplateManage && (
                              <div className="space-y-2">
                                <div className="text-xs text-ink-3">Assign a template version (assignment locks after any evaluation exists).</div>
                                <div className="flex flex-wrap items-center gap-2">
                                  <select
                                    className="h-9 min-w-[220px] rounded-lg border border-line bg-surface px-2 text-xs text-ink"
                                    value={tplPick}
                                    onChange={(e) => setEvalAssignPick((p) => ({ ...p, [iv.id]: e.target.value }))}
                                  >
                                    <option value="">Select version…</option>
                                    {evalTemplates.flatMap((t) => (t.versions || []).map((v) => (
                                      <option key={v.id} value={v.id}>{t.name} v{v.versionNumber} ({v.status})</option>
                                    )))}
                                  </select>
                                  <Button size="sm" variant="secondary" disabled={evalBusy || !tplPick} onClick={() => void assignEvalTemplate(iv.id)}>Assign</Button>
                                </div>
                              </div>
                            )}
                            {summary && (
                              <div className="text-xs text-ink-2">
                                Evaluators assigned: {summary.assignedCount} · Submitted (eligible): {summary.submittedCount}
                              </div>
                            )}
                            {summary?.submittedEvaluations && summary.submittedEvaluations.length > 0 && (
                              <div className="space-y-1">
                                <div className="text-xs font-medium text-ink-2">Submitted evaluations (summary)</div>
                                {summary.submittedEvaluations.map((se) => (
                                  <div key={se.id} className="rounded border border-line bg-surface px-2 py-1 text-xs text-ink-2">
                                    Overall: {se.overallScoreComputed ?? '—'} ({se.overallScoreMethod || '—'}) · {se.submittedAt ? new Date(se.submittedAt).toLocaleString() : ''}
                                  </div>
                                ))}
                              </div>
                            )}
                            {canEvalSubmit && summary && (
                              <div className="space-y-2 rounded-lg border border-line bg-surface p-2">
                                <div className="text-xs font-medium text-ink">My evaluation {summary.myEvaluation?.status === 'SUBMITTED' ? '(submitted, read-only)' : '(draft)'}</div>
                                {!summary.myEvaluation && <div className="text-xs text-ink-3">No draft yet. A manager must assign a template version first.</div>}
                                {summary.myEvaluation && criteriaForDraft.length === 0 && <div className="text-xs text-ink-3">No criteria loaded for this template version.</div>}
                                {summary.myEvaluation && criteriaForDraft.map((c) => (
                                  <div key={c.id} className="grid gap-1 md:grid-cols-2">
                                    <label className="text-xs text-ink-2">{c.label}{c.required ? ' *' : ''}</label>
                                    <Input
                                      type="number"
                                      className="h-8 text-xs"
                                      disabled={summary.myEvaluation?.status === 'SUBMITTED' || evalBusy}
                                      value={draftMap[c.id]?.score ?? ''}
                                      onChange={(e) => setEvalDraft((d) => ({ ...d, [iv.id]: { ...(d[iv.id] || {}), [c.id]: { score: e.target.value, comment: d[iv.id]?.[c.id]?.comment || '' } } }))}
                                    />
                                    <Textarea
                                      rows={1}
                                      className="text-xs md:col-span-2"
                                      placeholder="Comment (optional)"
                                      disabled={summary.myEvaluation?.status === 'SUBMITTED' || evalBusy}
                                      value={draftMap[c.id]?.comment ?? ''}
                                      onChange={(e) => setEvalDraft((d) => ({ ...d, [iv.id]: { ...(d[iv.id] || {}), [c.id]: { score: d[iv.id]?.[c.id]?.score || '', comment: e.target.value } } }))}
                                    />
                                  </div>
                                ))}
                                {summary.myEvaluation && summary.myEvaluation.status !== 'SUBMITTED' && (
                                  <>
                                    <div className="flex flex-wrap gap-2">
                                      <Button size="sm" variant="secondary" disabled={evalBusy} onClick={() => initEvalDraftFromSummary(iv.id, summary)}>Load from saved</Button>
                                      <Button size="sm" variant="secondary" disabled={evalBusy} onClick={() => void saveEvalDraft(iv.id)}>Save draft</Button>
                                    </div>
                                    <Field label="Overall comment (required to submit)">
                                      <Textarea rows={2} value={overall} onChange={(e) => setEvalOverall((o) => ({ ...o, [iv.id]: e.target.value }))} />
                                    </Field>
                                    <Button size="sm" disabled={evalBusy} onClick={() => void submitEval(iv.id)}>Submit evaluation</Button>
                                    <div className="text-[11px] text-ink-3">Submitting is final; changes are not allowed after submission.</div>
                                  </>
                                )}
                              </div>
                            )}
                            {!canEvalSubmit && canEvalView && !summary && <div className="text-xs text-ink-3">Evaluation summary not loaded.</div>}
                          </div>
                        </div>
                      );
                    })}
                    {interviews.length === 0 && <div className="text-sm text-ink-3">No interviews scheduled.</div>}
                  </div>
                  {canInterviewManage && (
                    <div className="grid gap-2 border-t border-line pt-3 md:grid-cols-2">
                      <select className="h-10 rounded-lg border border-line bg-surface px-3 text-sm text-ink" value={intMode} onChange={(e) => setIntMode(e.target.value)}>
                        <option value="PHYSICAL">Physical</option>
                        <option value="PHONE">Phone</option>
                        <option value="ONLINE">Online</option>
                      </select>
                      <Input placeholder="Timezone (e.g. Africa/Lagos)" value={intTz} onChange={(e) => setIntTz(e.target.value)} />
                      <Input type="datetime-local" value={intStart} onChange={(e) => setIntStart(e.target.value)} aria-label="Start" />
                      <Input type="datetime-local" value={intEnd} onChange={(e) => setIntEnd(e.target.value)} aria-label="End" />
                      <Input placeholder="Location" value={intLocation} onChange={(e) => setIntLocation(e.target.value)} />
                      <Input placeholder="Meeting URL" value={intMeetingUrl} onChange={(e) => setIntMeetingUrl(e.target.value)} />
                      <Input placeholder="Meeting details" value={intMeetingDetails} onChange={(e) => setIntMeetingDetails(e.target.value)} className="md:col-span-2" />
                      <Textarea rows={2} placeholder="Candidate instructions" value={intInstructions} onChange={(e) => setIntInstructions(e.target.value)} className="md:col-span-2" />
                      <Textarea rows={2} placeholder="Internal notes (not shown to candidate)" value={intInternalNotes} onChange={(e) => setIntInternalNotes(e.target.value)} className="md:col-span-2" />
                      <Input placeholder="Interviewer user UUIDs (comma-separated)" value={intInterviewers} onChange={(e) => setIntInterviewers(e.target.value)} className="md:col-span-2" />
                      <div className="md:col-span-2 flex justify-end">
                        <Button disabled={interviewBusy} onClick={() => void createInterview()}>Create interview</Button>
                      </div>
                    </div>
                  )}
                </div>
              );
s = s.slice(0, start) + replacement + s.slice(end);
writeFileSync(p, s);
console.log('done');
