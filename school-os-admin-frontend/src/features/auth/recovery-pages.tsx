import { useState } from 'react'
import { Link } from '@tanstack/react-router'
import { CheckCircle2, Shield } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, Field, Input, PasswordInput } from '@/components/ui/primitives'
import { adminApi } from '@/lib/api/client'
import { config } from '@/lib/config'

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [loading, setLoading] = useState(false)
  const [sent, setSent] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!email) return
    setError(null)
    setLoading(true)

    try {
      await adminApi.post('/auth/forgot-password', { email })
      setSent(true)
    } catch (err: any) {
      setError(err?.message ?? 'Failed to submit password reset request.')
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
          <h1 className="text-xl font-semibold text-ink">Reset Password</h1>
          <p className="mt-1 text-sm text-ink-2">Enter your platform administrator email to receive reset instructions.</p>
        </div>

        {sent ? (
          <div className="space-y-4 text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-ok-soft text-ok">
              <CheckCircle2 className="h-6 w-6" />
            </div>
            <p className="text-sm text-ink">
              If an administrator account exists for <span className="font-medium text-ink">{email}</span>, password reset instructions have been dispatched.
            </p>
            <div className="pt-2">
              <Button asChild variant="secondary" className="w-full">
                <Link to="/login">Back to Sign In</Link>
              </Button>
            </div>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-4">
            {error && (
              <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
                {error}
              </div>
            )}
            <Field id="email" label="Administrator Email" required>
              {(a) => (
                <Input
                  {...a}
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="admin@platform.com"
                  disabled={loading}
                  autoFocus
                />
              )}
            </Field>

            <Button type="submit" variant="primary" className="w-full" loading={loading} disabled={!email}>
              Send Reset Instructions
            </Button>

            <div className="text-center pt-2">
              <Link to="/login" className="text-xs text-ink-3 hover:text-ink">
                Return to Sign In
              </Link>
            </div>
          </form>
        )}
      </Card>
    </div>
  )
}

export function ResetPasswordPage({ token }: { token?: string }) {
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [loading, setLoading] = useState(false)
  const [success, setSuccess] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!token) {
      setError('Missing password reset token.')
      return
    }
    if (password !== confirmPassword) {
      setError('Passwords do not match.')
      return
    }
    setError(null)
    setLoading(true)

    try {
      await adminApi.post('/auth/reset-password', {
        token,
        newPassword: password,
      })
      setSuccess(true)
    } catch (err: any) {
      setError(err?.message ?? 'Failed to update administrator password.')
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
          <h1 className="text-xl font-semibold text-ink">Set New Password</h1>
          <p className="mt-1 text-sm text-ink-2">Create a secure new password for your platform administrator account.</p>
        </div>

        {success ? (
          <div className="space-y-4 text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-ok-soft text-ok">
              <CheckCircle2 className="h-6 w-6" />
            </div>
            <p className="text-sm font-medium text-ink">Password updated successfully.</p>
            <p className="text-xs text-ink-2">You can now sign in using your new credentials.</p>
            <div className="pt-2">
              <Button asChild variant="primary" className="w-full">
                <Link to="/login">Sign In</Link>
              </Button>
            </div>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-4">
            {error && (
              <div className="rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
                {error}
              </div>
            )}
            <Field id="password" label="New Password" required>
              {(a) => (
                <PasswordInput
                  {...a}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••••••"
                  disabled={loading}
                  autoFocus
                />
              )}
            </Field>

            <Field id="confirmPassword" label="Confirm Password" required>
              {(a) => (
                <PasswordInput
                  {...a}
                  value={confirmPassword}
                  onChange={(e) => setConfirmPassword(e.target.value)}
                  placeholder="••••••••••••"
                  disabled={loading}
                />
              )}
            </Field>

            <Button
              type="submit"
              variant="primary"
              className="w-full"
              loading={loading}
              disabled={!password || !confirmPassword || !token}
            >
              Update Password
            </Button>
          </form>
        )}
      </Card>
    </div>
  )
}

