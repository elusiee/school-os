import { useEffect, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { ArrowLeft, Building2, MapPin } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input, Textarea } from '@/components/ui/primitives'
import { careersPublicApi, type PublicVacancy } from './careers-public-api'
import { careersApplicationsApi } from './careers-applications-api'
import { careersListDocuments, type CareerCandidateDocument } from './careers-api'
import { useCareersAuth } from './careers-auth-store'
import { CareersPortalShell } from './careers-portal-shell'

export function CareersVacancyDetailPage({ vacancyId }: { vacancyId: string }) {
  const [vacancy, setVacancy] = useState<PublicVacancy | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [coverLetter, setCoverLetter] = useState('')
  const [phone, setPhone] = useState('')
  const [reusableDocs, setReusableDocs] = useState<CareerCandidateDocument[]>([])
  const [reusableDocsLoading, setReusableDocsLoading] = useState(false)
  const [selectedProfileDocId, setSelectedProfileDocId] = useState('')
  const [applyState, setApplyState] = useState<{ kind: 'idle' | 'submitting' | 'success' | 'error'; message?: string }>({ kind: 'idle' })
  const { accessToken, candidate } = useCareersAuth()

  useEffect(() => {
    (async () => {
      setLoading(true); setError(null)
      try { setVacancy(await careersPublicApi.getVacancy(vacancyId)) }
      catch (e: any) { setError(e?.response?.data?.detail || e?.message || 'Vacancy not found.') }
      finally { setLoading(false) }
    })()
  }, [vacancyId])

  useEffect(() => {
    if (!accessToken) {
      setReusableDocs([])
      setSelectedProfileDocId('')
      return
    }
    setReusableDocsLoading(true)
    careersListDocuments(accessToken)
      .then((docs) => setReusableDocs(docs))
      .catch(() => setReusableDocs([]))
      .finally(() => setReusableDocsLoading(false))
  }, [accessToken])

  const submit = async () => {
    setApplyState({ kind: 'submitting' })
    try {
      await careersApplicationsApi.submit({
        vacancyId,
        coverLetter: coverLetter || undefined,
        phone: phone || undefined,
        profileDocumentId: selectedProfileDocId || undefined,
      })
      setApplyState({ kind: 'success', message: 'Application submitted successfully.' })
    } catch (e: any) {
      setApplyState({ kind: 'error', message: e?.response?.data?.detail || e?.message || 'Could not submit application.' })
    }
  }

  if (loading) {
    return (
      <CareersPortalShell title="Vacancy" subtitle="Loading vacancy details...">
        <div className="rounded-xl border border-line bg-surface p-6 text-sm text-ink-2">Loading vacancy...</div>
      </CareersPortalShell>
    )
  }

  if (error || !vacancy) {
    return (
      <CareersPortalShell title="Vacancy not found" subtitle="The vacancy may be closed or unavailable.">
        <div className="rounded-xl border border-danger/30 bg-danger/5 p-4 text-sm text-danger">{error || 'Vacancy not found.'}</div>
        <div className="mt-4">
          <Button asChild variant="secondary"><Link to="/careers/vacancies"><ArrowLeft className="mr-2 h-4 w-4" />Back to vacancies</Link></Button>
        </div>
      </CareersPortalShell>
    )
  }

  return (
    <CareersPortalShell
      title={vacancy.title}
      subtitle={`${vacancy.schoolName || 'School'}${vacancy.branchName ? ` • ${vacancy.branchName}` : ''}`}
      actions={<Button asChild variant="secondary" size="sm"><Link to="/careers/vacancies"><ArrowLeft className="mr-2 h-4 w-4" />All vacancies</Link></Button>}
    >
      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(280px,340px)]">
        <div className="min-w-0 space-y-6">
          <div className="rounded-xl border border-line bg-surface p-4 sm:p-6">
            <div className="flex flex-wrap gap-2 text-xs">
              {vacancy.jobCategory && <span className="rounded-full bg-surface-2 px-2.5 py-1 text-ink-2">{vacancy.jobCategory}</span>}
              <span className="rounded-full bg-surface-2 px-2.5 py-1 text-ink-2">{vacancy.employmentType}</span>
              {vacancy.workMode && <span className="rounded-full bg-surface-2 px-2.5 py-1 text-ink-2">{vacancy.workMode}</span>}
              {vacancy.department && <span className="rounded-full bg-surface-2 px-2.5 py-1 text-ink-2">{vacancy.department}</span>}
              {vacancy.closesAt && <span className="rounded-full bg-amber-50 px-2.5 py-1 text-amber-700 dark:bg-amber-950/30 dark:text-amber-300">Closes {new Date(vacancy.closesAt).toLocaleDateString()}</span>}
            </div>

            <div className="mt-4 flex flex-wrap gap-4 text-sm text-ink-2">
              <span className="inline-flex items-center gap-1.5"><Building2 className="h-4 w-4 text-ink-3" />{vacancy.schoolName || 'School'}</span>
              {vacancy.location && <span className="inline-flex items-center gap-1.5"><MapPin className="h-4 w-4 text-ink-3" />{vacancy.location}</span>}
            </div>

            {vacancy.summary && <p className="mt-5 text-sm text-ink">{vacancy.summary}</p>}

            <div className="mt-6 space-y-6">
              <section>
                <h2 className="text-sm font-semibold text-ink">Description</h2>
                <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-ink-2">{vacancy.description}</p>
              </section>
              {vacancy.responsibilities && (
                <section>
                  <h2 className="text-sm font-semibold text-ink">Responsibilities</h2>
                  <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-ink-2">{vacancy.responsibilities}</p>
                </section>
              )}
              {vacancy.requirements && (
                <section>
                  <h2 className="text-sm font-semibold text-ink">Requirements</h2>
                  <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-ink-2">{vacancy.requirements}</p>
                </section>
              )}
            </div>
          </div>
        </div>

        <div className="rounded-xl border border-line bg-surface p-4 sm:p-6">
          <h2 className="text-lg font-semibold text-ink">Apply for this role</h2>
          {!accessToken ? (
            <div className="mt-3">
              <p className="text-sm text-ink-2">You need a Careers account to apply. School login is not used for Careers applications.</p>
              <div className="mt-5 flex flex-col gap-2">
                <Button asChild><Link to="/careers/login">Sign in</Link></Button>
                <Button asChild variant="secondary"><Link to="/careers/register">Create account</Link></Button>
              </div>
            </div>
          ) : (
            <div className="mt-4 space-y-4">
              <p className="text-sm text-ink-2">Applying as <span className="font-medium text-ink">{candidate?.firstName} {candidate?.lastName}</span> ({candidate?.email}).</p>
              <label className="block text-sm">
                <span className="mb-1.5 block font-medium text-ink">Phone (optional)</span>
                <Input value={phone} onChange={e => setPhone(e.target.value)} placeholder="Phone number" />
              </label>
              <label className="block text-sm">
                <span className="mb-1.5 block font-medium text-ink">Cover letter / note (optional)</span>
                <Textarea rows={6} value={coverLetter} onChange={e => setCoverLetter(e.target.value)} placeholder="Tell the school why you are a good fit..." />
              </label>
              <div className="block text-sm">
                <div className="mb-1.5 block font-medium text-ink">Attach reusable CV/document (optional)</div>
                {reusableDocsLoading ? (
                  <div className="text-xs text-ink-3">Loading your documents…</div>
                ) : reusableDocs.length === 0 ? (
                  <div className="rounded-lg border border-line bg-surface-2/50 p-3 text-xs text-ink-2">
                    No reusable documents yet.{' '}
                    <Link to="/careers/me/profile" className="text-brand underline">Upload one in your profile</Link>, then come back to apply with it.
                  </div>
                ) : (
                  <select
                    className="h-10 w-full rounded-lg border border-line bg-surface px-3 text-sm text-ink"
                    value={selectedProfileDocId}
                    onChange={(e) => setSelectedProfileDocId(e.target.value)}
                    aria-label="Select reusable document"
                  >
                    <option value="">Do not attach a reusable document</option>
                    {reusableDocs.map((d) => (
                      <option key={d.id} value={d.id}>{d.originalFileName} ({d.documentType})</option>
                    ))}
                  </select>
                )}
              </div>
              {applyState.kind === 'error' && <div className="rounded-lg border border-danger/30 bg-danger/5 p-3 text-sm text-danger">{applyState.message}</div>}
              {applyState.kind === 'success' ? (
                <div className="rounded-lg border border-green-200 bg-green-50 p-3 text-sm text-green-800 dark:border-green-900/40 dark:bg-green-950/20 dark:text-green-300">
                  <p>{applyState.message}</p>
                  <Link to="/careers/me/applications" className="mt-2 inline-block font-medium underline">View my applications</Link>
                </div>
              ) : (
                <Button className="w-full sm:w-auto sm:min-w-[220px]" disabled={applyState.kind === 'submitting'} onClick={() => void submit()}>
                  {applyState.kind === 'submitting' ? 'Submitting…' : 'Submit application'}
                </Button>
              )}
            </div>
          )}
        </div>
      </div>
    </CareersPortalShell>
  )
}
