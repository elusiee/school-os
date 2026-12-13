import { useState } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import axios from 'axios'
import { School, X } from 'lucide-react'
import { config } from '@/lib/config'
import { Button } from '@/components/ui/button'
import { Field, Input } from '@/components/ui/primitives'
import { AuthLayout } from './login-page'
import { forgetSchool, parseSchoolAddress, readRecentSchools, schoolDisplayName } from './school-address'

/**
 * The front door. Nobody is assumed to belong to any particular school: people say which school they are
 * signing in to (or pick one this browser has used before), and the address is filled in for them.
 */
export function SchoolPicker() {
  const navigate = useNavigate()
  const [value, setValue] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [checking, setChecking] = useState(false)
  const [recent, setRecent] = useState(readRecentSchools)
  const open = (slug: string) => navigate({ to: `/${slug}/login` as never })
  const parsedAddress = parseSchoolAddress(value)

  const submit = async () => {
    const slug = parsedAddress
    if (!slug) { setError("Enter your school's name."); return }
    setError(null); setChecking(true)
    let missing = false
    try {
      await axios.get(`${config.apiBaseUrl}/api/v1/public/schools/resolve`, { params: { schoolSlug: slug }, timeout: 10_000 })
    } catch (e) {
      missing = axios.isAxiosError(e) && (e.response?.status === 404 || e.response?.status === 400)
    }
    setChecking(false)
    if (missing) { setError(`We couldn't find a school at "${slug}". Check the name or link, or ask your school administrator.`); return }
    void open(slug)
  }

  return (
    <AuthLayout title="Find your school" subtitle="Tell us which school you are signing in to.">
      <form noValidate className="space-y-4" onSubmit={(e) => { e.preventDefault(); void submit() }}>
        <Field id="school" label="School Name" required error={error ?? undefined}
          hint="Type your school name, or paste your school's sign-in link.">
          {(a) => <Input {...a} value={value} onChange={(e) => { setValue(e.target.value); setError(null) }} autoFocus autoCapitalize="none" autoCorrect="off" spellCheck={false} placeholder="e.g. St. Mary's College" />}
        </Field>
        {parsedAddress && (
          <p className="text-sm text-ink-2">
            School address: <span className="font-mono font-medium text-ink">{parsedAddress}</span>
          </p>
        )}
        <Button type="submit" className="w-full" loading={checking}>Continue</Button>
      </form>
      {recent.length > 0 && (
        <section className="mt-8" aria-label="Schools you have used">
          <h2 className="text-sm font-medium text-ink-2">Schools you have used on this device</h2>
          <ul className="mt-2 space-y-2">
            {recent.map((slug) => (
              <li key={slug} className="flex items-center gap-2">
                <button type="button" onClick={() => void open(slug)} className="flex min-w-0 flex-1 items-center gap-3 rounded-lg border border-line px-3 py-2.5 text-left hover:bg-surface-2">
                  <School className="h-4 w-4 shrink-0 text-ink-3" aria-hidden />
                  <span className="min-w-0"><span className="block truncate text-sm font-medium text-ink">{schoolDisplayName(slug)}</span><span className="block truncate font-mono text-xs text-ink-3">{slug}</span></span>
                </button>
                <button type="button" aria-label={`Forget ${slug}`} onClick={() => { forgetSchool(slug); setRecent(readRecentSchools()) }} className="rounded-md p-2 text-ink-3 hover:bg-surface-2 hover:text-ink"><X className="h-4 w-4" aria-hidden /></button>
              </li>
            ))}
          </ul>
        </section>
      )}
      <p className="mt-8 text-center text-sm text-ink-2">New school? <Link to={'/register' as never} className="font-medium text-brand hover:underline">Register it</Link></p>
    </AuthLayout>
  )
}
