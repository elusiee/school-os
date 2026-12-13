import { useState } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import { CareersAuthShell } from './careers-auth-shell'
import { useCareersAuth } from '../careers-auth-store'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/primitives'

export function CareersLoginPage() {
  const navigate = useNavigate()
  const login = useCareersAuth((s) => s.login)
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [pending, setPending] = useState(false)

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault()
    setError(null)
    setPending(true)
    try {
      await login(email, password)
      await navigate({ to: '/careers/me/applications' })
    } catch (err: any) {
      setError(err?.message ?? 'Sign in failed.')
    } finally {
      setPending(false)
    }
  }

  return (
    <CareersAuthShell
      title="Sign in to Careers"
      subtitle="Use your Careers account to apply for roles and track your applications."
      footer={<>Don&apos;t have an account? <Link to="/careers/register" className="font-medium text-brand hover:underline">Create one</Link></>}
    >
      <form className="space-y-4" onSubmit={onSubmit}>
        <div className="space-y-2">
          <label htmlFor="careers-email" className="text-sm font-medium text-ink">Email</label>
          <Input id="careers-email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required autoComplete="email" />
        </div>
        <div className="space-y-2">
          <div className="flex items-center justify-between">
            <label htmlFor="careers-password" className="text-sm font-medium text-ink">Password</label>
            <Link to="/careers/forgot-password" className="text-sm text-brand hover:underline">Forgot password?</Link>
          </div>
          <Input id="careers-password" type="password" value={password} onChange={(e) => setPassword(e.target.value)} required autoComplete="current-password" />
        </div>
        {error ? <p className="text-sm text-danger">{error}</p> : null}
        <Button type="submit" className="w-full" disabled={pending}>{pending ? 'Signing in...' : 'Sign in'}</Button>
      </form>
    </CareersAuthShell>
  )
}


