import { useState } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import { Shield } from 'lucide-react'
import { useAdminAuth } from '@/stores/auth'
import { Button } from '@/components/ui/button'
import { Card, Field, Input, PasswordInput } from '@/components/ui/primitives'
import { config } from '@/lib/config'

export function LoginPage({ redirectUrl }: { redirectUrl?: string }) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const login = useAdminAuth((s) => s.login)
  const navigate = useNavigate()

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!email || !password) return
    setError(null)
    setLoading(true)

    try {
      await login(email, password)
      navigate({ to: redirectUrl || '/' })
    } catch (err: any) {
      setError(err?.message ?? 'Failed to authenticate platform administrator.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-bg p-4 sm:p-6">
      <Card className="w-full max-w-md p-6 sm:p-8 shadow-sm">
        <div className="mb-6 flex flex-col items-center text-center">
          <div className="mb-3 flex h-12 w-12 items-center justify-center rounded-2xl bg-brand text-brand-ink">
            <Shield className="h-6 w-6" />
          </div>
          <h1 className="text-xl font-semibold text-ink">{config.appName}</h1>
          <p className="mt-1 text-sm text-ink-2">Sign in to manage the multi-tenant school platform.</p>
        </div>

        {error && (
          <div className="mb-4 rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <Field id="email" label="Admin Email" required>
            {(a) => (
              <Input
                {...a}
                type="email"
                autoComplete="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="admin@platform.com"
                disabled={loading}
                autoFocus
              />
            )}
          </Field>

          <Field id="password" label="Password" required>
            {(a) => (
              <PasswordInput
                {...a}
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••••••"
                disabled={loading}
              />
            )}
          </Field>

          <div className="flex items-center justify-end">
            <Link to="/forgot-password" className="text-xs font-medium text-brand hover:underline">
              Forgot password?
            </Link>
          </div>

          <Button type="submit" variant="primary" className="w-full" loading={loading} disabled={!email || !password}>
            Sign In to Platform Console
          </Button>
        </form>
      </Card>
    </div>
  )
}

