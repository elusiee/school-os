import { useState } from 'react'
import { Link } from '@tanstack/react-router'
import { CareersAuthShell } from './careers-auth-shell'
import { careersRegister } from '../careers-api'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/primitives'

export function CareersRegisterPage() {
  const [form, setForm] = useState({ firstName: '', lastName: '', email: '', phone: '', password: '' })
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [pending, setPending] = useState(false)

  function set<K extends keyof typeof form>(key: K, value: string) { setForm((f) => ({ ...f, [key]: value })) }

  async function onSubmit(e: React.FormEvent) {
    e.preventDefault()
    setError(null); setMessage(null); setPending(true)
    try {
      const res = await careersRegister({
        email: form.email, password: form.password, firstName: form.firstName, lastName: form.lastName,
        ...(form.phone.trim() ? { phone: form.phone.trim() } : {}),
      })
      setMessage(res.message)
    } catch (err: any) {
      setError(err?.message ?? 'Registration failed.')
    } finally {
      setPending(false)
    }
  }

  return (
    <CareersAuthShell
      title="Create a Careers account"
      subtitle="One account lets you apply to schools using School OS and track your applications."
      footer={<>Already have an account? <Link to="/careers/login" className="font-medium text-brand hover:underline">Sign in</Link></>}
    >
      <form className="space-y-4" onSubmit={onSubmit}>
        <div className="grid grid-cols-2 gap-3">
          <div className="space-y-2"><label htmlFor="firstName" className="text-sm font-medium text-ink">First name</label><Input id="firstName" value={form.firstName} onChange={(e) => set('firstName', e.target.value)} required /></div>
          <div className="space-y-2"><label htmlFor="lastName" className="text-sm font-medium text-ink">Last name</label><Input id="lastName" value={form.lastName} onChange={(e) => set('lastName', e.target.value)} required /></div>
        </div>
        <div className="space-y-2"><label htmlFor="email" className="text-sm font-medium text-ink">Email</label><Input id="email" type="email" value={form.email} onChange={(e) => set('email', e.target.value)} required autoComplete="email" /></div>
        <div className="space-y-2"><label htmlFor="phone" className="text-sm font-medium text-ink">Phone (optional)</label><Input id="phone" value={form.phone} onChange={(e) => set('phone', e.target.value)} /></div>
        <div className="space-y-2"><label htmlFor="password" className="text-sm font-medium text-ink">Password</label><Input id="password" type="password" value={form.password} onChange={(e) => set('password', e.target.value)} required minLength={8} autoComplete="new-password" /></div>
        {error ? <p className="text-sm text-danger">{error}</p> : null}
        {message ? <div className="rounded-md rounded-lg border border-success/30 bg-success-soft px-3 py-2.5 text-sm text-success">{message} <Link to="/careers/login" className="underline font-medium">Go to sign in</Link></div> : null}
        <Button type="submit" className="w-full" disabled={pending}>{pending ? 'Creating account...' : 'Create account'}</Button>
      </form>
    </CareersAuthShell>
  )
}



