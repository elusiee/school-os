import { useEffect, useState } from 'react'
import { Link, useNavigate } from '@tanstack/react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { Shield, Loader2 } from 'lucide-react'
import { useAdminAuth } from '@/stores/auth'
import { Button } from '@/components/ui/button'
import { Card, Field, Input, PasswordInput } from '@/components/ui/primitives'
import { config } from '@/lib/config'

const loginSchema = z.object({
  email: z.string().email('Please enter a valid email address.').min(1, 'Email is required.'),
  password: z.string().min(1, 'Password is required.'),
})

type LoginValues = z.infer<typeof loginSchema>

const safeRedirect = (url?: string) => {
  if (url && url.startsWith('/') && !url.startsWith('//')) {
    return url
  }
  return '/'
}

export function LoginPage({ redirectUrl }: { redirectUrl?: string }) {
  const status = useAdminAuth((s) => s.status)
  const login = useAdminAuth((s) => s.login)
  const restore = useAdminAuth((s) => s.restore)
  const navigate = useNavigate()
  const [serverError, setServerError] = useState<string | null>(null)

  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<LoginValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  })

  // Attempt restore on mount if idle
  useEffect(() => {
    if (status === 'idle') {
      void restore()
    }
  }, [status, restore])

  // If already authenticated, redirect immediately
  useEffect(() => {
    if (status === 'authenticated') {
      void navigate({ to: safeRedirect(redirectUrl) as any, replace: true })
    }
  }, [status, redirectUrl, navigate])

  const onSubmit = handleSubmit(async (values) => {
    setServerError(null)
    try {
      await login(values.email, values.password)
      await navigate({ to: safeRedirect(redirectUrl) as any, replace: true })
    } catch (err: any) {
      setServerError(err?.message ?? 'Failed to authenticate platform administrator.')
    }
  })

  if (status === 'restoring') {
    return (
      <div className="flex min-h-screen items-center justify-center bg-bg p-4 sm:p-6 text-ink">
        <div className="flex flex-col items-center">
          <Loader2 className="h-8 w-8 animate-spin text-brand" />
          <p className="mt-3 text-sm text-ink-3">Verifying administrator session…</p>
        </div>
      </div>
    )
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

        {serverError && (
          <div className="mb-4 rounded-lg bg-danger-soft p-3 text-xs font-medium text-danger" role="alert">
            {serverError}
          </div>
        )}

        <form onSubmit={onSubmit} noValidate className="space-y-4">
          <Field id="email" label="Admin Email" required error={errors.email?.message}>
            {(a) => (
              <Input
                {...a}
                type="email"
                autoComplete="email"
                placeholder="admin@platform.com"
                disabled={isSubmitting}
                autoFocus
                {...register('email')}
              />
            )}
          </Field>

          <Field id="password" label="Password" required error={errors.password?.message}>
            {(a) => (
              <PasswordInput
                {...a}
                autoComplete="current-password"
                placeholder="••••••••••••"
                disabled={isSubmitting}
                {...register('password')}
              />
            )}
          </Field>

          <div className="flex items-center justify-end">
            <Link to="/forgot-password" className="text-xs font-medium text-brand hover:underline">
              Forgot password?
            </Link>
          </div>

          <Button
            type="submit"
            variant="primary"
            className="w-full"
            loading={isSubmitting}
          >
            Sign In to Platform Console
          </Button>
        </form>
      </Card>
    </div>
  )
}
