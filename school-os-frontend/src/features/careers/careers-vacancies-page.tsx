import { useEffect, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { Search } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/primitives'
import { careersPublicApi, type PublicVacancy } from './careers-public-api'
import { CareersPortalShell } from './careers-portal-shell'

export function CareersVacanciesPage() {
  const [q, setQ] = useState('')
  const [category, setCategory] = useState('')
  const [location, setLocation] = useState('')
  const [employmentType, setEmploymentType] = useState('')
  const [items, setItems] = useState<PublicVacancy[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const load = async () => {
    setLoading(true)
    setError(null)
    try {
      const res = await careersPublicApi.listVacancies({
        q: q || undefined,
        category: category || undefined,
        location: location || undefined,
        employmentType: employmentType || undefined,
        page: 0,
        size: 20,
      })
      setItems(res.items)
    } catch (e: unknown) {
      const err = e as { response?: { data?: { detail?: string } }; message?: string }
      setError(err?.response?.data?.detail || err?.message || 'Could not load vacancies.')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    void load()
  }, [])

  return (
    <CareersPortalShell
      title="Open vacancies"
      subtitle="Find teaching and non-teaching roles at schools using School OS."
    >
      <div className="mb-6 grid gap-3 rounded-xl border border-line bg-surface p-4 sm:grid-cols-2 lg:grid-cols-5">
        <Input
          className="sm:col-span-2 lg:col-span-2"
          placeholder="Search title, school, keyword"
          value={q}
          onChange={(e) => setQ(e.target.value)}
        />
        <Input placeholder="Category" value={category} onChange={(e) => setCategory(e.target.value)} />
        <Input placeholder="Location" value={location} onChange={(e) => setLocation(e.target.value)} />
        <div className="flex gap-2 sm:col-span-2 lg:col-span-1">
          <Input
            className="min-w-0 flex-1"
            placeholder="Type (e.g. FULL_TIME)"
            value={employmentType}
            onChange={(e) => setEmploymentType(e.target.value)}
          />
          <Button type="button" onClick={() => void load()} className="shrink-0">
            <Search className="h-4 w-4 sm:mr-2" />
            <span className="hidden sm:inline">Search</span>
          </Button>
        </div>
      </div>

      {loading && <div className="rounded-xl border border-line bg-surface p-6 text-sm text-ink-2">Loading vacancies…</div>}
      {error && <div className="rounded-xl border border-danger/30 bg-danger/5 p-4 text-sm text-danger">{error}</div>}
      {!loading && !error && items.length === 0 && (
        <div className="rounded-xl border border-line bg-surface p-8 text-center text-sm text-ink-2">
          No open vacancies found. Try different filters or check back later.
        </div>
      )}

      <div className="space-y-4">
        {items.map((v) => (
          <Link
            key={v.id}
            to="/careers/vacancies/$vacancyId"
            params={{ vacancyId: v.id }}
            className="block rounded-xl border border-line bg-surface p-5 transition-colors hover:bg-surface-2"
          >
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div className="min-w-0">
                <h2 className="text-lg font-semibold text-ink">{v.title}</h2>
                <p className="mt-1 text-sm text-ink-2">
                  {v.schoolName || 'School'}
                  {v.branchName ? ` • ${v.branchName}` : ''}
                  {v.location ? ` • ${v.location}` : ''}
                </p>
              </div>
              <div className="text-xs text-ink-3">
                {v.employmentType}
                {v.workMode ? ` • ${v.workMode}` : ''}
              </div>
            </div>
            {v.summary && <p className="mt-3 text-sm text-ink-2">{v.summary}</p>}
            <div className="mt-3 flex flex-wrap gap-2 text-xs">
              {v.jobCategory && (
                <span className="rounded-full bg-surface-2 px-2.5 py-1 text-ink-2">{v.jobCategory}</span>
              )}
              {v.department && (
                <span className="rounded-full bg-surface-2 px-2.5 py-1 text-ink-2">{v.department}</span>
              )}
              {v.closesAt && (
                <span className="rounded-full bg-surface-2 px-2.5 py-1 text-ink-2">
                  Closes: {new Date(v.closesAt).toLocaleDateString()}
                </span>
              )}
            </div>
          </Link>
        ))}
      </div>
    </CareersPortalShell>
  )
}
