import { useState } from 'react'
import { Link } from '@tanstack/react-router'
import { CareersAuthShell } from './careers-auth-shell'
import { careersForgotPassword } from '../careers-api'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/primitives'

export function CareersForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [pending, setPending] = useState(false)

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault()
    setError(null); setMessage(null); setPending(true)
    try {
      const res = await careersForgotPassword(email)
      setMessage(res.message)
    } catch (err: any) {
      setError(err?.message ?? 'Request failed.')
    } finally { setPending(false) }
  }

  return (
    <CareersAuthShell title="Reset your password" subtitle="Enter your email and we will send a reset link if an account exists." footer={<Link to="/careers/login" className="font-medium text-brand hover:underline">Back to sign in</Link>}>
      <form className="space-y-4" onSubmit={onSubmit}>
        <div className="space-y-2"><label htmlFor="email" className="text-sm font-medium text-ink">Email</label><Input id="email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required /></div>
        {error ? <p className="text-sm text-danger">{error}</p> : null}
        {message ? <p className="text-sm text-success">{message}</p> : null}
        <Button type="submit" className="w-full" disabled={pending}>{pending ? 'Sending...' : 'Send reset link'}</Button>
      </form>
    </CareersAuthShell>
  )
}


