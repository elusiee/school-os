import { useEffect, useState } from 'react'
import { useNavigate } from '@tanstack/react-router'
import { Loader2, AlertCircle } from 'lucide-react'
import { tokens } from '@/lib/auth/tokens'
import { scope } from '@/lib/tenant/scope'
import { useAuth } from '@/stores/auth'
import { getCurrentUserInfo } from '@/lib/api/generated/endpoints/auth-controller/auth-controller'
import type { AuthorizationAssignment } from '@/lib/api/generated/model'
import type { StoredProfile } from '@/lib/auth/tokens'
import { rememberSchool } from './school-address'
import { Button } from '@/components/ui/button'

interface ImpersonateCredentials {
  token: string
  slug: string
}

let cachedCredentials: ImpersonateCredentials | null = null

function extractCredentials(): ImpersonateCredentials | null {
  if (cachedCredentials) return cachedCredentials
  if (typeof window === 'undefined') return null

  let token: string | null = null
  let slug: string | null = null

  // 1. Fragment (preferred - never sent in HTTP headers or access logs)
  if (window.location.hash) {
    const hash = window.location.hash.replace(/^#/, '')
    const hashParams = new URLSearchParams(hash)
    token = hashParams.get('token')
    slug = hashParams.get('slug')
  }

  // 2. Query param fallback
  if (!token || !slug) {
    const searchParams = new URLSearchParams(window.location.search)
    token = token || searchParams.get('token')
    slug = slug || searchParams.get('slug')
  }

  if (token && slug) {
    cachedCredentials = { token, slug }
    // Clean hash & search from URL for security
    try {
      window.history.replaceState(null, '', window.location.pathname)
    } catch {
      /* ignore */
    }
    return cachedCredentials
  }

  return null
}

function parseJwt(token: string) {
  try {
    const parts = token.split('.')
    if (parts.length !== 3) return null
    const base64Url = parts[1]
    let base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/')
    while (base64.length % 4 !== 0) {
      base64 += '='
    }
    const jsonPayload = decodeURIComponent(
      atob(base64)
        .split('')
        .map((c) => '%' + ('00' + c.charCodeAt(0).toString(16)).slice(-2))
        .join('')
    )
    return JSON.parse(jsonPayload)
  } catch {
    return null
  }
}

export function ImpersonatePage() {
  const navigate = useNavigate()
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let unmounted = false

    async function handleImpersonate() {
      const creds = extractCredentials()

      if (!creds?.token || !creds?.slug) {
        // If credentials are not present in URL, check if there's already an active impersonation
        // session (e.g. if the user reloaded /impersonate)
        const lastSchool = typeof window !== 'undefined' ? localStorage.getItem('aula:last_school') : null
        if (lastSchool) {
          const existingImp = tokens.getImpersonation(lastSchool)
          if (existingImp?.token) {
            void navigate({ to: `/${lastSchool}` as never, replace: true })
            return
          }
        }

        if (!unmounted) setError('Missing impersonation credentials or school identifier in link.')
        return
      }

      const { token, slug } = creds
      const payload = parseJwt(token)
      if (!payload) {
        if (!unmounted) setError('Invalid impersonation token format.')
        return
      }

      try {
        // 1. Set tenant scope and switch store
        tokens.setAccess(token, slug)
        scope.setSlug(slug)
        useAuth.getState().switchTenant(slug)

        const profile: StoredProfile = {
          id: (payload.sub as string) ?? 'impersonated-user',
          email: (payload.email as string) || 'impersonated@school.local',
          firstName: (payload.firstName as string) || 'School',
          lastName: (payload.lastName as string) || 'Administrator',
        }

        // 2. Save impersonation session in sessionStorage
        tokens.setImpersonation(slug, {
          token,
          slug,
          profile,
          exp: payload.exp,
        })

        // 3. Fetch user authorization from /auth/me
        let assignments: AuthorizationAssignment[] = []
        let organizationId: string | null = null

        try {
          const me = await getCurrentUserInfo()
          if (me?.organizationId) organizationId = me.organizationId
          if (me?.assignments) assignments = me.assignments as AuthorizationAssignment[]
          if (me?.userId) profile.id = me.userId
        } catch (meError) {
          console.warn('Could not fetch /auth/me during impersonation bootstrap, continuing with token claims', meError)
        }

        // 4. Update auth state store
        useAuth.setState({
          status: 'authenticated',
          user: profile,
          organizationId,
          assignments,
          error: null,
        })

        rememberSchool(slug)
        cachedCredentials = null

        // 5. Navigate directly to the school's workspace dashboard
        void navigate({ to: `/${slug}` as never, replace: true })
      } catch (err: any) {
        if (!unmounted) {
          setError(err?.message ?? 'Failed to authenticate delegated school session.')
        }
      }
    }

    void handleImpersonate()

    return () => {
      unmounted = true
    }
  }, [navigate])

  if (error) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-bg p-6 text-ink">
        <div className="max-w-md rounded-2xl border border-line bg-surface p-8 text-center shadow-sm">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-danger-soft text-danger">
            <AlertCircle className="h-6 w-6" />
          </div>
          <h2 className="mt-4 text-lg font-semibold text-ink">Impersonation Failed</h2>
          <p className="mt-2 text-sm text-ink-2">{error}</p>
          <div className="mt-6 flex justify-center gap-3">
            <Button
              variant="secondary"
              onClick={() => {
                try {
                  window.close()
                } catch {
                  /* ignore */
                }
                window.location.href = '/'
              }}
            >
              Close Window
            </Button>
            <Button onClick={() => window.location.href = '/'}>
              Go to School Directory
            </Button>
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-bg p-6 text-ink">
      <div className="flex flex-col items-center">
        <Loader2 className="h-8 w-8 animate-spin text-brand" />
        <p className="mt-4 text-sm font-medium text-ink">Establishing delegated school session…</p>
        <p className="mt-1 text-xs text-ink-3">Validating token and loading school context</p>
      </div>
    </div>
  )
}
