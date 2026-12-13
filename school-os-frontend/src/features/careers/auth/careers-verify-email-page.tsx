import { useEffect, useState } from 'react'
import { Link } from '@tanstack/react-router'
import { CareersAuthShell } from './careers-auth-shell'
import { careersVerifyEmail } from '../careers-api'
import { Button } from '@/components/ui/button'

export function CareersVerifyEmailPage({ token }: { token?: string }) {
  const [status, setStatus] = useState<'idle' | 'loading' | 'success' | 'error'>(token ? 'loading' : 'idle')
  const [message, setMessage] = useState<string>('')

  useEffect(() => {
    if (!token) return
    let cancelled = false
    setStatus('loading')
    careersVerifyEmail(token)
      .then((res) => { if (!cancelled) { setStatus('success'); setMessage(res.message) } })
      .catch((err: any) => { if (!cancelled) { setStatus('error'); setMessage(err?.message ?? 'Verification failed.') } })
    return () => { cancelled = true }
  }, [token])

  return (
    <CareersAuthShell title="Verify your email" subtitle="Confirm your Careers account email address.">
      {!token ? <p className="text-sm text-ink-2">Open the verification link from your email to activate your account.</p> : null}
      {status === 'loading' ? <p className="text-sm text-ink-2">Verifying your email...</p> : null}
      {status === 'success' ? <div className="space-y-4"><p className="text-sm text-success">{message}</p><Button asChild className="w-full"><Link to="/careers/login">Continue to sign in</Link></Button></div> : null}
      {status === 'error' ? <div className="space-y-4"><p className="text-sm text-danger">{message}</p><Button asChild variant="secondary" className="w-full"><Link to="/careers/login">Back to sign in</Link></Button></div> : null}
    </CareersAuthShell>
  )
}

