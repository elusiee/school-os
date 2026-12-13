import { useState } from 'react'
import { Link } from '@tanstack/react-router'
import { CareersAuthShell } from './careers-auth-shell'
import { careersResetPassword } from '../careers-api'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/primitives'

export function CareersResetPasswordPage({ token }: { token?: string }) {
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState('')
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [pending, setPending] = useState(false)

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault()
    if (!token) { setError('Missing reset token. Use the link from your email.'); return }
    if (password !== confirm) { setError('Passwords do not match.'); return }
    setError(null); setMessage(null); setPending(true)
    try {
      const res = await careersResetPassword({ token, newPassword: password })
      setMessage(res.message)
    } catch (err: any) {
      setError(err?.message ?? 'Reset failed.')
    } finally { setPending(false) }
  }

  return (
    <CareersAuthShell title="Choose a new password" subtitle="Set a new password for your Careers account." footer={<Link to="/careers/login" className="font-medium text-brand hover:underline">Back to sign in</Link>}>
      <form className="space-y-4" onSubmit={onSubmit}>
        <div className="space-y-2"><label htmlFor="password" className="text-sm font-medium text-ink">New password</label><Input id="password" type="password" value={password} onChange={(e) => setPassword(e.target.value)} required minLength={8} autoComplete="new-password" /></div>
        <div className="space-y-2"><label htmlFor="confirm" className="text-sm font-medium text-ink">Confirm password</label><Input id="confirm" type="password" value={confirm} onChange={(e) => setConfirm(e.target.value)} required minLength={8} autoComplete="new-password" /></div>
        {error ? <p className="text-sm text-danger">{error}</p> : null}
        {message ? <div className="space-y-3"><p className="text-sm text-success">{message}</p><Button asChild className="w-full"><Link to="/careers/login">Sign in</Link></Button></div> : null}
        {!message ? <Button type="submit" className="w-full" disabled={pending}>{pending ? 'Resetting...' : 'Reset password'}</Button> : null}
      </form>
    </CareersAuthShell>
  )
}


